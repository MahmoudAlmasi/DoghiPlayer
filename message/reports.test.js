import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { DatabaseSync } from 'node:sqlite'
import { test } from 'node:test'
import { AN_HOUR, file, KEEP_DAYS, list, MOST, read, remove } from './reports.js'

const NOW = 1_800_000_000_000
function made() {
  const db = new DatabaseSync(':memory:')
  db.exec(readFileSync(new URL('./store.sql', import.meta.url), 'utf8'))
  return { STORE: { prepare: (sql) => ({ bind: (...v) => ({ first: async (c) => db.prepare(sql).get(...v)?.[c] ?? null, run: async () => void db.prepare(sql).run(...v), all: async () => ({ results: db.prepare(sql).all(...v) }) }) }) } }
}
const send = (env, path, body, now = NOW) => file(env, path, new Request(`https://x.test${path}`, { method: 'POST', body: typeof body === 'string' ? body : JSON.stringify(body) }), now)
const said = (id, message = 'The film stops') => ({ id: String(id).padStart(32, '0'), kind: 'problem', message, app: { version: '1.0.60', device: 'TV' } })

test('a report gets the code the app waits for, once', async () => {
  const env = made()
  const got = await send(env, '/v1/feedback', said(1))
  assert.equal(got.status, 201)
  assert.match(got.body.code, /^FB-[2-9A-HJKMNP-Z]{4}-[2-9A-HJKMNP-Z]{4}$/)
  assert.deepEqual((await send(env, '/v1/feedback', said(1))).body, { code: got.body.code, duplicate: true })
  assert.match((await send(env, '/v1/report', 'log '.repeat(90_000))).body.code, /^DOG-[2-9A-HJKMNP-Z]{4}$/)
  const all = await list(env)
  assert.equal(all.length, 2)
  assert.ok(all.every((r) => r.message.length < 100_000))
  await remove(env, got.body.code)
  assert.equal((await list(env)).length, 1)
})

test('garbage is refused, never thrown', async () => {
  const env = made()
  for (const body of ['', '{', 'null', '5', '[]', '{"message":5}', '{"message":" "}']) assert.equal((await send(env, '/v1/feedback', body)).status, 400, body)
  assert.equal((await send(env, '/v1/report', ' \u0000 ')).status, 400)
  assert.equal(read('{"message":"x","app":7,"logs":{},"contact":[]}').app, '')
  await remove(env, null)
  assert.deepEqual(await list(env), [])
})

test('so many an hour, so many in all, and not for long', async () => {
  const env = made()
  for (let i = 0; i < AN_HOUR; i++) assert.equal((await send(env, '/v1/feedback', said(i))).status, 201)
  assert.equal((await send(env, '/v1/feedback', said(999))).status, 429)
  for (let i = 0; i < MOST; i++) await send(env, '/v1/feedback', said(1000 + i), NOW + (i + 1) * 3_600_000)
  assert.equal((await list(env)).length, MOST)
  await send(env, '/v1/feedback', said(5000), NOW + (KEEP_DAYS + 9) * 86_400_000)
  assert.equal((await list(env)).length, 1)
})
