import assert from 'node:assert/strict'
import { createHash } from 'node:crypto'
import { test } from 'node:test'
import worker, { current, MAX_CHARS, MAX_LINES, MOST, tidy } from './worker.js'

const KEY = 'a-long-enough-key-for-the-test'
function made(stored) {
  let held = stored === undefined ? null : JSON.stringify(stored)
  const env = {
    KEY_HASH: createHash('sha256').update(KEY).digest('hex'),
    MESSAGES: { get: async () => JSON.parse(held), put: async (_, v) => void (held = v) },
  }
  const ask = (path, { body, key, method } = {}) =>
    worker.fetch(new Request(`https://x.test${path}`, { method: method ?? (body === undefined ? 'GET' : 'POST'), headers: key ? { authorization: `Bearer ${key}` } : {}, body: body === undefined ? undefined : typeof body === 'string' ? body : JSON.stringify(body) }), env)
  return { env, ask, now: async () => (await (await ask('/now')).json()).messages }
}

test('a message sent is what the televisions are told, until it is removed', async () => {
  const { ask, now } = made()
  assert.deepEqual(await now(), [])
  assert.equal((await ask('/send', { key: KEY, body: { text: ' سلام \n\n\n همه ', sticky: true, hours: 1 } })).status, 200)
  const [m] = await now()
  assert.deepEqual({ ...m, id: 0 }, { id: 0, text: 'سلام\n\nهمه', sticky: true })
  await ask('/send', { key: KEY, body: { text: 'two' } })
  const both = await now()
  assert.ok(both[1].id > both[0].id)
  await ask('/remove', { key: KEY, body: { id: m.id } })
  assert.deepEqual((await now()).map((x) => x.text), ['two'])
})

test('nobody without the key sends, removes or sees the list', async () => {
  const { ask, now, env } = made()
  for (const key of [undefined, 'short', KEY + 'x', KEY.toUpperCase()])
    for (const [path, body] of [['/send', { text: 'x' }], ['/remove', { id: 1 }], ['/all', undefined]]) assert.equal((await ask(path, { key, body })).status, 401)
  assert.deepEqual(await now(), [])
  env.KEY_HASH = undefined
  assert.equal((await ask('/send', { key: KEY, body: { text: 'x' } })).status, 401, 'no hash set lets nobody in')
})

test('garbage is refused and never thrown', async () => {
  const { ask, now } = made('nonsense')
  for (const body of ['', '{', 'null', '[]', '{"text":5}', '{"text":"  \\n "}']) assert.equal((await ask('/send', { key: KEY, body })).status, 400, body)
  assert.equal((await ask('/remove', { key: KEY, body: 'null' })).status, 200)
  assert.equal((await ask('/send', { key: KEY, method: 'GET' })).status, 405)
  assert.equal((await ask('/elsewhere')).status, 404)
  assert.deepEqual(await now(), [])
  for (const junk of [null, 5, {}, [null, 5, { id: 'x' }, { id: 1, text: '', until: 9 }, { id: 1, text: 'x' }]]) assert.deepEqual(current(junk, 0), [])
})

test('long texts are cut, old messages go, and three is the most', async () => {
  assert.equal([...tidy('😀'.repeat(900))].length, MAX_CHARS)
  assert.ok(tidy(Array.from({ length: 40 }, (_, i) => `l${i}`).join('\n')).split('\n').length <= MAX_LINES)
  assert.equal(tidy('a\u0000b\u0007'), 'ab')
  assert.deepEqual(current([{ id: 1, text: 'old', until: 10 }, { id: 2, text: 'new', until: 30 }], 20).map((m) => m.text), ['new'])
  const { ask, now } = made()
  for (let i = 0; i < 5; i++) await ask('/send', { key: KEY, body: { text: `m${i}`, hours: 99999 } })
  assert.deepEqual((await now()).map((m) => m.text), ['m2', 'm3', 'm4'])
  assert.equal(MOST, 3)
})

test('the page allows only its own script, and the televisions may ask from anywhere', async () => {
  const { ask } = made()
  const res = await ask('/')
  const html = await res.text()
  const nonce = /script-src 'nonce-([^']+)'/.exec(res.headers.get('content-security-policy'))[1]
  assert.ok(html.includes(`<script nonce="${nonce}">`) && !html.includes('{nonce}') && !html.includes('{icon}'))
  assert.equal((await ask('/now')).headers.get('access-control-allow-origin'), '*')
  assert.equal((await ask('/all', { key: KEY })).headers.get('access-control-allow-origin'), null)
})
