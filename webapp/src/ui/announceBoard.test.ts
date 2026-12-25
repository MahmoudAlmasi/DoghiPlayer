import assert from 'node:assert/strict'
import { test } from 'node:test'
import { readAnnounced, type Announced } from './announceFeed.ts'
import { cleanSeen, nextShown, withSeen } from './announceBoard.ts'

const said = (id: number, text = `m${id}`, sticky = false): Announced => ({ id, text, sticky, showMs: 12_000 })

test('the oldest unseen message is shown, and keeps its place while others come', () => {
    const one = nextShown([said(1), said(2)], [], null).show
    assert.equal(one?.id, 1)
    assert.equal(nextShown([said(1), said(2), said(3)], [], one).show, one)
    assert.equal(nextShown([said(1), said(2)], [1], null).show?.id, 2)
    assert.equal(nextShown([said(1), said(2)], [1, 2], null).show, null)
})

test('a changed message says its new words, a removed one leaves', () => {
    assert.equal(nextShown([said(1, 'new')], [], said(1)).show?.text, 'new')
    assert.equal(nextShown([], [], said(1)).show, null)
})

test('after days away only the newest three come', () => {
    const { show, skipped } = nextShown([1, 2, 3, 4, 5].map((n) => said(n)), [], null)
    assert.equal(show?.id, 3)
    assert.deepEqual(skipped, [1, 2])
})

test('whatever was saved, the seen list is ids', () => {
    for (const junk of [undefined, null, 'x', 5, {}, ['1', null, 1.5, NaN]]) assert.deepEqual(cleanSeen(junk), [])
    assert.deepEqual(cleanSeen([1, 'a', 2]), [1, 2])
    assert.deepEqual(withSeen([1, 2], [2, 3]), [1, 2, 3])
    assert.equal(withSeen(Array.from({ length: 80 }, (_, i) => i), [99]).length, 50)
})

test('the page\'s answer is read, and garbage is no message', () => {
    for (const junk of [null, undefined, 5, 'x', [], {}, { messages: 5 }]) assert.equal(readAnnounced(junk), null)
    assert.deepEqual(readAnnounced({ messages: [null, 5, {}, { id: 1 }, { id: 2, text: ' ' }, { id: 3, text: 4 }, { text: 'x' }, { id: 'a', text: 'x' }, { id: -1, text: 'x' }] }), [])
    const [a, b] = readAnnounced({ messages: [{ id: 9, text: 'late', sticky: true }, { id: 8, text: ' x '.repeat(900), sticky: 'yes' }] })!
    assert.equal(a!.id, 8)
    assert.equal(a!.sticky, false)
    assert.equal(a!.text.length, 400)
    assert.deepEqual(b, { id: 9, text: 'late', sticky: true, showMs: 12_520 })
})
