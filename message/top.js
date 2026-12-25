// The ten films that earned most this year, as the app's Home shows them: the order is the table of
// Wikipedia's "<year> in film", which is kept from Box Office Mojo and The Numbers; the films are the
// catalog's own, so a film it does not have is left out and the rest keep their places.
//   GET /top?lang=en|de   {"year":2026,"items":[{…the catalog's card…,"rank":1}]}

import { load, save } from './store.js'

const HOUR = 3_600_000
const RANKS_FOR = 12 * HOUR
const CARDS_FOR = HOUR
/** One that failed is asked again after this, not by every television. */
const AGAIN_AFTER = 10 * 60_000
export const LENGTH = 10
const ABOUT = { 'user-agent': 'DoghiPlayer/1.0 (https://github.com/MahmoudAlmasi/DoghiPlayer)', accept: 'application/json' }

const ENTITIES = { amp: '&', quot: '"', apos: "'", lt: '<', gt: '>', nbsp: ' ', ndash: '-', mdash: '-' }
const code = (n) => (n > 0 && n <= 0x10ffff ? String.fromCodePoint(n) : '')
const plain = (html) =>
  html
    .replace(/<(style|sup|script)\b[\s\S]*?<\/\1>/gi, '')
    .replace(/<[^>]*>/g, '')
    .replace(/&#x([0-9a-f]+);/gi, (_, h) => code(parseInt(h, 16)))
    .replace(/&#(\d+);/g, (_, d) => code(Number(d)))
    .replace(/&([a-z]+);/gi, (all, name) => ENTITIES[name.toLowerCase()] ?? all)
    .replace(/[†‡*]/g, '')
    .replace(/\s+/g, ' ')
    .trim()

/** The films of the first table with ranks and worldwide grosses in [html], in order: [{rank, title}]. */
export function ranks(html) {
  if (typeof html !== 'string') return []
  for (const [table] of html.matchAll(/<table\b[\s\S]*?<\/table>/gi)) {
    if (!/worldwide\s+gross/i.test(plain(table))) continue
    const films = []
    for (const [row] of table.matchAll(/<tr\b[\s\S]*?<\/tr>/gi)) {
      const cells = [...row.matchAll(/<t[hd]\b[^>]*>([\s\S]*?)<\/t[hd]>/gi)].map((m) => plain(m[1]))
      const rank = /^\d{1,2}$/.test(cells[0] ?? '') ? Number(cells[0]) : 0
      if (rank !== films.length + 1 || !cells[1] || !cells.some((c) => /^\$[\d,.]+/.test(c))) continue
      films.push({ rank, title: cells[1] })
      if (films.length === LENGTH) break
    }
    if (films.length) return films
  }
  return []
}

const flat = (title) => (typeof title === 'string' ? title : '').toLowerCase().normalize('NFKD').replace(/&/g, 'and').replace(/[^\p{L}\p{N}]+/gu, '')
export const same = (a, b) => flat(a) !== '' && flat(a) === flat(b)

async function wiki(params) {
  const res = await fetch(`https://en.wikipedia.org/w/api.php?${new URLSearchParams({ action: 'parse', format: 'json', formatversion: '2', redirects: '1', ...params })}`, { headers: ABOUT })
  return res.ok ? (await res.json())?.parse : null
}

async function yearsRanks(year) {
  const page = `${year}_in_film`
  const section = (await wiki({ page, prop: 'sections' }))?.sections?.find((s) => /highest.grossing/i.test(s?.line ?? ''))
  return section ? ranks((await wiki({ page, prop: 'text', section: String(section.index) }))?.text) : []
}

/** This year's ten, or last year's while this one has not ten films yet. */
async function newestRanks(now) {
  const year = new Date(now).getUTCFullYear()
  for (const y of [year, year - 1]) {
    const films = await yearsRanks(y)
    if (films.length === LENGTH) return { year: y, films }
  }
  return null
}

/** What is kept under [key], or what [make] gives; a failure keeps the last answer and waits before the next try. */
export async function kept(env, key, age, now, make) {
  const last = await load(env, key)
  const held = Number.isFinite(last?.at) ? last : null
  if (held && now - held.at < age) return held.value
  const value = await make().catch((e) => void console.error(key, String(e)))
  // One that cannot be kept is still an answer.
  await save(env, key, value ? { at: now, value } : { at: now - age + AGAIN_AFTER, value: held?.value ?? null }).catch((e) => void console.error('save', key, String(e)))
  return value ?? held?.value ?? null
}

/** The catalog's film [is] tells among those [title] finds: of [year] first, as "Michael" is in the cast of many. */
async function find(env, lang, title, year, is) {
  for (const y of [year, year - 1, year + 1]) {
    const res = await env.CATALOG.fetch(`https://catalog/catalog/browse?${new URLSearchParams({ lang, q: title, year: String(y), limit: '60' })}`)
    if (!res.ok) throw new Error(`catalog ${res.status}`)
    const items = (await res.json())?.items
    const film = (Array.isArray(items) ? items : []).find((m) => m && is(m))
    if (film) return film
  }
  return null
}

async function cards(env, lang, now) {
  const list = await kept(env, 'ranks', RANKS_FOR, now, () => newestRanks(now))
  if (!list) return null
  const items = await Promise.all(
    list.films.map(async ({ rank, title }) => {
      // The list's names are English: the film is told by them, and then shown in the language asked for.
      const film = await find(env, 'en', title, list.year, (m) => same(m.title, title) || same(m.original_title, title))
      const shown = film && lang !== 'en' ? ((await find(env, lang, title, list.year, (m) => m.id === film.id)) ?? film) : film
      return shown ? { ...shown, rank } : null
    }),
  )
  return { year: list.year, items: items.filter(Boolean) }
}

/** The answer of /top, never an error: a Home without this row is still a Home. */
export async function top(env, asked, now = Date.now()) {
  const lang = /^de\b/i.test(asked ?? '') ? 'de' : 'en'
  return (await kept(env, `top:${lang}`, CARDS_FOR, now, () => cards(env, lang, now))) ?? { year: 0, items: [] }
}
