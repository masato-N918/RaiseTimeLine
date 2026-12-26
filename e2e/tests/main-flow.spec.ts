import { newAccount } from '../fixtures/api.ts'
import { expect, test } from '../fixtures/test.ts'

test('E01 登録 → 投稿 → 別ユーザのいいね・コメント → 件数 → フォロー @smoke', async ({
  openApp,
  newUser,
}) => {
  const hanako = newAccount()
  const content = `こんにちは ${hanako.username}`
  const reply = `コメントです ${hanako.username}`

  const hanakoApp = await openApp()
  await test.step('はなこが画面から登録すると、ログイン状態でタイムラインが出る', async () => {
    await hanakoApp.page.goto('/signup')
    await hanakoApp.signUp(hanako)
    await hanakoApp.expectTimeline()
  })

  await test.step('はなこが投稿すると、件数 0 で一覧に出る', async () => {
    await hanakoApp.submitPost(content)
    await hanakoApp.expectCounts(hanakoApp.post(content), { likes: 0, comments: 0 })
  })

  const jiro = await newUser()
  const jiroApp = await openApp(jiro)
  await test.step('じろうがプロフィールから投稿を開き、いいねとコメントをする', async () => {
    await jiroApp.openProfile(hanako.username)
    await jiroApp.post(content).getByText(content).click()
    await expect(jiroApp.page).toHaveURL(/\/posts\/\d+$/)
    const post = jiroApp.page.getByRole('article')
    await post.getByRole('button', { name: 'いいねする' }).click()
    await jiroApp.submitComment(reply)
    await jiroApp.expectCounts(post, { likes: 1, comments: 1 })
  })

  await test.step('はなこの画面にも件数とコメントが反映される', async () => {
    await hanakoApp.openTimeline('following')
    const post = hanakoApp.post(content)
    await hanakoApp.expectCounts(post, { likes: 1, comments: 1 })
    await post.getByRole('link', { name: 'コメント 1件' }).click()
    await expect(hanakoApp.comment(reply)).toContainText(jiro.account.displayName)
  })

  await test.step('じろうがはなこをフォローすると、「フォロー中」に投稿が出る', async () => {
    await jiroApp.openTimeline('following')
    await expect(jiroApp.post(content)).toHaveCount(0)

    await jiroApp.openProfile(hanako.username)
    const follow = jiroApp.profile.getByRole('button', {
      name: `${hanako.displayName}さんをフォロー`,
    })
    await follow.click()
    await expect(
      jiroApp.profile.getByRole('button', { name: `${hanako.displayName}さんのフォローを解除` }),
    ).toBeVisible()
    await expect(jiroApp.profile.getByRole('link', { name: '1 フォロワー' })).toBeVisible()

    await jiroApp.openTimeline('following')
    await expect(jiroApp.post(content)).toBeVisible()
  })
})
