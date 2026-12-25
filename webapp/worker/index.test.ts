// Which page a visitor gets (index.ts). `node --test worker/index.test.ts`
import assert from 'node:assert/strict'
import { test } from 'node:test'
import worker, { APK, type Env, wayFor } from './index.ts'

const LG = 'Mozilla/5.0 (Web0S; Linux/SmartTV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/79.0.3945.79 Safari/537.36 WebAppManager'
const SAMSUNG = 'Mozilla/5.0 (SMART-TV; LINUX; Tizen 6.0) AppleWebKit/537.36 (KHTML, like Gecko) 76.0.3809.146/6.0 TV Safari/537.36'
const HISENSE = 'Mozilla/5.0 (Linux; Android 9; HE55) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/88.0 Safari/537.36 VIDAA/6.0(Hisense;SmartTV;55A6G)'
const SONY = 'Mozilla/5.0 (Linux; Android 12; BRAVIA 4K VH22 Build/STT1; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/120.0 Safari/537.36'
const FIRE = 'Dalvik/2.1.0 (Linux; U; Android 9; AFTMM Build/PS7633)'
const PHONE = 'Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36'
const DESKTOP = 'Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36'

const env: Env = {
    ASSETS: { fetch: async (r) => new Response(new URL(r.url).pathname, { headers: { 'Content-Type': 'text/html' } }) },
}
const ask = (path: string, agent: string, headers: Record<string, string> = {}, method = 'GET') =>
    worker.fetch(new Request(`https://doghi.example${path}`, { method, headers: { Accept: 'text/html', 'User-Agent': agent, ...headers } }), env, { waitUntil() {} })

test('a television that has no app store for us gets the TV build, on every address of the page', async () => {
    for (const agent of [LG, SAMSUNG, HISENSE]) for (const path of ['/', '/watch/1/2', '/settings']) assert.equal(await (await ask(path, agent)).text(), '/tv/', `${agent} ${path}`)
})

test('an Android television, stick or tablet gets the app, a phone is asked, and either may stay in the browser', async () => {
    for (const agent of [SONY, FIRE]) {
        const answer = await ask('/', agent, { Accept: '*/*' })
        assert.equal(answer.status, 302)
        assert.equal(answer.headers.get('Location'), APK)
        assert.equal((await ask('/', agent, {}, 'HEAD')).headers.get('Location'), APK)
    }
    assert.match(await (await ask('/', PHONE)).text(), /href="\/apk"/)
    assert.equal(await (await ask('/?web=1', PHONE)).text(), '/')
    assert.equal(await (await ask('/chats', SONY)).text(), '/chats', 'only the front door sends to the app')
})

test('/apk is the app for everybody', async () => {
    for (const agent of [LG, PHONE, DESKTOP, '']) assert.equal((await ask('/apk', agent)).headers.get('Location'), APK)
})

test('a computer gets the page, and the choice by hand is kept', async () => {
    assert.equal(await (await ask('/', DESKTOP)).text(), '/')
    const picked = await ask('/?tv=1', DESKTOP)
    assert.equal(await picked.text(), '/tv/')
    assert.match(picked.headers.get('Set-Cookie') ?? '', /^doghiplayer-tv=1;/)
    assert.equal(await (await ask('/', DESKTOP, { Cookie: 'a=b; doghiplayer-tv=1' })).text(), '/tv/')
    assert.equal(await (await ask('/', LG, { Cookie: 'doghiplayer-tv=0' })).text(), '/')
})

test('files are passed on untouched, and an odd agent or cookie never throws', async () => {
    assert.equal(await (await ask('/licenses.txt', LG, { Accept: '*/*' })).text(), '/licenses.txt')
    for (const junk of ['', '\u007f', 'x'.repeat(10_000), 'doghiplayer-tv=9', ';;;=']) assert.doesNotThrow(() => wayFor(new URL('https://a/?tv=%'), junk, junk))
})
