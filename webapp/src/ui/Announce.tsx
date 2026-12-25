// A message from the channel on the page (docs/messages.md): a banner that leaves by itself and takes
// nothing from the remote or the mouse, or, for one that has to be read, a window with OK. The channel
// is looked at when the page opens and once a minute while it is in front.
import { createSignal, onCleanup, onMount, Show } from 'solid-js'
import { Portal } from 'solid-js/web'
import { t } from '../i18n'
import { api } from '../tg/rpc'
import type { Announced } from '../tg/types'
import { read, write } from '../store/kv'
import { cleanSeen, nextShown, withSeen } from './announceBoard'
import { openModal } from './confirmCore'
import './announce.css'

const LOOK_MS = 60_000
const SEEN = 'announced'

export function Announce() {
    const [shown, setShown] = createSignal<Announced | null>(null)
    /** In a video shown full screen only what is inside that element is seen. */
    const [host, setHost] = createSignal<Element>(document.body)
    let all: Announced[] = []
    let seen: number[] = []
    let timer = 0
    let look = 0
    let gone = false

    const settle = () => {
        const before = shown()
        const { show, skipped } = nextShown(all, seen, before)
        if (skipped.length) keep(skipped)
        if (show === before) return
        clearTimeout(timer)
        setShown(show)
        if (show && !show.sticky) timer = window.setTimeout(() => done(show.id), show.showMs)
    }
    const keep = (ids: number[]) => {
        seen = withSeen(seen, ids)
        write(SEEN, seen)
    }
    const done = (id: number) => {
        keep([id])
        settle()
    }
    const ask = async () => {
        clearTimeout(look)
        if (document.visibilityState === 'visible') {
            // Offline, or an account that cannot see the channel: nothing to say, and asked again.
            const found = await api.announced().catch(() => null)
            if (gone) return
            if (found) {
                all = found
                settle()
            }
        }
        clearTimeout(look)
        look = window.setTimeout(ask, LOOK_MS)
    }
    const place = () => setHost(document.fullscreenElement && document.fullscreenElement !== document.documentElement ? document.fullscreenElement : document.body)
    const seenAgain = () => document.visibilityState === 'visible' && void ask()

    onMount(async () => {
        place()
        document.addEventListener('fullscreenchange', place)
        document.addEventListener('visibilitychange', seenAgain)
        seen = cleanSeen(await read<unknown>(SEEN).catch(() => null))
        if (!gone) void ask()
    })
    onCleanup(() => {
        gone = true
        clearTimeout(timer)
        clearTimeout(look)
        document.removeEventListener('fullscreenchange', place)
        document.removeEventListener('visibilitychange', seenAgain)
    })

    return (
        <Show when={shown()}>
            {(m) => (
                <Show when={host()} keyed>
                    {(to) => (
                        <Portal mount={to}>
                            <Show when={m().sticky} fallback={<Banner text={m().text} />}>
                                <Window text={m().text} onOk={() => done(m().id)} />
                            </Show>
                        </Portal>
                    )}
                </Show>
            )}
        </Show>
    )
}

const Who = () => (
    <span class="announce-who">
        <img src="/icon-192.png" alt="" width="32" height="32" />
        DoghiPlayer
    </span>
)

function Banner(props: { text: string }) {
    return (
        <div class="announce" role="status">
            <Who />
            <p dir="auto">{props.text}</p>
        </div>
    )
}

/** A press meant for the page as the window came up is not an answer to it. */
const HOLD_MS = 600

function Window(props: { text: string; onOk: () => void }) {
    let dialog!: HTMLDialogElement
    let ok!: HTMLButtonElement
    const opened = performance.now()
    const early = () => performance.now() - opened < HOLD_MS
    let answered = false
    const answer = () => {
        if (answered) return
        answered = true
        props.onOk()
    }
    onMount(() => {
        const before = document.activeElement
        openModal(dialog)
        ok.focus()
        onCleanup(() => before instanceof HTMLElement && before.isConnected && before.focus())
    })
    return (
        <dialog ref={dialog} class="confirm announce-ask" aria-labelledby="announce-text" onCancel={(e) => early() && e.preventDefault()} onClose={answer}>
            <Who />
            <p id="announce-text" dir="auto">{props.text}</p>
            <div class="confirm-buttons">
                <button ref={ok} class="primary" onClick={() => !early() && answer()}>{t('common.ok')}</button>
            </div>
        </dialog>
    )
}
