import { describe, expect, it } from 'vitest'
import { registerSchema } from './schemas'

const valid = {
  username: 'taro_dev',
  displayName: 'たろう',
  email: 'taro@example.com',
  password: 'passw0rd123',
  passwordConfirm: 'passw0rd123',
}

function errorsOf(input: Partial<typeof valid>) {
  const result = registerSchema.safeParse({ ...valid, ...input })
  return result.success
    ? {}
    : Object.fromEntries(result.error.issues.map((i) => [i.path[0], i.message]))
}

describe('registerSchema（F01 4章）', () => {
  it('正しい入力は通る', () => {
    expect(errorsOf({})).toEqual({})
  })

  it.each(['ab', 'a'.repeat(16), 'taro-dev', 'たろう'])('ユーザID %s は不可', (username) => {
    expect(errorsOf({ username }).username).toBe(
      'ユーザIDは3〜15文字の半角英数字と_で入力してください',
    )
  })

  it('表示名は前後の空白を除いて 1〜50 文字', () => {
    expect(errorsOf({ displayName: '   ' }).displayName).toBeDefined()
    expect(errorsOf({ displayName: 'あ'.repeat(51) }).displayName).toBeDefined()
    expect(errorsOf({ displayName: ' あ'.repeat(25) + ' ' }).displayName).toBeUndefined()
  })

  it('メール形式でないと不可', () => {
    expect(errorsOf({ email: 'taro' }).email).toBe('メールアドレスの形式が正しくありません')
  })

  it.each(['passw0r', 'password', '12345678'])('パスワード %s は不可', (password) => {
    expect(errorsOf({ password, passwordConfirm: password }).password).toBe(
      'パスワードは8文字以上で、英字と数字を含めてください',
    )
  })

  it('パスワードは UTF-8 で 72 バイトまで', () => {
    const ok = 'a1' + 'x'.repeat(70)
    const ng = 'a1' + 'あ'.repeat(24) // 2 + 72 = 74 バイト
    expect(errorsOf({ password: ok, passwordConfirm: ok }).password).toBeUndefined()
    expect(errorsOf({ password: ng, passwordConfirm: ng }).password).toBe(
      'パスワードは72バイト（半角72文字）以内で入力してください',
    )
  })

  it('確認用パスワードが違うと不可', () => {
    expect(errorsOf({ passwordConfirm: 'other0000' }).passwordConfirm).toBe(
      'パスワードが一致しません',
    )
  })
})
