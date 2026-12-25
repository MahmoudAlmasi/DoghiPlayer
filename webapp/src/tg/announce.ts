// The messages whoever runs the channel sends to everybody who has DoghiPlayer open (docs/messages.md):
// its own posts that start with "#doghi". The rules are the apps' (core's AnnouncementRules). Reads
// only: nothing is marked read or written.
import type { TelegramClient } from '@mtcute/web'
import { rules } from '../rules'
import type { Announced } from './types'

/** The channel the messages come from, as the app has it (app/src/catalog). */
const CHANNEL = { id: -1005837574828, username: 'somi2009' }
/** Newest first, so the ones still news are among the first few. */
const RECENT = 10

/** The messages still news, the oldest first. Empty for an account that cannot see the channel. */
export async function announced(tg: TelegramClient): Promise<Announced[]> {
    const r = await rules()
    // Its number works for an account that knows the channel; its public name for every other.
    const peer = await tg.resolvePeer(CHANNEL.id).catch(() => tg.resolvePeer(CHANNEL.username))
    const now = Date.now() / 1000
    const found = new Map<number, Announced>()
    for (const tag of r.announcementTags()) {
        for (const post of await tg.searchMessages({ chatId: peer, query: tag, limit: RECENT })) {
            // In a group anybody could write the tag; a channel's posts are its own.
            if (!post.isChannelPost) continue
            const said = r.announcementOf(post.id, Math.floor(post.date.getTime() / 1000), post.text, now)
            if (said) found.set(post.id, { id: post.id, date: said.date, text: said.text, sticky: said.sticky, showMs: said.showMs })
        }
    }
    return [...found.values()].sort((a, b) => a.date - b.date || a.id - b.id)
}
