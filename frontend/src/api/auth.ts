import { apiFetch, refreshAccessToken, setAccessToken, type AuthResponse } from './client'

/** 認証 API（docs/05_api.md A01〜A05）。 */

export type RegisterInput = {
  username: string
  displayName: string
  email: string
  password: string
}

export type LoginInput = {
  email: string
  password: string
}

/** A01: ユーザ登録。成功するとそのままログイン状態になる。 */
export async function register(input: RegisterInput): Promise<AuthResponse> {
  const result = await apiFetch<AuthResponse>('/auth/register', {
    method: 'POST',
    body: input,
    auth: false,
  })
  setAccessToken(result.accessToken)
  return result
}

/** A02: ログイン。 */
export async function login(input: LoginInput): Promise<AuthResponse> {
  const result = await apiFetch<AuthResponse>('/auth/login', {
    method: 'POST',
    body: input,
    auth: false,
  })
  setAccessToken(result.accessToken)
  return result
}

/** A04: アクセストークンの再発行。画面を開いたときにログイン状態を復元するのにも使う。 */
export function refresh(): Promise<AuthResponse> {
  return refreshAccessToken()
}

/** A05: ログアウト。通信に失敗しても、手元のアクセストークンは必ず捨てる。 */
export async function logout(): Promise<void> {
  try {
    await apiFetch<void>('/auth/logout', { method: 'POST', auth: false })
  } finally {
    setAccessToken(null)
  }
}
