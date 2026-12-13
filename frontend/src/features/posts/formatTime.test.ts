import { describe, expect, it } from 'vitest'
import { formatDetail, formatRelative } from './formatTime'

const now = new Date('2026-12-13T03:00:00Z') // JST 12:00

describe('formatRelative', () => {
  it.each([
    ['2026-12-13T02:59:30Z', 'たった今'],
    ['2026-12-13T02:57:00Z', '3分前'],
    ['2026-12-12T22:00:00Z', '5時間前'],
    ['2026-12-05T03:00:00Z', '12月5日'],
    ['2025-12-05T03:00:00Z', '2025年12月5日'],
  ])('%s → %s', (iso, expected) => {
    expect(formatRelative(iso, now)).toBe(expected)
  })

  it('日付は日本時間で判定する', () => {
    // UTC では 12/4 だが JST では 12/5
    expect(formatRelative('2026-12-04T15:30:00Z', now)).toBe('12月5日')
  })
})

describe('formatDetail', () => {
  it('日本時間で年月日と時刻を表示する', () => {
    expect(formatDetail('2026-12-05T03:10:00Z')).toBe('2026年12月5日 12:10')
    expect(formatDetail('2026-12-04T15:05:00Z')).toBe('2026年12月5日 00:05')
  })
})
