import { describe, expect, it, vi } from 'vitest'
import { ApiError } from '../../api/client'
import { applyApiError } from './applyApiError'

/** API のエラーをフォームに反映する（F01 9章）。 */

type Form = { username: string; email: string; password: string }
const FIELDS = ['username', 'email', 'password'] as const

describe('applyApiError', () => {
  it('ApiError でなければ（通信の例外など）共通の文言を返す', () => {
    const setError = vi.fn()

    expect(applyApiError<Form>(new TypeError('boom'), FIELDS, setError)).toBe(
      'エラーが発生しました。時間をおいて再度お試しください',
    )
    expect(setError).not.toHaveBeenCalled()
  })

  it('入力チェックのエラーは、フォームにある項目だけその下に出す', () => {
    const setError = vi.fn()
    const error = new ApiError(400, 'VALIDATION_ERROR', '入力内容を確認してください', [
      { field: 'username', message: 'このユーザIDは使用できません' },
      { field: 'unknown', message: 'フォームにない項目' },
    ])

    expect(applyApiError<Form>(error, FIELDS, setError)).toBeUndefined()
    expect(setError).toHaveBeenCalledTimes(1)
    expect(setError).toHaveBeenCalledWith('username', { message: 'このユーザIDは使用できません' })
  })

  it.each([
    ['USERNAME_TAKEN', 'username', 'このユーザIDは既に使われています'],
    ['EMAIL_TAKEN', 'email', 'このメールアドレスは既に登録されています'],
  ])('%s は %s の下に出す', (code, field, message) => {
    const setError = vi.fn()

    expect(applyApiError<Form>(new ApiError(409, code, message), FIELDS, setError)).toBeUndefined()
    expect(setError).toHaveBeenCalledWith(field, { message })
  })

  it('重複エラーでも、その項目がフォームになければ全体のエラーとして返す', () => {
    const setError = vi.fn()
    const error = new ApiError(409, 'EMAIL_TAKEN', 'このメールアドレスは既に登録されています')

    expect(applyApiError<{ username: string }>(error, ['username'], setError)).toBe(
      'このメールアドレスは既に登録されています',
    )
    expect(setError).not.toHaveBeenCalled()
  })

  it('項目に出せないエラー（ログイン失敗など）は、そのメッセージを返す', () => {
    const setError = vi.fn()
    const error = new ApiError(
      401,
      'INVALID_CREDENTIALS',
      'メールアドレスまたはパスワードが違います',
    )

    expect(applyApiError<Form>(error, FIELDS, setError)).toBe(
      'メールアドレスまたはパスワードが違います',
    )
    expect(setError).not.toHaveBeenCalled()
  })
})
