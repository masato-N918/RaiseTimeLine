import { describe, expect, it } from 'vitest'
import { profileSchema } from './schemas'

/** プロフィール編集の入力チェック（F09 4章）。 */

const errorsOf = (input: { displayName: string; bio: string }) => {
  const result = profileSchema.safeParse(input)
  return result.success
    ? {}
    : Object.fromEntries(result.error.issues.map((i) => [i.path[0], i.message]))
}

describe('profileSchema', () => {
  it('表示名は前後の空白を除いて 1〜50 文字', () => {
    expect(profileSchema.parse({ displayName: '  たろう  ', bio: '' }).displayName).toBe('たろう')
    expect(errorsOf({ displayName: 'あ'.repeat(50), bio: '' })).toEqual({})
    expect(errorsOf({ displayName: 'あ'.repeat(51), bio: '' })).toEqual({
      displayName: '表示名は1〜50文字で入力してください',
    })
    expect(errorsOf({ displayName: '   ', bio: '' })).toEqual({
      displayName: '表示名は1〜50文字で入力してください',
    })
  })

  it('自己紹介は 160 文字まで（絵文字 1 つ＝1 文字）', () => {
    expect(errorsOf({ displayName: 'たろう', bio: '😀'.repeat(160) })).toEqual({})
    expect(errorsOf({ displayName: 'たろう', bio: '😀'.repeat(161) })).toEqual({
      bio: '自己紹介は160文字以内で入力してください',
    })
  })

  it('自己紹介は前後の空白を除き、3 つ以上続く改行を 2 つにまとめてから数える', () => {
    const bio = `  ${'あ'.repeat(80)}\n\n\n\n${'い'.repeat(78)}  `
    const parsed = profileSchema.parse({ displayName: 'たろう', bio })

    // 80 + 改行 2 + 78 = 160 文字
    expect(parsed.bio).toBe(`${'あ'.repeat(80)}\n\n${'い'.repeat(78)}`)
  })

  it('自己紹介は空でもよい', () => {
    expect(profileSchema.parse({ displayName: 'たろう', bio: '   ' }).bio).toBe('')
  })
})
