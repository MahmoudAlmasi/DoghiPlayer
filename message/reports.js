// "Report a problem" of the app: what people send, kept for its owner to read on his page.
//   POST /v1/feedback      the app's JSON {id, kind, message, contact?, logs?, app}: {"code":"FB-XXXX-XXXX"}
//   POST /v1/report        a log, as text: {"code":"DOG-XXXX"}
//   GET  /reports          the newest, for the page; POST /reports/remove {code}. Both with the page's key.
// Anybody can send, so what is kept is small, little and not for long.

const DAY = 86_400_000
export const KEEP_DAYS = 30
export const MOST = 60
export const AN_HOUR = 30
const BIGGEST = 2_200_000
const MESSAGE = 4_000
/** Of a log the start says what the device is, and the end what went wrong. */
const HEAD = 6_000
const TAIL = 90_000

const LETTERS = '23456789ABCDEFGHJKMNPQRSTUVWXYZ'
const some = (n) => [...crypto.getRandomValues(new Uint8Array(n))].map((b) => LETTERS[b % LETTERS.length]).join('')
const words = (value, most) => (typeof value === 'string' ? value : '').replace(/[\u0000-\u0008\u000b-\u001f\u007f-\u009f]/g, '').trim().slice(0, most)
const shorten = (log) => (log.length <= HEAD + TAIL ? log : `${log.slice(0, HEAD)}\n[...]\n${log.slice(-TAIL)}`)

/** What a feedback's JSON says, or null when it says nothing. */
export function read(body) {
  let said
  try {
    said = JSON.parse(body)
  } catch {
    return null
  }
  const message = words(said?.message, MESSAGE)
  if (!message) return null
  const app = said.app && typeof said.app === 'object' ? said.app : {}
  return {
    id: /^[0-9a-f]{32}$/.test(said.id) ? said.id : null,
    kind: words(said.kind, 20) || 'problem',
    message,
    contact: words(said.contact, 200),
    logs: /^DOG-[2-9A-Z]{4}$/.test(said.logs) ? said.logs : '',
    app: ['version', 'platform', 'device', 'language'].map((key) => words(app[key], 80)).filter(Boolean).join(', '),
  }
}

/** Files one report: {status, body, headers}. */
export async function file(env, path, request, now = Date.now()) {
  if (Number(request.headers.get('content-length')) > BIGGEST) return { status: 413, body: { error: 'size' } }
  const text = await request.text()
  const log = path === '/v1/report'
  const said = log ? { kind: 'log', message: shorten(words(text, BIGGEST)) } : read(text)
  if (!said?.message) return { status: 400, body: { error: 'text' } }
  if (said.id) {
    const before = await env.STORE.prepare('SELECT code FROM reports WHERE id = ?').bind(said.id).first('code')
    if (before) return { status: 200, body: { code: before, duplicate: true } }
  }
  const lately = await env.STORE.prepare('SELECT count(*) AS n FROM reports WHERE at > ?').bind(now - 3_600_000).first('n')
  if (lately >= AN_HOUR) return { status: 429, body: { error: 'later' }, headers: { 'retry-after': '1800' } }
  const code = log ? `DOG-${some(4)}` : `FB-${some(4)}-${some(4)}`
  await env.STORE.prepare('INSERT OR REPLACE INTO reports (code, id, at, body) VALUES (?, ?, ?, ?)').bind(code, said.id ?? null, now, JSON.stringify({ ...said, id: undefined })).run()
  await env.STORE.prepare('DELETE FROM reports WHERE at < ? OR code NOT IN (SELECT code FROM reports ORDER BY at DESC LIMIT ?)').bind(now - KEEP_DAYS * DAY, MOST).run()
  return { status: 201, body: { code } }
}

/** The newest first. */
export async function list(env) {
  const { results } = await env.STORE.prepare('SELECT code, at, body FROM reports ORDER BY at DESC LIMIT ?').bind(MOST).all()
  return (results ?? []).flatMap((row) => {
    try {
      return [{ ...JSON.parse(row.body), code: row.code, at: row.at }]
    } catch {
      return []
    }
  })
}

export const remove = (env, code) => env.STORE.prepare('DELETE FROM reports WHERE code = ?').bind(String(code ?? '')).run()
