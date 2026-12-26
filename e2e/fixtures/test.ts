import { test as base, expect } from '@playwright/test'
import { App } from '../pages/app.ts'
import { newAccount, UserApi, type Account } from './api.ts'
import { PageGuard } from './guard.ts'

type Fixtures = {
  /** 画面の異常の検知。わざとエラーを起こすときだけ guard.allow() を使う。 */
  guard: PageGuard
  /** 新しいユーザを API で登録する。 */
  newUser: (overrides?: Partial<Account>) => Promise<UserApi>
  /**
   * 別のブラウザとして画面を開く。ユーザを渡すとログイン済み、渡さなければ未ログイン。
   *
   * ログイン状態（storageState）を使い回さず、毎回ログインし直す。リフレッシュトークンは使うたびに変わり、
   * 古いものを送ると盗用とみなされてログインごと失効するため（F02 5章）。
   */
  openApp: (user?: UserApi) => Promise<App>
}

export const test = base.extend<Fixtures>({
  // Playwright は第1引数を分割代入の形でしか受け付けない
  // eslint-disable-next-line no-empty-pattern
  guard: async ({}, use) => {
    const guard = new PageGuard()
    await use(guard)
    guard.verify()
  },
  newUser: async ({ playwright, baseURL }, use) => {
    // ユーザごとに Cookie を分けるため、リクエストの入れ物も分ける
    const requests: Awaited<ReturnType<typeof playwright.request.newContext>>[] = []
    await use(async (overrides) => {
      const request = await playwright.request.newContext({ baseURL })
      requests.push(request)
      return UserApi.register(request, newAccount(overrides))
    })
    await Promise.all(requests.map((r) => r.dispose()))
  },
  openApp: async ({ browser, guard }, use) => {
    const contexts: Awaited<ReturnType<typeof browser.newContext>>[] = []
    await use(async (user) => {
      const context = await browser.newContext()
      contexts.push(context)
      guard.watch(context)
      if (user) {
        const { email, password } = user.account
        const response = await context.request.post('/api/v1/auth/login', {
          data: { email, password },
        })
        expect(response.status()).toBe(200)
      }
      return new App(await context.newPage())
    })
    await Promise.all(contexts.map((c) => c.close()))
  },
})

export { expect }
