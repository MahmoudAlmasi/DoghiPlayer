// A message from DoghiPlayer's owner (src/ui/Announce.tsx, docs/messages.md): a banner over any page that takes
// no focus and leaves by itself, or a window that stays until OK. None comes twice on a device.
import { mkdirSync } from 'node:fs'
import { expect, test, type Page } from '@playwright/test'
import { shotsDir } from './shots'

/** What the owner's page answers (message/worker.js). */
const say = (page: Page, message: { id: number; text: string; sticky?: boolean }) =>
    page.route('https://doghi-message.somitv.workers.dev/now', (route) => route.fulfill({ json: { messages: [message] }, headers: { 'Access-Control-Allow-Origin': '*' } }))
const banner = (page: Page) => page.locator('.announce')
const ask = (page: Page) => page.locator('.announce-ask')
const picture = async (page: Page, name: string) => {
    if (!process.env.SHOTS) return
    const dir = shotsDir('announce')
    mkdirSync(dir, { recursive: true })
    await page.screenshot({ path: `${dir}/${name}.png` })
}

for (const form of ['desktop', 'tv'] as const) {
    test(`a message shows on every page and takes nothing from it (${form})`, async ({ page }) => {
        await say(page, { id: 1, text: 'Back at nine tonight.' })
        await page.goto(form === 'tv' ? '/?tv=1' : '/')
        await expect(banner(page)).toHaveText(/Back at nine tonight\./)
        await expect(banner(page)).toHaveCount(1)
        await expect(ask(page)).toHaveCount(0)
        expect(await page.evaluate(() => !!document.activeElement?.closest('.announce'))).toBe(false)
        await picture(page, `banner-${form}`)
    })

    test(`one that has to be read stays until OK, and does not come back (${form})`, async ({ page }) => {
        await say(page, { id: 2, text: 'Please update today.', sticky: true })
        await page.goto(form === 'tv' ? '/?tv=1' : '/')
        await expect(ask(page)).toContainText('Please update today.')
        await expect(ask(page).getByRole('button')).toBeFocused()
        await picture(page, `window-${form}`)
        await page.waitForTimeout(700)
        await page.keyboard.press('Enter')
        await expect(ask(page)).toHaveCount(0)
        await page.reload()
        await page.waitForTimeout(2500)
        await expect(ask(page)).toHaveCount(0)
    })
}
