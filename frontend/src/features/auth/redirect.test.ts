import type { Location } from 'react-router'
import { describe, expect, it } from 'vitest'
import { redirectTarget } from './redirect'

const loc = (pathname: string, search = '', hash = '') =>
  ({ pathname, search, hash, state: null, key: 'k' }) as Location

describe('redirectTarget（ログイン後に元の画面へ戻す）', () => {
  it('ログイン前に開こうとした画面へ戻す（クエリも残す）', () => {
    expect(redirectTarget({ from: loc('/users/hanako', '?tab=likes') })).toBe(
      '/users/hanako?tab=likes',
    )
  })

  it('元の画面がなければタイムライン', () => {
    expect(redirectTarget(null)).toBe('/')
    expect(redirectTarget({})).toBe('/')
  })

  it('ログイン・新規登録画面には戻さない', () => {
    expect(redirectTarget({ from: loc('/login') })).toBe('/')
    expect(redirectTarget({ from: loc('/signup') })).toBe('/')
  })
})
