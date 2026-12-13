/**
 * API クライアント（fetch のラッパー）。
 *
 * - アクセストークンはこのモジュールの変数（メモリ）だけに持つ。localStorage には保存しない（F02 5章）。
 * - 認証が必要な API が 401 を返したら、Cookie のリフレッシュトークンで再発行して 1 回だけやり直す。
 * - 再発行が失敗したら「ログアウトした」ことを購読者（AuthProvider）に知らせる。
 */

const BASE_URL = '/api/v1'

export type FieldErrorDetail = { field: string; message: string }

/** API のエラーレスポンス（docs/05_api.md 1.2）。通信できなかったときは status 0。 */
export class ApiError extends Error {
  readonly status: number
  readonly code: string
  readonly details: FieldErrorDetail[]

  constructor(status: number, code: string, message: string, details: FieldErrorDetail[] = []) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
    this.details = details
  }
}

/** ログイン・再発行の結果（A01・A02・A04 のレスポンス）。 */
export type AuthResponse = {
  accessToken: string
  expiresIn: number
  user: UserSummary
}

export type UserSummary = {
  username: string
  displayName: string
  avatarUrl: string | null
}

let accessToken: string | null = null
let refreshing: Promise<AuthResponse> | null = null
const sessionExpiredListeners = new Set<() => void>()

export function setAccessToken(token: string | null) {
  accessToken = token
}

export function getAccessToken() {
  return accessToken
}

/** 再発行に失敗した（＝ログイン状態が切れた）ときに呼ばれる関数を登録する。戻り値で登録を解除する。 */
export function onSessionExpired(listener: () => void) {
  sessionExpiredListeners.add(listener)
  return () => {
    sessionExpiredListeners.delete(listener)
  }
}

type RequestOptions = {
  method?: string
  body?: unknown
  /** Authorization ヘッダを付けるか。既定は true。 */
  auth?: boolean
}

/** JSON の API を呼ぶ。2xx 以外は ApiError を投げる。 */
export async function apiFetch<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const { auth = true } = options
  const response = await send(path, options)
  if (response.status === 401 && auth) {
    // アクセストークンの期限切れなど。再発行してから 1 回だけやり直す
    try {
      await refreshAccessToken()
    } catch (error) {
      if (error instanceof ApiError && error.status === 401) {
        sessionExpiredListeners.forEach((listener) => listener())
      }
      throw error
    }
    return parse<T>(await send(path, options))
  }
  return parse<T>(response)
}

/**
 * Cookie のリフレッシュトークンでアクセストークンを再発行する。
 *
 * サーバはリフレッシュトークンを使うたびに新しくする（ローテーション）。同じトークンを2回送ると
 * 「盗まれた」と判断してログインごと失効させるため、同時に呼ばれても再発行は1回にまとめる。
 * 複数のタブで同時に再発行しないよう、Web Locks API があればタブをまたいで順番に実行する
 * （後から実行するタブは、前のタブが受け取った新しい Cookie を送ることになる）。
 */
export function refreshAccessToken(): Promise<AuthResponse> {
  if (!refreshing) {
    refreshing = withCrossTabLock(async () => {
      const result = await parse<AuthResponse>(
        await send('/auth/refresh', { method: 'POST', auth: false }),
      )
      accessToken = result.accessToken
      return result
    }).finally(() => {
      refreshing = null
    })
  }
  return refreshing
}

function withCrossTabLock<T>(task: () => Promise<T>): Promise<T> {
  const locks = typeof navigator !== 'undefined' ? navigator.locks : undefined
  if (!locks) {
    return task()
  }
  return locks.request('raisetimeline-token-refresh', task)
}

async function send(path: string, { method = 'GET', body, auth = true }: RequestOptions) {
  const headers: Record<string, string> = { Accept: 'application/json' }
  // FormData（multipart）のときは Content-Type を付けない（ブラウザが boundary 付きで付ける）
  const isForm = body instanceof FormData
  if (body !== undefined && !isForm) {
    headers['Content-Type'] = 'application/json'
  }
  if (auth && accessToken) {
    headers.Authorization = `Bearer ${accessToken}`
  }
  try {
    return await fetch(BASE_URL + path, {
      method,
      headers,
      body: body === undefined ? undefined : isForm ? body : JSON.stringify(body),
      // リフレッシュトークンの Cookie を送受信する
      credentials: 'include',
    })
  } catch {
    throw new ApiError(0, 'NETWORK_ERROR', '通信に失敗しました。時間をおいて再度お試しください')
  }
}

async function parse<T>(response: Response): Promise<T> {
  if (response.ok) {
    if (response.status === 204) {
      return undefined as T
    }
    return (await response.json()) as T
  }
  let payload: { code?: string; message?: string; details?: FieldErrorDetail[] } = {}
  try {
    payload = await response.json()
  } catch {
    // 本文が JSON でない（プロキシのエラーページなど）
  }
  throw new ApiError(
    response.status,
    payload.code ?? 'UNKNOWN_ERROR',
    payload.message ?? 'エラーが発生しました。時間をおいて再度お試しください',
    payload.details ?? [],
  )
}
