// The Worker that serves DoghiPlayer to browsers, the televisions' above all (wrangler.jsonc). The
// built page is static files beside it; these lines only decide which page a visitor gets:
//
// - LG's, Samsung's and other televisions' browsers (Chromium 68 and up) get the TV build under /tv/.
// - Android has an app: a television, a stick or a tablet is handed the APK, a phone is asked.
// - Everybody else gets the page itself. `?tv=1` and `?tv=0` pick the build by hand, kept for a year;
//   `?web=1` stays in the browser on Android.
import { createHandler, type Deps, type Env as MetaEnv } from '../tmdb/handler.ts'

const TV_BROWSER = /Web0S|webOS|Tizen|SMART-TV|SmartTV|HbbTV|VIDAA|NetCast/i
const ANDROID = /Android|Dalvik/i
const COOKIE = 'doghiplayer-tv'

/** Always the newest version, whatever its number (.github/workflows/build-doghi-apk.yml names it). */
export const APK = 'https://github.com/MahmoudAlmasi/DoghiPlayer/releases/latest/download/DoghiPlayer.apk'

export interface Env extends MetaEnv {
    ASSETS: { fetch(request: Request): Promise<Response> }
}
interface Context {
    waitUntil(work: Promise<unknown>): void
}

/** What a visitor is given: the TV build, the page, the app's file, or the question which of the two. */
export type Way = 'tv' | 'page' | 'app' | 'ask'

export function wayFor(url: URL, agent: string, cookie: string): Way {
    const asked = url.searchParams.get('tv')
    const kept = new RegExp(`(?:^|;\\s*)${COOKIE}=([01])`).exec(cookie)?.[1]
    const choice = asked === '1' || asked === '0' ? asked : kept
    if (choice) return choice === '1' ? 'tv' : 'page'
    if (TV_BROWSER.test(agent)) return 'tv'
    if (url.pathname === '/' && ANDROID.test(agent) && !url.searchParams.has('web')) return /Mobile/i.test(agent) ? 'ask' : 'app'
    return 'page'
}

const ASK = `<!doctype html><html lang="fa" dir="rtl"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>DoghiPlayer</title>
<style>body{margin:0;min-height:100vh;display:grid;place-items:center;background:#0c0e10;color:#f2f4f5;font:17px/1.7 system-ui,sans-serif}main{max-width:340px;padding:24px;text-align:center}img{width:96px;height:96px}a{display:block;margin-top:14px;padding:14px;border-radius:28px;font-weight:700;text-decoration:none;background:#4fc1ff;color:#0c0e10}a+a{background:#20252b;color:#f2f4f5}</style>
<main><img src="/icon-192.png" alt=""><h1 dir="ltr">DoghiPlayer</h1><a href="/apk">نصب برنامه / Install the app</a><a href="/?web=1">باز کردن در مرورگر / Open in the browser</a></main></html>`

let meta: ((request: Request, env: MetaEnv) => Promise<Response>) | null = null
let later: (work: Promise<unknown>) => void = () => {}

export default {
    async fetch(request: Request, env: Env, context: Context): Promise<Response> {
        const url = new URL(request.url)
        if (url.pathname === '/apk' || url.pathname === '/apk/') return Response.redirect(APK, 302)
        if (url.pathname.startsWith('/tmdb/')) {
            // One handler per isolate: its pause after a throttle lives in it.
            later = (work) => context.waitUntil(work)
            meta ??= createHandler({
                fetch: (r) => fetch(r),
                cache: (caches as unknown as { default: NonNullable<Deps['cache']> }).default,
                later: (work) => later(work),
            })
            return meta(request, env)
        }
        const agent = request.headers.get('User-Agent') ?? ''
        const way = wayFor(url, agent, request.headers.get('Cookie') ?? '')
        // A downloader on a television asks for no page in particular, so this comes before the look at Accept.
        if (way === 'app' && (request.method === 'GET' || request.method === 'HEAD')) return vary(Response.redirect(APK, 302))
        const page = request.method === 'GET' && (request.headers.get('Accept') ?? '').includes('text/html') && !url.pathname.startsWith('/tv/')
        if (!page) return env.ASSETS.fetch(request)
        if (way === 'ask') return vary(new Response(ASK, { headers: { 'Content-Type': 'text/html; charset=utf-8', 'Cache-Control': 'no-store', 'X-Frame-Options': 'DENY' } }))
        const answer = vary(await env.ASSETS.fetch(way === 'tv' ? new Request(new URL('/tv/', url), request) : request))
        const asked = url.searchParams.get('tv')
        if (asked === '1' || asked === '0') answer.headers.append('Set-Cookie', `${COOKIE}=${asked}; Path=/; Max-Age=31536000; Secure; SameSite=Lax`)
        return answer
    },
}

/** One address, several answers: a cache on the way must not hand one visitor another's. */
function vary(answer: Response): Response {
    const out = new Response(answer.body, answer)
    out.headers.append('Vary', 'User-Agent, Cookie')
    return out
}
