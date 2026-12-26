import { uid } from '../fixtures/api.ts'
import { expect, test } from '../fixtures/test.ts'

test.describe('E10 いいね（F07）', () => {
  test('もう一度押すと取り消され、いいねした人は新しい順に並ぶ', async ({ openApp, newUser }) => {
    const [author, first, second] = [await newUser(), await newUser(), await newUser()]
    const postId = await author.post(`いいね ${uid()}`)
    await first.like(postId)
    await second.like(postId)

    const app = await openApp(author)
    await app.openPost(postId)
    const post = app.page.getByRole('article')
    await post.getByRole('button', { name: 'いいねする' }).click()
    await app.expectCounts(post, { likes: 3, comments: 0 })
    await post.getByRole('button', { name: 'いいねを取り消す' }).click()
    await app.expectCounts(post, { likes: 2, comments: 0 })
    await app.page.reload()
    await app.expectCounts(post, { likes: 2, comments: 0 })

    await post.getByRole('link', { name: 'いいね 2件' }).click()
    const rows = app.page.getByRole('list', { name: 'いいねしたユーザ' }).getByRole('listitem')
    await expect(rows).toContainText([second.account.displayName, first.account.displayName])
  })

  test('失敗したら、押す前の表示に戻してメッセージを出す', async ({ openApp, newUser, guard }) => {
    const user = await newUser()
    const postId = await user.post(`いいね失敗 ${uid()}`)
    const app = await openApp(user)
    await app.openPost(postId)
    guard.allow(/HTTP 500: .*\/likes\/me$/)
    let fail = () => {}
    const held = new Promise<void>((resolve) => (fail = resolve))
    await app.page.route('**/likes/me', async (route) => {
      await held
      await route.fulfill({ status: 500 })
    })

    const post = app.page.getByRole('article')
    await post.getByRole('button', { name: 'いいねする' }).click()
    // 応答を待たずに表示が変わる（NFR-41）
    await app.expectCounts(post, { likes: 1, comments: 0 })
    fail()
    await expect(post.getByRole('alert')).toHaveText('いいねできませんでした')
    await app.expectCounts(post, { likes: 0, comments: 0 })
    await expect(post.getByRole('button', { name: 'いいねする' })).toBeVisible()
  })
})

test.describe('E11 コメント（F08）', () => {
  test('自分のコメントだけを削除でき、件数が減る', async ({ openApp, newUser }) => {
    const [author, other] = [await newUser(), await newUser()]
    const [mine, others] = [`自分のコメント ${uid()}`, `他人のコメント ${uid()}`]
    const postId = await author.post(`コメント ${uid()}`)
    await other.comment(postId, others)
    await author.comment(postId, mine)

    const app = await openApp(author)
    await app.openPost(postId)
    const post = app.page.getByRole('article')
    await app.expectCounts(post, { likes: 0, comments: 2 })
    await expect(app.comment(others)).toBeVisible()
    await expect(app.comment(others).getByRole('button', { name: '削除' })).toHaveCount(0)

    await app.comment(mine).getByRole('button', { name: '削除' }).click()
    await app.page.getByRole('dialog').getByRole('button', { name: '削除する' }).click()
    await expect(app.comment(mine)).toHaveCount(0)
    await app.expectCounts(post, { likes: 0, comments: 1 })
  })

  test('開いている間に削除された投稿には、コメントできない', async ({ openApp, newUser }) => {
    const [author, other] = [await newUser(), await newUser()]
    const postId = await author.post(`消える投稿 ${uid()}`)
    const app = await openApp(other)
    await app.openPost(postId)
    await author.deletePost(postId)

    await app.page.getByLabel('コメントの本文').fill('間に合わなかった')
    await app.page.getByRole('button', { name: '送信' }).click()
    await expect(app.page.getByRole('alert')).toHaveText('この投稿は削除されました')
    await app.page.reload()
    await expect(app.page.getByText('この投稿は存在しないか、削除されました')).toBeVisible()
  })
})
