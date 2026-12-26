import AxeBuilder from '@axe-core/playwright'
import { uid } from '../fixtures/api.ts'
import { expect, test } from '../fixtures/test.ts'

test('X01 他人の投稿・未ログイン・自分のフォローは、API を直接呼んでも拒否される（NFR-02・NFR-03）', async ({
  openApp,
  newUser,
  request,
}) => {
  const [author, other] = [await newUser(), await newUser()]
  const content = `守られる投稿 ${uid()}`
  const postId = await author.post(content)

  const app = await openApp(other)
  await app.openPost(postId)
  await expect(app.page.getByRole('button', { name: '投稿のメニュー' })).toHaveCount(0)

  const edit = await other.send('PATCH', `/posts/${postId}`, { data: { content: '乗っ取り' } })
  expect(edit.status()).toBe(403)
  expect((await other.send('DELETE', `/posts/${postId}`)).status()).toBe(403)
  expect((await request.get('/api/v1/timeline')).status()).toBe(401)
  expect((await other.send('PUT', `/users/${other.account.username}/follow`)).status()).toBe(400)

  await app.page.reload()
  await expect(app.post(content)).toBeVisible()
})

test.describe('X02 障害時', () => {
  test('一覧の読み込みに失敗しても、再試行で復帰できる', async ({ openApp, newUser, guard }) => {
    const user = await newUser()
    const content = `復帰 ${uid()}`
    await user.post(content)
    const app = await openApp(user)
    guard.allow(/HTTP 503: .*\/timeline/)
    await app.page.route('**/api/v1/timeline?*', (r) => r.fulfill({ status: 503 }))
    await app.openTimeline('following')
    // 画面が自動で 3 回やり直してから（合計 約7秒）エラーを出す
    await expect(app.page.getByText('読み込みに失敗しました')).toBeVisible({ timeout: 15_000 })
    await app.page.unrouteAll()
    await app.page.getByRole('button', { name: '再試行' }).click()
    await expect(app.post(content)).toBeVisible()
  })

  test('投稿に失敗しても入力は消えず、送り直せる', async ({ openApp, newUser }) => {
    const app = await openApp(await newUser())
    const content = `送り直し ${uid()}`
    await app.openTimeline('following')
    await app.page.route('**/api/v1/posts', (r) => r.abort(), { times: 1 })
    const body = app.page.getByPlaceholder('いまどうしてる？')
    await body.fill(content)
    await app.postButton.click()
    await expect(app.page.getByRole('alert')).toContainText('通信に失敗しました')
    await expect(body).toHaveValue(content)
    await app.postButton.click()
    await expect(app.post(content)).toBeVisible()
    await expect(body).toHaveValue('')
  })

  test('投稿ボタンを続けて押しても、1 件だけ投稿される', async ({ openApp, newUser }) => {
    const user = await newUser()
    const app = await openApp(user)
    const content = `二重押し ${uid()}`
    await app.openTimeline('following')
    let sent = 0
    app.page.on('request', (r) => {
      if (r.method() === 'POST' && r.url().endsWith('/api/v1/posts')) sent++
    })
    await app.page.getByPlaceholder('いまどうしてる？').fill(content)
    await app.postButton.dblclick()
    await expect(app.post(content)).toHaveCount(1)
    await app.openProfile(user.account.username)
    await expect(app.profile).toContainText('1 投稿')
    expect(sent).toBe(1)
  })
})

test('X03 スマートフォンのタブバーとログアウト、横にはみ出さない表示（NFR-40） @smoke @mobile', async ({
  openApp,
  newUser,
}) => {
  // 折り返しにくい長い名前と本文で、はみ出しを起こしやすくする
  const user = await newUser({ displayName: `${uid()}${'W'.repeat(40)}` })
  const { username } = user.account
  const postId = await user.post(`${uid()}${'w'.repeat(200)}`)
  await user.comment(postId, 'w'.repeat(200))
  await user.like(postId)

  const app = await openApp(user)
  for (const url of [
    '/?tab=following',
    `/posts/${postId}`,
    `/posts/${postId}/likes`,
    `/users/${username}`,
    `/search?q=${username}`,
    '/settings/profile',
  ]) {
    await test.step(`${url} が横にはみ出さない`, async () => {
      await app.page.goto(url)
      await expect(app.page.getByText('読み込み中')).toHaveCount(0)
      await expect(app.page.getByRole('navigation', { name: 'タブバー' })).toBeVisible()
      const overflow = await app.page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      )
      expect(overflow).toBeLessThanOrEqual(0)
    })
  }

  const tabs = app.page.getByRole('navigation', { name: 'タブバー' })
  await tabs.getByRole('link', { name: 'ホーム' }).click()
  await app.expectTimeline()
  await tabs.getByRole('link', { name: 'プロフィール' }).click()
  await app.profile.getByRole('button', { name: 'ログアウト' }).click()
  await expect(app.page).toHaveURL(/\/login$/)
})

test.describe('X04 アクセシビリティ', () => {
  test('主要な画面に、重大な違反がない', async ({ openApp, newUser }) => {
    const user = await newUser()
    const postId = await user.post(`検査 ${uid()}`)
    await user.comment(postId, 'コメント')
    const guest = await openApp()
    const app = await openApp(user)
    const { username } = user.account
    const targets = [
      [guest, '/login'],
      [guest, '/signup'],
      [app, '/?tab=following'],
      [app, `/posts/${postId}`],
      [app, `/users/${username}`],
      [app, `/users/${username}/followers`],
      [app, `/search?q=${username}`],
      [app, '/settings/profile'],
    ] as const
    for (const [target, url] of targets) {
      await test.step(url, async () => {
        await target.page.goto(url)
        await expect(target.page.getByRole('heading', { level: 1 })).toBeAttached()
        await expect(target.page.getByText('読み込み中')).toHaveCount(0)
        const { violations } = await new AxeBuilder({ page: target.page }).analyze()
        const summary = violations.map((v) => `${v.impact} ${v.id}: ${v.nodes.length}件`)
        await test.info().attach(`axe ${url}`, { body: summary.join('\n') || '違反なし' })
        expect.soft(violations.filter((v) => v.impact === 'critical').map((v) => v.id)).toEqual([])
      })
    }
  })

  test('削除の確認は、キーボードだけで開いて閉じられる', async ({ openApp, newUser }) => {
    const user = await newUser()
    const content = `キーボード ${uid()}`
    await user.post(content)
    const app = await openApp(user)
    await app.openProfile(user.account.username)
    await app.post(content).getByRole('button', { name: '投稿のメニュー' }).press('Enter')
    await app.post(content).getByRole('menuitem', { name: '削除' }).press('Enter')
    const dialog = app.page.getByRole('dialog')
    await expect(dialog.getByRole('button', { name: 'キャンセル' })).toBeFocused()
    await app.page.keyboard.press('Escape')
    await expect(dialog).toHaveCount(0)
    await expect(app.post(content)).toBeVisible()
  })
})
