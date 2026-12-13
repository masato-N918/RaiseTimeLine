import { describe, expect, it, vi } from 'vitest'
import { authBody, fakeApi, json, unauthorized } from '../test/fakeApi'
import {
  ApiError,
  apiFetch,
  getAccessToken,
  onSessionExpired,
  refreshAccessToken,
  setAccessToken,
} from './client'

const header = (init: RequestInit, name: string) =>
  (init.headers as Record<string, string> | undefined)?.[name]

describe('apiFetch', () => {
  it('アクセストークンを Authorization ヘッダに付け、Cookie を送る', async () => {
    const api = fakeApi({ 'GET /auth/me': () => json(200, { username: 'taro_dev' }) })
    setAccessToken('access-1')

    await apiFetch('/auth/me')

    expect(header(api.calls[0].init, 'Authorization')).toBe('Bearer access-1')
    expect(api.calls[0].init.credentials).toBe('include')
  })

  it('401 なら再発行して 1 回だけやり直す', async () => {
    const api = fakeApi({
      'GET /auth/me': [unauthorized, () => json(200, { username: 'taro_dev' })],
      'POST /auth/refresh': () => json(200, authBody('access-2')),
    })
    setAccessToken('expired')

    const me = await apiFetch<{ username: string }>('/auth/me')

    expect(me.username).toBe('taro_dev')
    expect(getAccessToken()).toBe('access-2')
    expect(header(api.calls[2].init, 'Authorization')).toBe('Bearer access-2')
    expect(api.count('GET /auth/me')).toBe(2)
  })

  it('再発行も 401 ならログイン切れを知らせる', async () => {
    fakeApi({ 'GET /auth/me': unauthorized, 'POST /auth/refresh': unauthorized })
    const listener = vi.fn()
    const unsubscribe = onSessionExpired(listener)

    await expect(apiFetch('/auth/me')).rejects.toMatchObject({ status: 401 })

    expect(listener).toHaveBeenCalledOnce()
    unsubscribe()
  })

  it('auth: false の API は 401 でも再発行しない（ログイン失敗など）', async () => {
    const api = fakeApi({
      'POST /auth/login': () =>
        json(401, {
          code: 'INVALID_CREDENTIALS',
          message: 'メールアドレスまたはパスワードが違います',
        }),
    })

    await expect(
      apiFetch('/auth/login', { method: 'POST', body: {}, auth: false }),
    ).rejects.toMatchObject({ code: 'INVALID_CREDENTIALS' })
    expect(api.count('POST /auth/refresh')).toBe(0)
  })

  it('エラーレスポンスの code・message・details を ApiError にする', async () => {
    fakeApi({
      'POST /auth/register': () =>
        json(400, {
          code: 'VALIDATION_ERROR',
          message: '入力内容に誤りがあります',
          details: [{ field: 'username', message: 'このユーザIDは使用できません' }],
        }),
    })

    const error = await apiFetch('/auth/register', { method: 'POST', body: {}, auth: false }).catch(
      (e: unknown) => e,
    )

    expect(error).toBeInstanceOf(ApiError)
    expect(error).toMatchObject({
      status: 400,
      code: 'VALIDATION_ERROR',
      details: [{ field: 'username', message: 'このユーザIDは使用できません' }],
    })
  })

  it('通信できないときは NETWORK_ERROR', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')))

    await expect(apiFetch('/auth/me')).rejects.toMatchObject({ status: 0, code: 'NETWORK_ERROR' })
  })
})

describe('refreshAccessToken', () => {
  it('同時に呼ばれても再発行は 1 回だけ（同じトークンを 2 回送ると失効するため）', async () => {
    const api = fakeApi({ 'POST /auth/refresh': () => json(200, authBody('access-2')) })

    const results = await Promise.all([
      refreshAccessToken(),
      refreshAccessToken(),
      refreshAccessToken(),
    ])

    expect(api.count('POST /auth/refresh')).toBe(1)
    expect(results.map((r) => r.accessToken)).toEqual(['access-2', 'access-2', 'access-2'])
  })

  it('同時に複数の API が 401 になっても、再発行は 1 回だけ', async () => {
    const api = fakeApi({
      'GET /a': [unauthorized, () => json(200, {})],
      'GET /b': [unauthorized, () => json(200, {})],
      'POST /auth/refresh': () => json(200, authBody('access-2')),
    })
    setAccessToken('expired')

    await Promise.all([apiFetch('/a'), apiFetch('/b')])

    expect(api.count('POST /auth/refresh')).toBe(1)
  })

  it('終わった後にもう一度呼べば、もう一度再発行する', async () => {
    const api = fakeApi({ 'POST /auth/refresh': () => json(200, authBody()) })

    await refreshAccessToken()
    await refreshAccessToken()

    expect(api.count('POST /auth/refresh')).toBe(2)
  })
})
