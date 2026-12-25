import assert from 'node:assert/strict'
import { test } from 'node:test'
import type { Announced } from '../tg/types'
import { cleanSeen, nextShown, withSeen } from './announceBoard.ts'

const said = (id: number, text = `m${id}`, sticky = false): Announced => ({ id, date: id, text, sticky, showMs: 12_000 })

test('the oldest unseen message is shown, and keeps its place while others come', () => {
    const one = nextShown([said(1), said(2)], [], null).show
    assert.equal(one?.id, 1)
    assert.equal(nextShown([said(1), said(2), said(3)], [], one).show, one)
    assert.equal(nextShown([said(1), said(2)], [1], null).show?.id, 2)
    assert.equal(nextShown([said(1), said(2)], [1, 2], null).show, null)
})

test('an edited post says its new words, a deleted one leaves', () => {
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
