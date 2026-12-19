import { describe, expect, it } from 'vitest'
import { MAX_POST_IMAGE_BYTES, validatePostImages } from './images'

/** 投稿画像を送る前の確認（F04 4章）。 */

function file(type: string, size = 100) {
  return new File([new Uint8Array(size)], 'image', { type })
}

describe('validatePostImages', () => {
  it('JPEG・PNG・GIF・WebP を受け付ける', () => {
    const files = ['image/jpeg', 'image/png', 'image/gif', 'image/webp'].map((t) => file(t))
    expect(validatePostImages(files, 0)).toBeUndefined()
  })

  it('すでに選んだ枚数と合わせて 4 枚まで', () => {
    expect(validatePostImages([file('image/png')], 3)).toBeUndefined()
    expect(validatePostImages([file('image/png')], 4)).toBe('画像は4枚まで添付できます')
    expect(validatePostImages([file('image/png'), file('image/png')], 3)).toBe(
      '画像は4枚まで添付できます',
    )
  })

  it('対応していない形式（SVG・HEIC など）は断る', () => {
    expect(validatePostImages([file('image/svg+xml')], 0)).toBe(
      'JPEG・PNG・GIF・WebP の画像を選んでください',
    )
    expect(validatePostImages([file('image/png'), file('image/heic')], 0)).toBe(
      'JPEG・PNG・GIF・WebP の画像を選んでください',
    )
  })

  it('1 枚 5MB まで', () => {
    expect(validatePostImages([file('image/png', MAX_POST_IMAGE_BYTES)], 0)).toBeUndefined()
    expect(validatePostImages([file('image/png', MAX_POST_IMAGE_BYTES + 1)], 0)).toBe(
      '1枚5MB以下の画像を選んでください',
    )
  })

  it('いくつも当てはまるときは、枚数 → 形式 → サイズの順に 1 つだけ伝える', () => {
    const tooBigSvg = file('image/svg+xml', MAX_POST_IMAGE_BYTES + 1)
    expect(validatePostImages([tooBigSvg], 4)).toBe('画像は4枚まで添付できます')
    expect(validatePostImages([tooBigSvg], 0)).toBe('JPEG・PNG・GIF・WebP の画像を選んでください')
  })
})
