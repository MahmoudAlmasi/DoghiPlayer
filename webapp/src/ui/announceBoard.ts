// Which message from the channel is on the screen, apart from the page so a test can run it: one at a
// time, the oldest first, none twice on this device (core's AnnouncementBoard).
import type { Announced } from '../tg/types'

/** After days away the newest few, not a queue of them. */
const MOST = 3
/** The ids kept as seen; a message is news for two days, so the old ones never come back. */
const KEPT = 50

/** What the page saved, whatever it holds: ids only. */
export const cleanSeen = (saved: unknown): number[] =>
    Array.isArray(saved) ? saved.filter((n): n is number => Number.isSafeInteger(n)).slice(-KEPT) : []

export const withSeen = (seen: readonly number[], ids: readonly number[]): number[] => [...new Set([...seen, ...ids])].slice(-KEPT)

/**
 * What belongs on the screen now, out of the messages the channel has: the one shown keeps its place
 * (with the words its post has now) until it is done or its post is gone. `skipped` are the ones too
 * many to show, to be kept as seen.
 */
export function nextShown(all: readonly Announced[], seen: readonly number[], shown: Announced | null): { show: Announced | null; skipped: number[] } {
    const waiting = all.filter((m) => !seen.includes(m.id))
    const same = shown && waiting.find((m) => m.id === shown.id)
    if (same) return { show: same.text === shown.text && same.sticky === shown.sticky ? shown : same, skipped: [] }
    const skipped = waiting.slice(0, Math.max(0, waiting.length - MOST)).map((m) => m.id)
    return { show: waiting[skipped.length] ?? null, skipped }
}
