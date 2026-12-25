import assert from 'node:assert/strict'
import { DatabaseSync } from 'node:sqlite'
import { test } from 'node:test'
import { card, newest, ROW } from './new.js'
import { fakeStore } from './store.fake.js'

const NOW = Date.UTC(2026, 11, 25)
const film = (id, release_date, more = {}) => ({ id, title_en: `T ${id}`, title_de: `D ${id}`, original_title: null, media_type: 'movie', year: 2026, release_date, runtime_min: 90, imdb_rating: null, tmdb_rating: 7, tmdb_votes: 30, certification_us: 'R', certification_de: 'FSK 16', poster_path: '/de.jpg', poster_en_path: '/en.jpg', adult: 0, version_count: 1, added_at: 1, ...more })

function made(films, versions = []) {
  const db = new DatabaseSync(':memory:')
  const columns = Object.keys(film('x', 'x'))
  db.exec(`CREATE TABLE movies (${columns.join(',')}); CREATE TABLE media_versions (movie_id, quality, audio_type)`)
  for (const f of films) db.prepare(`INSERT INTO movies VALUES (${columns.map(() => '?').join(',')})`).run(...columns.map((c) => f[c]))
  for (const v of versions) db.prepare('INSERT INTO media_versions VALUES (?,?,?)').run(...v)
  return { STORE: fakeStore(), FILMS: { prepare: (sql) => ({ bind: (...values) => ({ all: async () => ({ results: db.prepare(sql).all(...values) }) }) }) } }
}

test('the newest day first, and nothing that is not out, not here or not for everybody', async () => {
  const env = made([
    film('old', '1999-01-01'), film('new', '2026-12-23'), film('mid', '2026-12-01'),
    film('later', '2027-02-01'), film('none', null), film('gone', '2026-12-24', { version_count: 0 }), film('adult', '2026-12-24', { adult: 1 }), film('show', '2026-12-24', { media_type: 'series' }),
  ], [['new', '720p', 'fa_sub'], ['new', '1080p', 'fa_dub'], ['mid', 'unknown', 'unknown']])
  const { items } = await newest(env, 'en', NOW)
  assert.deepEqual(items.map((m) => m.id), ['new', 'mid', 'old'])
  assert.deepEqual(items[0].versions_summary, { max_quality: '1080p', has_fa_dub: true, has_fa_sub: true })
  assert.equal(items[0].released, '2026-12-23')
  assert.equal(items[0].poster, 'https://image.tmdb.org/t/p/w500/en.jpg')
  assert.equal((await newest(env, 'de-DE', NOW)).items[0].title, 'D new')
})

test('twenty at most, and a database that is away costs no more than the row', async () => {
  const many = made(Array.from({ length: 40 }, (_, i) => film(`f${i}`, `2026-01-${String((i % 28) + 1).padStart(2, '0')}`)))
  assert.equal((await newest(many, null, NOW)).items.length, ROW)
  const away = { STORE: fakeStore(), FILMS: { prepare: () => { throw new Error('away') } } }
  assert.deepEqual(await newest(away, 'en', NOW), { items: [] })
})

test('a row that is no film is no card, and few votes are no score', () => {
  for (const junk of [null, undefined, {}, { id: 'a' }, { id: 'a', title_en: 'A' }, { id: 'a', title_en: 'A', release_date: '2026' }]) assert.equal(card(junk, 'en'), null)
  assert.equal(card(film('a', '2026-01-01', { tmdb_votes: 3 }), 'en').rating, null)
  assert.equal(card(film('a', '2026-01-01', { imdb_rating: 8.1 }), 'en').rating_source, 'imdb')
})
