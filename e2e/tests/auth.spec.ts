import { newAccount } from '../fixtures/api.ts'
import { expect, test } from '../fixtures/test.ts'
import { App } from '../pages/app.ts'

test.describe('E02 ログイン・ログアウト（F02）', () => {
  test('失敗のあと正しく入力すると、開こうとした画面に戻る @smoke', async ({
    openApp,
    newUser,
  }) => {
    const { account } = await newUser()
    const app = await openApp()
    await app.page.goto(`/users/${account.username}`)
    await expect(app.page).toHaveURL(/\/login$/)

    await app.logIn(account.email, 'wrong-password-1')
    await expect(app.page.getByRole('alert')).toContainText('メールアドレスまたはパスワード')

    await app.logIn(account.email, account.password)
    await expect(app.page).toHaveURL(new RegExp(`/users/${account.username}$`))
    await expect(app.profile).toContainText(account.displayName)
  })

  test('ブラウザを開き直しても、ログインしたままになる @smoke', async ({
    browser,
    guard,
    newUser,
    openApp,
  }) => {
    const { account } = await newUser()
    const before = await openApp()
    await before.page.goto('/login')
    await before.logIn(account.email, account.password)
    await before.expectTimeline()

    // 閉じる直前の Cookie だけを新しいブラウザに引き継ぐ（古いほうは二度と使わない）
    const storageState = await before.page.context().storageState()
    await before.page.context().close()
    const context = await browser.newContext({ storageState })
    guard.watch(context)
    const after = new App(await context.newPage())
    await after.openTimeline()
    await context.close()
  })

  test('ログアウトすると、戻るボタンでもタイムラインは見られない', async ({ openApp, newUser }) => {
    const app = await openApp(await newUser())
    await app.openTimeline()
    await app.page.getByRole('link', { name: '検索' }).click()
    await app.page.getByRole('button', { name: 'ログアウト' }).click()
    await expect(app.page).toHaveURL(/\/login$/)

    await app.page.goBack()
    await expect(app.page).toHaveURL(/\/login$/)
    await expect(app.page.getByRole('heading', { name: 'ホーム' })).toHaveCount(0)
  })
})

test.describe('E03 トークンの再発行（F02）', () => {
  test('アクセストークンが切れても、自動で再発行して続けられる', async ({ openApp, newUser }) => {
    const user = await newUser()
    const content = `再発行 ${user.account.username}`
    await user.post(content)
    const app = await openApp(user)
    await app.openTimeline()

    // 15 分待つ代わりに、次の 1 回だけ期限切れと同じ 401 を返す。再発行は本物のサーバに送られる
    await app.page.route('**/api/v1/timeline?type=following*', (r) => r.fulfill({ status: 401 }), {
      times: 1,
    })
    const refreshed = app.page.waitForResponse('**/api/v1/auth/refresh')
    await app.page.getByRole('link', { name: 'フォロー中' }).click()
    expect((await refreshed).status()).toBe(200)
    await expect(app.post(content)).toBeVisible()
  })

  test('リフレッシュトークンも使えなければ、ログイン画面に移る', async ({ openApp, newUser }) => {
    const app = await openApp(await newUser())
    await app.openTimeline()
    await app.page.context().clearCookies()
    await app.page.route('**/api/v1/timeline?type=following*', (r) => r.fulfill({ status: 401 }))
    await app.page.getByRole('link', { name: 'フォロー中' }).click()
    await expect(app.page).toHaveURL(/\/login$/)
  })
})

test.describe('E04 登録の入力エラー（F01）', () => {
  test('項目ごとにエラーが出て、直すと登録できる', async ({ openApp }) => {
    const account = newAccount()
    const app = await openApp()
    await app.page.goto('/signup')
    await app.signUp({ ...account, email: 'not-an-email', password: 'short1' })
    await expect(app.page.getByText('メールアドレスの形式が正しくありません')).toBeVisible()
    await expect(
      app.page.getByText('パスワードは8文字以上で、英字と数字を含めてください'),
    ).toBeVisible()
    await expect(app.page).toHaveURL(/\/signup$/)

    await app.signUp(account)
    await app.expectTimeline()
  })

  test('大文字小文字だけが違うユーザIDは使えない', async ({ openApp, newUser }) => {
    const { account } = await newUser()
    const app = await openApp()
    await app.page.goto('/signup')
    await app.signUp(newAccount({ username: account.username.toUpperCase() }))
    await expect(app.page.getByText('このユーザIDはすでに使われています')).toBeVisible()
  })
})
