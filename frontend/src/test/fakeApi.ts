import { vi } from 'vitest'

/** fetch の差し替え。メソッドとパスごとに返すレスポンスを決め、呼ばれた内容を記録する。 */

type Handler = (init: RequestInit) => Response | Promise<Response>

export function json(status: number, body: unknown) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

export function authBody(accessToken = 'access-1', username = 'taro_dev') {
  return {
    accessToken,
    expiresIn: 900,
    user: { username, displayName: 'たろう', avatarUrl: null },
  }
}

export const unauthorized = () => json(401, { code: 'UNAUTHORIZED', message: '認証が必要です' })

export function fakeApi(routes: Record<string, Handler | Handler[]>) {
  const calls: { key: string; init: RequestInit }[] = []
  const counters = new Map<string, number>()
  const fetchMock = vi.fn(async (input: RequestInfo | URL, init: RequestInit = {}) => {
    const path = String(input).replace(/^\/api\/v1/, '')
    const key = `${init.method ?? 'GET'} ${path}`
    calls.push({ key, init })
    const route = routes[key]
    if (!route) {
      throw new Error(`想定していない API 呼び出し: ${key}`)
    }
    // 配列なら呼ばれた順に返す（最後の要素は何度でも返す）
    const n = counters.get(key) ?? 0
    counters.set(key, n + 1)
    const handler = Array.isArray(route) ? route[Math.min(n, route.length - 1)] : route
    return handler(init)
  })
  vi.stubGlobal('fetch', fetchMock)
  return {
    calls,
    count: (key: string) => calls.filter((c) => c.key === key).length,
  }
}
