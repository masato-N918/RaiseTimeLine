import { describe, expect, it } from 'vitest'
import { checkContent, countChars, normalizeContent } from './content'

describe('countChars', () => {
  it('絵文字を1文字として数える', () => {
    expect(countChars('😀')).toBe(1)
    expect(countChars('あいう😀')).toBe(4)
  })
})

describe('normalizeContent', () => {
  it('前後の空白・改行を取り除く', () => {
    expect(normalizeContent('  \nこんにちは\n  ')).toBe('こんにちは')
  })

  it('3つ以上続く改行を2つにまとめる', () => {
    expect(normalizeContent('a\r\n\r\n\r\nb\n\n\n\nc\n\nd')).toBe('a\n\nb\n\nc\n\nd')
  })
})

describe('checkContent', () => {
  it('280文字ちょうどは投稿できる', () => {
    expect(checkContent('あ'.repeat(280))).toEqual({ remaining: 0, tooLong: false, empty: false })
  })

  it('281文字は超過', () => {
    expect(checkContent('あ'.repeat(281))).toMatchObject({ remaining: -1, tooLong: true })
  })

  it('空白だけは空として扱う', () => {
    expect(checkContent('  \n ')).toMatchObject({ empty: true, remaining: 280 })
  })
})
