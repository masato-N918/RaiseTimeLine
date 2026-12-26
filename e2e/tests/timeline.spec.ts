import { uid } from '../fixtures/api.ts'
import { expect, test } from '../fixtures/test.ts'

test('E08 25 件の投稿を 20 件ずつ、重複も抜けもなく読み込む（F06）', async ({
  openApp,
  newUser,
}) => {
  const user = await newUser()
  const contents = Array.from({ length: 25 }, (_, i) => `${uid()} ${i + 1}番目`)
  for (const content of contents) await user.post(content)

  const app = await openApp(user)
  // 続きの読み込みを止めておき、最初が 20 件であることを確かめてから通す
  let release = () => {}
  const held = new Promise<void>((resolve) => (release = resolve))
  await app.page.route('**/api/v1/timeline?*cursor=*', async (route) => {
    await held
    await route.continue()
  })
  await app.openTimeline('following')
  const posts = app.page.getByRole('article')
  await expect(posts).toHaveCount(20)
  await posts.last().scrollIntoViewIfNeeded()
  release()
  await expect(posts).toHaveCount(25)
  await expect(posts).toContainText(contents.toReversed())
})

test('E09 他のユーザの投稿が「新しい投稿 1件」で届き、押すと先頭に出る（F06）', async ({
  openApp,
  newUser,
}) => {
  const [reader, writer] = [await newUser(), await newUser()]
  await writer.post(`古い投稿 ${uid()}`)
  await reader.follow(writer.account.username)

  const app = await openApp(reader)
  // 約30秒ごとの問い合わせを、ブラウザの時計を進めて待たずに起こす
  await app.page.clock.install()
  await app.openTimeline('following')
  await expect(app.page.getByRole('article')).toHaveCount(1)

  const content = `新しい投稿です ${uid()}`
  await writer.post(content)
  const banner = app.page.getByRole('button', { name: '↑ 新しい投稿 1件' })
  await expect(async () => {
    await app.page.clock.fastForward('00:36')
    await expect(banner).toBeVisible({ timeout: 1000 })
  }).toPass({ timeout: 20_000 }) // サーバは最新の投稿 id を 5 秒キャッシュする
  await expect(app.post(content)).toHaveCount(0) // 押すまでは差し込まない

  await banner.click()
  await expect(app.page.getByRole('article').first()).toContainText(content)
  await expect(banner).toHaveCount(0)
})
