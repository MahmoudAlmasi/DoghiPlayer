import assert from 'node:assert/strict'
import { afterEach, test } from 'node:test'
import { fakeStore } from './store.fake.js'
import { ranks, same, top } from './top.js'

const row = (n, title, extra = '') => `<tr><th scope="row">${n}</th>\n<td><i><a href="/wiki/x" title="x">${title}</a></i>${extra}</td><td rowspan="2">Studio</td><td>$${1000 - n},000,000</td></tr>`
const table = (rows) => `<table class="wikitable"><caption>Highest-grossing films</caption><tbody><tr><th>Rank</th><th>Title</th><th>Distributor</th><th>Worldwide gross</th></tr>${rows}</tbody></table>`
const NAMES = ['One &amp; Two', 'Caf&#233; 2', 'Three: New Day', 'Four', 'Five', 'Six', 'Seven', 'Eight', 'Nine', 'Ten', 'Eleven']
const TEN = table(NAMES.map((t, i) => row(i + 1, t, i ? '' : ' <span>†</span><sup>[1]</sup>')).join(''))

const real = globalThis.fetch
afterEach(() => void (globalThis.fetch = real))

test('the table is read by its ranks, and only ten of it', () => {
  const films = ranks(`<table><tr><td>1</td><td>no</td></tr></table>${TEN}`)
  assert.equal(films.length, 10)
  assert.deepEqual(films.slice(0, 3), [{ rank: 1, title: 'One & Two' }, { rank: 2, title: 'Café 2' }, { rank: 3, title: 'Three: New Day' }])
})

test('garbage is no table', () => {
  for (const junk of [undefined, null, 5, '', '<table>', '<table></table>', table(''), table('<tr><td>x</td></tr><tr></tr>'), table(row(4, 'Four')), '&#99999999999;']) assert.deepEqual(ranks(junk), [])
  assert.ok(same('One & Two', 'one and two') && !same('', '') && !same('Four', 'Fourteen') && !same(null, undefined))
})

function made({ page = TEN, films = [], fails = false } = {}) {
  let asked = 0
  const state = { page, fails }
  globalThis.fetch = async (url) => {
    asked++
    if (state.fails) throw new Error('offline')
    const q = new URL(url).searchParams
    if (q.get('page') !== '2026_in_film') return Response.json({ error: 'none' })
    return Response.json({ parse: q.get('prop') === 'sections' ? { sections: [{ index: '1', line: 'Highest-grossing films' }] } : { text: state.page } })
  }
  const env = {
    STORE: fakeStore(),
    CATALOG: {
      fetch: async (url) => {
        const q = new URL(url).searchParams
        return Response.json({ items: films.filter((f) => f.en.includes(q.get('q')) && String(f.year) === q.get('year')).map((f) => ({ id: f.id, title: f[q.get('lang')], original_title: f.en, year: f.year })) })
      },
    },
  }
  return { env, state, asked: () => asked }
}
const NOW = Date.UTC(2026, 11, 25)
const FILMS = [
  { id: 'a', en: 'Four', de: 'Vier', year: 2026 },
  { id: 'b', en: 'Four Rooms', de: 'Vier Zimmer', year: 2026 },
  { id: 'c', en: 'Five', de: 'Fünf', year: 1999 },
  { id: 'd', en: 'One & Two', de: 'Eins', year: 2025 },
]

test('the films of the list the catalog has, in their places and in the language asked for', async () => {
  const { env, asked } = made({ films: FILMS })
  assert.deepEqual((await top(env, 'de-DE', NOW)).items.map((m) => [m.rank, m.id, m.title]), [[1, 'd', 'Eins'], [4, 'a', 'Vier']])
  assert.deepEqual((await top(env, null, NOW)).items.map((m) => m.title), ['One & Two', 'Four'])
  assert.equal((await top(env, 'en', NOW)).year, 2026)
  assert.equal(asked(), 2, 'the list is asked for once for both languages')
})

test('a new year without ten films shows the last one', async () => {
  const { env } = made({ films: FILMS })
  assert.equal((await top(env, 'en', Date.UTC(2027, 0, 3))).year, 2026)
})

test('a store that is full or away costs no answer', async () => {
  const { env } = made({ films: FILMS })
  env.STORE = { prepare: () => { throw new Error('limit') } }
  assert.equal((await top(env, 'en', NOW)).items.length, 2)
})

test('when the list cannot be had the last one stays, and it is not asked for by everybody', async () => {
  const { env, state, asked } = made({ films: FILMS })
  await top(env, 'en', NOW)
  state.fails = true
  const later = NOW + 13 * 3_600_000
  assert.equal((await top(env, 'en', later)).items.length, 2)
  const before = asked()
  await top(env, 'en', later + 1000)
  assert.equal(asked(), before)
  const empty = made({ fails: true })
  assert.deepEqual(await top(empty.env, 'en', NOW), { year: 0, items: [] })
})
