// A message from DoghiPlayer's owner to every television that has the app open (docs/messages.md).
//   GET  /        the page to write one, on a phone
//   GET  /now     what the televisions show now: {"messages":[{"id","text","sticky"}]}
//   GET  /all     the same with "until", for the page
//   GET  /top     the films that earned most this year, for Home (top.js)
//   GET  /new     the films that came out last anywhere in the world, for Home (new.js)
//   POST /v1/feedback, /v1/report   a problem somebody reports in the app (reports.js)
//   GET  /reports, POST /reports/remove   the same for the owner
//   POST /send    {"text","sticky","hours"}
//   POST /remove  {"id"}
// /all, /send, /remove and /reports need the page's key; the Worker knows only its SHA-256 (the secret KEY_HASH).

import { newest } from './new.js'
import { file, list, remove } from './reports.js'
import { load, save } from './store.js'
import { top } from './top.js'

const KEPT = 'messages'
/** At once on a television: more would be a queue nobody reads. */
export const MOST = 3
export const MAX_CHARS = 400
export const MAX_LINES = 8
export const HOURS = [1, 24, 48, 168]

const json = (body, status = 200, headers = {}) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { 'content-type': 'application/json; charset=utf-8', 'cache-control': 'no-store', 'x-content-type-options': 'nosniff', ...headers },
  })

/** A text as a screen across the room can carry it, or '' when there is nothing to say. */
export function tidy(text) {
  if (typeof text !== 'string') return ''
  const lines = []
  for (const raw of text.slice(0, 5000).split(/\r\n|\r|\n/)) {
    const line = raw.replace(/[\u0000-\u001f\u007f-\u009f]/g, '').trim()
    if (line || (lines.length && lines[lines.length - 1])) lines.push(line)
  }
  return [...lines.slice(0, MAX_LINES).join('\n').trim()].slice(0, MAX_CHARS).join('')
}

/** The messages still to be shown at `now`, whatever the store holds. */
export function current(stored, now) {
  if (!Array.isArray(stored)) return []
  return stored
    .filter((m) => m && Number.isSafeInteger(m.id) && typeof m.text === 'string' && m.text && Number.isFinite(m.until) && m.until > now)
    .map((m) => ({ id: m.id, text: m.text, sticky: m.sticky === true, until: m.until }))
}

async function allowed(request, env) {
  const key = /^Bearer (.{20,200})$/.exec(request.headers.get('authorization') ?? '')?.[1]
  if (!key || !/^[0-9a-f]{64}$/.test(env.KEY_HASH ?? '')) return false
  const got = new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(key)))
  let differs = 0
  for (let i = 0; i < 32; i++) differs |= got[i] ^ parseInt(env.KEY_HASH.slice(i * 2, i * 2 + 2), 16)
  return differs === 0
}

const kept = async (env) => current(await load(env, KEPT), Date.now())
const keep = (env, messages) => save(env, KEPT, messages)

export default {
  async fetch(request, env) {
    const { pathname, searchParams } = new URL(request.url)
    if (request.method === 'GET' && pathname === '/now') {
      const messages = (await kept(env)).map(({ id, text, sticky }) => ({ id, text, sticky }))
      return json({ messages }, 200, { 'access-control-allow-origin': '*' })
    }
    if (request.method === 'GET' && pathname === '/top') return json(await top(env, searchParams.get('lang')), 200, { 'access-control-allow-origin': '*' })
    if (request.method === 'GET' && pathname === '/new') return json(await newest(env, searchParams.get('lang')), 200, { 'access-control-allow-origin': '*' })
    if (request.method === 'GET' && pathname === '/') return page()
    if (request.method === 'POST' && (pathname === '/v1/feedback' || pathname === '/v1/report')) {
      const { status, body, headers } = await file(env, pathname, request)
      return json(body, status, headers)
    }
    const known = { '/all': 'GET', '/send': 'POST', '/remove': 'POST', '/reports': 'GET', '/reports/remove': 'POST' }[pathname]
    if (!known) return json({ error: 'not found' }, 404)
    if (request.method !== known) return json({ error: 'method' }, 405)
    if (!(await allowed(request, env))) return json({ error: 'key' }, 401)
    if (pathname === '/all') return json({ messages: await kept(env) })
    if (pathname === '/reports') return json({ reports: await list(env) })

    const asked = await request.json().catch(() => null)
    if (pathname === '/reports/remove') {
      await remove(env, asked?.code)
      return json({ reports: await list(env) })
    }
    const messages = await kept(env)
    if (pathname === '/remove') {
      const left = messages.filter((m) => m.id !== asked?.id)
      await keep(env, left)
      return json({ messages: left })
    }
    const text = tidy(asked?.text)
    if (!text) return json({ error: 'text' }, 400)
    const now = Date.now()
    const hours = HOURS.includes(asked.hours) ? asked.hours : 24
    // The time is its number: televisions show each number once, the smaller first.
    const id = Math.max(now, ...messages.map((m) => m.id + 1))
    const next = [...messages, { id, text, sticky: asked.sticky === true, until: now + hours * 3_600_000 }].slice(-MOST)
    await keep(env, next)
    return json({ messages: next })
  },
}

function page() {
  const nonce = crypto.randomUUID()
  return new Response(PAGE.replaceAll('{nonce}', nonce), {
    headers: {
      'content-type': 'text/html; charset=utf-8',
      'cache-control': 'no-store',
      'x-robots-tag': 'noindex',
      'referrer-policy': 'no-referrer',
      'x-content-type-options': 'nosniff',
      'content-security-policy': `default-src 'none'; script-src 'nonce-${nonce}'; style-src 'nonce-${nonce}'; img-src data:; connect-src 'self'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'`,
    },
  })
}

const PAGE = String.raw`<!doctype html>
<html lang="fa" dir="rtl">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="theme-color" content="#0d1013">
<title>پیام دوقی پلیر</title>
<style nonce="{nonce}">
*{box-sizing:border-box;margin:0}
body{background:#0d1013;color:#f2f4f7;font:17px/1.7 system-ui,"Segoe UI",Tahoma,sans-serif;padding:20px 16px 48px}
main{max-width:520px;margin:auto;display:grid;gap:22px}
[hidden]{display:none!important}
header{display:flex;align-items:center;gap:12px}
header img{width:44px;height:44px;border-radius:12px}
h1{font-size:21px;line-height:1.3}
h2{font-size:16px;color:#a9b2bd;font-weight:600;margin-bottom:8px}
textarea,input[type=password]{width:100%;background:#191e24;color:inherit;border:1px solid #333c46;border-radius:14px;padding:12px 14px;font:inherit}
textarea{min-height:120px;resize:vertical}
textarea:placeholder-shown{direction:rtl}
:focus-visible{outline:3px solid #34aadf;outline-offset:2px}
.count{color:#a9b2bd;font-size:14px;text-align:left;direction:ltr}
fieldset{border:0;padding:0;display:grid;gap:8px}
legend{font-size:16px;color:#a9b2bd;font-weight:600;margin-bottom:8px}
.pick{display:flex;flex-wrap:wrap;gap:8px}
.pick label{flex:1 1 auto;position:relative}
.pick input{position:absolute;opacity:0;inset:0}
.pick span{display:block;text-align:center;padding:9px 14px;border:1px solid #333c46;border-radius:12px;background:#191e24}
.pick input:checked+span{border-color:#34aadf;background:#143445}
.pick input:focus-visible+span{outline:3px solid #34aadf;outline-offset:2px}
button{font:inherit;font-weight:600;border:0;border-radius:14px;padding:13px 18px;cursor:pointer}
button:disabled{opacity:.45;cursor:default}
.go{background:#34aadf;color:#06141b;width:100%;font-size:18px}
.copy{background:#143445;color:#8fd6f5;padding:8px 14px;font-size:15px}
.off{background:#2a1a1c;color:#ff9ea2;padding:8px 14px;font-size:15px}
#tv{aspect-ratio:16/9;background:linear-gradient(160deg,#1d3a37,#0f1518 60%);border:6px solid #23292f;border-radius:14px;display:flex;align-items:flex-end;justify-content:center;padding:4%}
#tv.ask{align-items:center;background:#0a0d0f}
#card{background:#12171ce6;border:1px solid #333c46;border-radius:12px;padding:10px 12px;display:flex;gap:10px;max-width:92%;font-size:13px;line-height:1.6}
#card img{width:30px;height:30px;border-radius:8px;flex:none}
#card b{display:block;color:#5cc3ee;font-size:11px}
#words{white-space:pre-line;overflow-wrap:anywhere;max-height:7.2em;overflow:hidden}
ul{list-style:none;padding:0;display:grid;gap:10px}
li{background:#191e24;border-radius:14px;padding:12px 14px;display:grid;gap:8px}
li p{white-space:pre-line;overflow-wrap:anywhere;max-height:15em;overflow:auto}
li div{display:flex;align-items:center;justify-content:space-between;gap:12px;color:#a9b2bd;font-size:14px}
#said{min-height:1.7em;margin-top:10px;font-weight:600;text-align:center}
#said.bad{color:#ff9ea2}#said.good{color:#7fdca4}
</style>
</head>
<body>
<main>
<header><img src="{icon}" alt=""><h1>پیام به تلویزیون‌ها</h1></header>
<form id="lock" hidden>
<h2><label for="key">کلید این صفحه</label></h2>
<input id="key" type="password" autocomplete="current-password" dir="ltr">
<p><br><button class="go">باز کن</button></p>
</form>
<div id="open" hidden>
<form id="write">
<h2><label for="text">متن پیام</label></h2>
<textarea id="text" maxlength="400" dir="auto" placeholder="سلام! امشب ساعت ۹ چند دقیقه قطع می‌شویم."></textarea>
<p class="count" id="count">0 / 400</p>
<fieldset><legend>چطور دیده شود؟</legend><div class="pick">
<label><input type="radio" name="how" value="" checked><span>خودش می‌رود</span></label>
<label><input type="radio" name="how" value="1"><span>تا زدن OK می‌ماند</span></label>
</div></fieldset><br>
<fieldset><legend>تا کی فعال بماند؟</legend><div class="pick">
<label><input type="radio" name="hours" value="1"><span>۱ ساعت</span></label>
<label><input type="radio" name="hours" value="24" checked><span>۱ روز</span></label>
<label><input type="radio" name="hours" value="48"><span>۲ روز</span></label>
<label><input type="radio" name="hours" value="168"><span>۱ هفته</span></label>
</div></fieldset><br>
<h2>روی تلویزیون</h2>
<div id="tv"><div id="card"><img src="{icon}" alt=""><div><b>پیام دوقی پلیر</b><span id="words" dir="auto"></span></div></div></div><br>
<button class="go" id="send" disabled>بفرست به همهٔ تلویزیون‌ها</button>
<p id="said" role="status"></p>
</form>
<section><h2>پیام‌های فعال</h2><ul id="list"></ul><p id="none">الان پیامی روی تلویزیون‌ها نیست.</p></section>
<br><section><h2>گزارش‌های مشکل</h2><ul id="reports"></ul><p id="fine">گزارشی نرسیده است.</p></section>
</div>
</main>
<script nonce="{nonce}">
'use strict'
const $ = (id) => document.getElementById(id), NAME = 'doghi-message-key'
let key = ''
const store = (k) => { try { k ? localStorage.setItem(NAME, k) : localStorage.removeItem(NAME) } catch {} }
try { key = localStorage.getItem(NAME) || '' } catch {}
// The owner's own link carries the key after "#", which no server is told; it leaves the address at once.
if (location.hash.length > 20) { key = decodeURIComponent(location.hash.slice(1)); history.replaceState(null, '', '/') }
const say = (text, kind) => { $('said').textContent = text; $('said').className = kind || '' }
async function ask(path, body) {
  const res = await fetch(path, { method: body ? 'POST' : 'GET', headers: { authorization: 'Bearer ' + key, 'content-type': 'application/json' }, body: body && JSON.stringify(body) })
  if (res.status === 401) { store(''); lock(true); throw new Error('key') }
  if (!res.ok) throw new Error(String(res.status))
  const got = await res.json()
  if (got.messages) draw(got.messages)
  if (got.reports) drawReports(got.reports)
}
function lock(wrong) {
  $('open').hidden = true; $('lock').hidden = false
  $('key').value = ''; $('key').placeholder = wrong ? 'کلید درست نبود، دوباره بنویس' : ''
}
const left = (until) => { const h = (until - Date.now()) / 36e5; const n = (x) => Math.max(1, Math.round(x)).toLocaleString('fa'); return h < 1 ? n(h * 60) + ' دقیقهٔ دیگر' : h < 48 ? n(h) + ' ساعت دیگر' : n(h / 24) + ' روز دیگر' }
function draw(messages) {
  $('none').hidden = messages.length > 0
  $('list').replaceChildren(...messages.slice().reverse().map((m) => {
    const li = document.createElement('li'), p = document.createElement('p'), row = document.createElement('div'), when = document.createElement('span'), off = document.createElement('button')
    p.textContent = m.text; p.dir = 'auto'
    when.textContent = (m.sticky ? 'تا زدن OK، ' : '') + 'تا ' + left(m.until)
    off.textContent = 'پاک کن'; off.type = 'button'; off.className = 'off'
    off.onclick = async () => { off.disabled = true; try { await ask('/remove', { id: m.id }); say('پاک شد.', 'good') } catch { off.disabled = false; say('پاک نشد. دوباره بزن.', 'bad') } }
    row.append(when, off); li.append(p, row); return li
  }))
}
function drawReports(reports) {
  $('fine').hidden = reports.length > 0
  $('reports').replaceChildren(...reports.map((r) => {
    const li = document.createElement('li'), p = document.createElement('p'), about = document.createElement('div'), row = document.createElement('div'), copy = document.createElement('button'), off = document.createElement('button')
    p.textContent = r.message; p.dir = 'auto'
    about.textContent = [r.code, new Date(r.at).toLocaleString('fa'), r.app, r.contact, r.logs].filter(Boolean).join(' | '); about.dir = 'auto'
    copy.textContent = 'کپی'; copy.type = 'button'; copy.className = 'copy'
    copy.onclick = async () => { try { await navigator.clipboard.writeText(about.textContent + '\n' + r.message); copy.textContent = 'کپی شد' } catch { copy.textContent = 'نشد' } }
    off.textContent = 'پاک کن'; off.type = 'button'; off.className = 'off'
    off.onclick = async () => { off.disabled = true; try { await ask('/reports/remove', { code: r.code }) } catch { off.disabled = false } }
    row.append(copy, off); li.append(p, about, row); return li
  }))
}
const field = (name) => document.querySelector('input[name=' + name + ']:checked').value
function show() {
  const text = $('text').value
  $('count').textContent = text.length + ' / 400'
  $('words').textContent = text.trim() || 'متن پیام اینجا دیده می‌شود.'
  $('tv').className = field('how') ? 'ask' : ''
  $('send').disabled = !text.trim()
}
$('write').oninput = show
$('write').onsubmit = async (e) => {
  e.preventDefault(); $('send').disabled = true; say('در حال فرستادن…')
  try { await ask('/send', { text: $('text').value, sticky: !!field('how'), hours: Number(field('hours')) }); $('text').value = ''; say('فرستاده شد. تا دو سه دقیقهٔ دیگر روی تلویزیون‌هاست.', 'good') }
  catch { say('فرستاده نشد. اینترنت را ببین و دوباره بزن.', 'bad') }
  show()
}
async function open() {
  try { await ask('/all'); store(key); $('lock').hidden = true; $('open').hidden = false; show(); ask('/reports').catch(() => {}) }
  catch (e) { if (e.message !== 'key') { $('open').hidden = false; $('lock').hidden = true; show(); say('به سرور نرسیدم. صفحه را دوباره باز کن.', 'bad') } }
}
$('lock').onsubmit = (e) => { e.preventDefault(); key = $('key').value.trim(); if (key) open() }
key ? open() : lock()
</script>
</body>
</html>`.replaceAll('{icon}', 'data:image/webp;base64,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')
