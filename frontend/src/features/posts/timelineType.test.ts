import { describe, expect, it } from 'vitest'
import { timelineTypeOf } from './timelineType'

describe('timelineTypeOf（URL の ?tab=、F06）', () => {
  it('tab=following なら「フォロー中」', () => {
    expect(timelineTypeOf(new URLSearchParams('tab=following'))).toBe('following')
  })

  it.each(['', 'tab=all', 'tab=unknown', 'tab=Following'])('%s なら「すべて」', (query) => {
    expect(timelineTypeOf(new URLSearchParams(query))).toBe('all')
  })
})
