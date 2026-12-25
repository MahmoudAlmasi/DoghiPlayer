// What DoghiPlayer's own page (message/worker.js, docs/messages.md) has to say to everybody who has the
// player open. The rules are the apps' (core's AnnouncementRules). Nothing about the viewer is sent.
export const ADDRESS: string = typeof __MESSAGES_URL__ === 'string' ? __MESSAGES_URL__ : 'https://doghi-message.somitv.workers.dev/now'
const MAX_CHARS = 400

export interface Announced {
    /** When it was sent, so a later one has a higher number. */
    id: number
    text: string
    /** Stays until OK is pressed; the others leave after `showMs`. */
    sticky: boolean
    showMs: number
}

/** The messages in an answer, the oldest first, or null for one that is none. */
export function readAnnounced(body: unknown): Announced[] | null {
    const messages = (body as { messages?: unknown } | null)?.messages
    if (!Array.isArray(messages)) return null
    return messages
        .flatMap((m: { id?: unknown; text?: unknown; sticky?: unknown } | null) => {
            const text = typeof m?.text === 'string' ? [...m.text.trim()].slice(0, MAX_CHARS).join('') : ''
            if (!text || !Number.isSafeInteger(m?.id) || (m!.id as number) <= 0) return []
            return [{ id: m!.id as number, text, sticky: m!.sticky === true, showMs: Math.min(45_000, 12_000 + text.length * 130) }]
        })
        .sort((a, b) => a.id - b.id)
}

/** What there is now; null when the page did not answer, which says nothing about the messages. */
export async function announced(): Promise<Announced[] | null> {
    try {
        const answer = await fetch(ADDRESS, { credentials: 'omit' })
        return answer.ok ? readAnnounced(await answer.json()) : null
    } catch {
        return null
    }
}
