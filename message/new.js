// The catalog's films by the day they first came out anywhere in the world, the newest first, for Home.
// Read straight from the catalog's database, whose own answers do not sort by that day. Nothing is written there.
//   GET /new?lang=en|de   {"items":[{…a card as the app reads it…,"released":"2026-12-15"}]}
import { kept } from './top.js'

const HOUR = 3_600_000
export const ROW = 20
const RANK = { '2160p': 4, '1080p': 3, '720p': 2, '480p': 1 }
/** Under so many votes TMDB's score is not shown, as in the catalog. */
const FEW_VOTES = 25

const SQL = `SELECT m.id, m.title_en, m.title_de, m.original_title, m.year, m.release_date, m.runtime_min, m.imdb_rating, m.tmdb_rating, m.tmdb_votes,
  m.certification_us, m.certification_de, m.poster_path, m.poster_en_path,
  (SELECT group_concat(DISTINCT v.quality) FROM media_versions v WHERE v.movie_id = m.id) AS qualities,
  (SELECT group_concat(DISTINCT v.audio_type) FROM media_versions v WHERE v.movie_id = m.id) AS sounds
FROM movies m
WHERE m.media_type = 'movie' AND m.version_count > 0 AND m.adult = 0 AND m.release_date <= ?
ORDER BY m.release_date DESC, m.added_at DESC LIMIT ?`

/** One film as the app reads its cards, or null for a row that is none. */
export function card(m, lang) {
  const de = lang === 'de'
  const title = (de ? m?.title_de : m?.title_en) || m?.title_en || m?.original_title
  if (!m?.id || !title || !/^\d{4}-\d{2}-\d{2}$/.test(m.release_date ?? '')) return null
  const poster = de ? m.poster_path : m.poster_en_path || m.poster_path
  const [rating, source] = m.imdb_rating > 0 ? [m.imdb_rating, 'imdb'] : m.tmdb_rating > 0 && m.tmdb_votes >= FEW_VOTES ? [m.tmdb_rating, 'tmdb'] : [null, null]
  const sounds = String(m.sounds ?? '').split(',')
  const best = String(m.qualities ?? '').split(',').sort((a, b) => (RANK[b] ?? 0) - (RANK[a] ?? 0))[0]
  return {
    id: m.id,
    title,
    year: m.year,
    released: m.release_date,
    runtime_min: m.runtime_min,
    rating,
    rating_source: source,
    certification: de ? m.certification_de || m.certification_us : m.certification_us || m.certification_de,
    poster: poster ? `https://image.tmdb.org/t/p/w500${poster}` : null,
    versions_summary: { max_quality: best || 'unknown', has_fa_dub: sounds.includes('fa_dub'), has_fa_sub: sounds.includes('fa_sub') },
  }
}

/** The answer of /new, never an error: a Home without this row is still a Home. */
export async function newest(env, asked, now = Date.now()) {
  const lang = /^de\b/i.test(asked ?? '') ? 'de' : 'en'
  const make = async () => {
    const { results } = await env.FILMS.prepare(SQL).bind(new Date(now).toISOString().slice(0, 10), ROW).all()
    const items = (results ?? []).map((m) => card(m, lang)).filter(Boolean)
    return items.length ? { items } : null
  }
  return (await kept(env, `new:${lang}`, HOUR, now, make)) ?? { items: [] }
}
