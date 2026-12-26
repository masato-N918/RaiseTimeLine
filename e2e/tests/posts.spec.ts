import { uid } from '../fixtures/api.ts'
import { png } from '../fixtures/images.ts'
import { expect, test } from '../fixtures/test.ts'
import { naturalWidth } from '../pages/app.ts'

test.describe('E05 投稿の本文（F03）', () => {
  test('280 文字は投稿でき、281 文字は投稿できない', async ({ openApp, newUser }) => {
    const app = await openApp(await newUser())
    await app.openTimeline('following')
    const content = uid().padEnd(280, 'あ')
    const body = app.page.getByPlaceholder('いまどうしてる？')
    await body.fill(`${content}い`)
    await expect(app.postButton).toBeDisabled()
    await body.fill(content)
    await app.postButton.click()
    await expect(app.post(content)).toBeVisible()
  })

  test('script は実行されず文字として表示され、改行と URL が反映される', async ({
    openApp,
    newUser,
  }) => {
    const app = await openApp(await newUser())
    const url = `https://example.com/${uid()}`
    let dialogs = 0
    app.page.on('dialog', (d) => {
      dialogs++
      void d.dismiss()
    })
    const content = `<script>alert(1)</script><img src=x onerror=alert(1)>\n2行目 ${url}`
    await app.openTimeline('following')
    await app.page.getByPlaceholder('いまどうしてる？').fill(content)
    await app.postButton.click()

    const post = app.page.getByRole('article')
    await expect(post.getByText('<script>alert(1)</script>')).toBeVisible()
    await expect(post.getByRole('link', { name: url })).toHaveAttribute('href', url)
    // innerText は見た目どおりの改行を返す
    expect(await post.locator('p', { hasText: '<script>' }).innerText()).toBe(content)
    // 保存したものを読み直しても実行されない
    await app.page.reload()
    await expect(post.getByText('<script>alert(1)</script>')).toBeVisible()
    expect(dialogs).toBe(0)
  })
})

test.describe('E06 画像の投稿（F04）', () => {
  test('選んだ順に表示され、拡大して前後に移れる @smoke', async ({ openApp, newUser }) => {
    const app = await openApp(await newUser())
    await app.openTimeline('following')
    await app.page
      .getByLabel('画像を追加')
      .setInputFiles([png(120, 80, [220, 40, 40]), png(200, 100, [40, 40, 220])])
    await expect(app.page.getByRole('list', { name: '添付する画像' }).getByRole('img')).toHaveCount(
      2,
    )
    // 本文なし（画像だけ）でも投稿できる
    await app.postButton.click()

    const post = app.page.getByRole('article')
    // ストレージから実際に読み込めたことと、並び順を、元の画像の幅で確かめる
    await expect.poll(() => naturalWidth(post.locator('img').nth(0))).toBe(120)
    await expect.poll(() => naturalWidth(post.locator('img').nth(1))).toBe(200)

    await post.getByRole('button', { name: '画像1を拡大' }).click()
    await expect(app.page.getByRole('dialog', { name: '画像 1 / 2' })).toBeVisible()
    await app.page.keyboard.press('ArrowRight')
    const second = app.page.getByRole('dialog', { name: '画像 2 / 2' })
    await expect.poll(() => naturalWidth(second.getByRole('img'))).toBe(200)
    await app.page.keyboard.press('ArrowLeft')
    await expect(app.page.getByRole('dialog', { name: '画像 1 / 2' })).toBeVisible()
    await app.page.keyboard.press('Escape')
    await expect(app.page.getByRole('dialog')).toHaveCount(0)
  })

  test('拡張子だけ画像にしたファイルは投稿できない', async ({ openApp, newUser }) => {
    const user = await newUser()
    const app = await openApp(user)
    await app.openTimeline('following')
    await app.page.getByLabel('画像を追加').setInputFiles({
      name: 'fake.png',
      mimeType: 'image/png',
      buffer: Buffer.from('これは画像ではありません'),
    })
    const response = app.page.waitForResponse((r) => r.request().method() === 'POST')
    await app.postButton.click()
    expect((await response).status()).toBe(400)
    await expect(app.page.getByRole('alert')).toBeVisible()
    await app.openProfile(user.account.username)
    await expect(app.page.getByText('まだ投稿がありません')).toBeVisible()
  })
})

test('E07 編集しても件数は変わらず「編集済み」になり、削除すると一覧と投稿数から消える（F05）', async ({
  openApp,
  newUser,
}) => {
  const [author, other] = [await newUser(), await newUser()]
  const [before, after] = [`編集前 ${uid()}`, `編集後 ${uid()}`]
  const postId = await author.post(before)
  await other.like(postId)
  await other.comment(postId, 'コメント')

  const app = await openApp(author)
  await app.openProfile(author.account.username)
  await expect(app.profile).toContainText('1 投稿')
  await app.chooseMenu(app.post(before), '編集')
  const dialog = app.page.getByRole('dialog', { name: '投稿を編集' })
  await dialog.getByLabel('投稿の本文').fill(after)
  await dialog.getByRole('button', { name: '保存' }).click()
  await expect(app.post(after)).toContainText('編集済み')
  await app.expectCounts(app.post(after), { likes: 1, comments: 1 })
  await expect(app.post(before)).toHaveCount(0)

  await app.chooseMenu(app.post(after), '削除')
  await app.page.getByRole('dialog').getByRole('button', { name: '削除する' }).click()
  await expect(app.post(after)).toHaveCount(0)
  await app.page.reload()
  await expect(app.profile).toContainText('0 投稿')
  await expect(app.page.getByText('まだ投稿がありません')).toBeVisible()
})
