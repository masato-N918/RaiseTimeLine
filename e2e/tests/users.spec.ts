import { uid } from '../fixtures/api.ts'
import { png } from '../fixtures/images.ts'
import { expect, test } from '../fixtures/test.ts'
import { naturalWidth } from '../pages/app.ts'

test.describe('E12 プロフィール（F09）', () => {
  test('表示名・自己紹介・アイコンの変更が、タイムラインにも反映される', async ({
    openApp,
    newUser,
  }) => {
    const user = await newUser()
    const content = `プロフィール ${uid()}`
    const displayName = `新しい名前${uid()}`
    await user.post(content)
    const app = await openApp(user)
    await app.openProfile(user.account.username)
    await app.page.getByRole('link', { name: 'プロフィールを編集' }).click()
    await app.page.getByLabel('表示名').fill(displayName)
    await app.page.getByLabel('自己紹介').fill('はじめまして')
    await app.page.getByLabel('画像を変更').setInputFiles(png(90, 90, [0, 160, 90]))
    await app.page.getByRole('button', { name: '保存' }).click()

    await expect(app.profile).toContainText(displayName)
    await expect(app.profile).toContainText('はじめまして')
    await expect.poll(() => naturalWidth(app.profile.locator('img'))).toBe(90)

    await app.openTimeline('following')
    await expect(app.post(content)).toContainText(displayName)
    await expect.poll(() => naturalWidth(app.post(content).locator('img'))).toBe(90)

    await test.step('アイコンを削除すると、既定のアイコンに戻る', async () => {
      await app.page.goto('/settings/profile')
      await app.page.getByRole('button', { name: '削除' }).click()
      await app.page.getByRole('button', { name: '保存' }).click()
      await expect(app.profile).toBeVisible()
      await app.openTimeline('following')
      await expect(app.post(content)).toBeVisible()
      await expect(app.post(content).locator('img')).toHaveCount(0)
    })
  })

  test('存在しないユーザ・投稿・URL では、見つからないことを伝える', async ({
    openApp,
    newUser,
  }) => {
    const app = await openApp(await newUser())
    await app.page.goto(`/users/x${uid()}`)
    await expect(app.page.getByText('このアカウントは存在しません')).toBeVisible()
    await app.page.goto('/posts/999999999')
    await expect(app.page.getByText('この投稿は存在しないか、削除されました')).toBeVisible()
    await app.page.goto('/no/such/page')
    await expect(app.page.getByRole('heading', { name: 'ページが見つかりません' })).toBeVisible()
    await app.page.getByRole('link', { name: 'タイムラインへ' }).click()
    await app.expectTimeline()
  })
})

test.describe('E13 フォロー（F10）', () => {
  test('フォローバックと解除ができ、「フォロー中」に反映される', async ({ openApp, newUser }) => {
    const [me, hanako] = [await newUser(), await newUser()]
    const content = `はなこの投稿 ${uid()}`
    await hanako.post(content)
    await hanako.follow(me.account.username)

    const app = await openApp(me)
    await app.openProfile(hanako.account.username)
    await expect(app.profile).toContainText('フォローされています')
    await app.followButton(hanako.account, 'フォローバック').click()
    await expect(app.unfollowButton(hanako.account)).toBeVisible()
    await app.openTimeline('following')
    await expect(app.post(content)).toBeVisible()

    await app.openProfile(hanako.account.username)
    await app.unfollowButton(hanako.account).click()
    await expect(app.followButton(hanako.account, 'フォローバック')).toBeVisible()
    await expect(app.profile.getByRole('link', { name: '0 フォロワー' })).toBeVisible()
    await app.openTimeline('following')
    await expect(app.page.getByText('ユーザをフォローするとここに投稿が表示されます')).toBeVisible()
  })

  test('フォロワー一覧のボタンは自分から見た状態で、自分の行には出ない', async ({
    openApp,
    newUser,
  }) => {
    const [me, hanako, jiro] = [await newUser(), await newUser(), await newUser()]
    await me.follow(hanako.account.username)
    await jiro.follow(hanako.account.username)
    const app = await openApp(me)
    await app.openProfile(hanako.account.username)
    await app.page.getByRole('link', { name: '2 フォロワー' }).click()
    await expect(app.userRow('フォロワー', me.account)).toBeVisible()
    await expect(app.userRow('フォロワー', me.account).getByRole('button')).toHaveCount(0)
    await app.userRow('フォロワー', jiro.account).getByRole('button').click()
    await expect(app.unfollowButton(jiro.account)).toBeVisible()
  })
})

test.describe('E14 ユーザ探索（F11）', () => {
  test('どの画面からも、名前かアイコンを押すとプロフィールが開く', async ({ openApp, newUser }) => {
    const [me, target] = [await newUser(), await newUser()]
    const { username, displayName } = target.account
    const postId = await target.post(`導線 ${uid()}`)
    await target.comment(postId, 'コメント')
    await target.like(postId)
    await target.follow(me.account.username)
    await me.follow(username)

    const app = await openApp(me)
    const screens: [string, () => ReturnType<typeof app.post>][] = [
      ['/?tab=following', () => app.page.getByRole('article')],
      [`/posts/${postId}`, () => app.page.getByRole('article')],
      [`/posts/${postId}`, () => app.comment('コメント')],
      [`/posts/${postId}/likes`, () => app.userRow('いいねしたユーザ', target.account)],
      [
        `/users/${me.account.username}/following`,
        () => app.userRow('フォロー中のユーザ', target.account),
      ],
      [`/users/${me.account.username}/followers`, () => app.userRow('フォロワー', target.account)],
      [`/search?q=${username}`, () => app.userRow('検索結果', target.account)],
    ]
    for (const [url, area] of screens) {
      await test.step(url, async () => {
        for (const name of [
          `${displayName}さんのプロフィール`,
          new RegExp(`^${displayName}( @|$)`),
        ]) {
          await app.page.goto(url)
          await area().getByRole('link', { name }).click()
          await expect(app.page).toHaveURL(new RegExp(`/users/${username}$`))
          await expect(app.profile).toContainText(displayName)
        }
      })
    }
    // 大文字の URL でも開ける
    await app.openProfile(username.toUpperCase())
    await expect(app.profile).toContainText(displayName)
  })

  test('40 件目付近からプロフィールを開いて戻ると、同じ位置に戻る', async ({
    openApp,
    newUser,
  }) => {
    const [me, target] = [await newUser(), await newUser()]
    const contents = Array.from({ length: 45 }, (_, i) => `${uid()} ${i + 1}番目`)
    for (const content of contents) await target.post(content)
    await me.follow(target.account.username)

    const app = await openApp(me)
    await app.openTimeline('following')
    const posts = app.page.getByRole('article')
    await posts.nth(19).scrollIntoViewIfNeeded()
    await expect.poll(() => posts.count()).toBeGreaterThanOrEqual(40)
    const post = posts.nth(39)
    await post.scrollIntoViewIfNeeded()
    const scrollY = () => app.page.evaluate(() => window.scrollY)
    const before = await scrollY()

    // 2 回目はプロフィールが読み込み済みですぐ表示されるので、動きが変わりやすい
    for (const visit of ['1 回目', '2 回目']) {
      await test.step(visit, async () => {
        await post
          .getByRole('link', { name: `${target.account.displayName}さんのプロフィール` })
          .click()
        await expect(app.profile).toBeVisible()
        await expect(posts).toHaveCount(20)
        expect(await scrollY(), '新しく開いた画面は先頭から表示する').toBe(0)
        await app.page.goBack()
        await expect(post).toBeInViewport()
        expect(Math.abs((await scrollY()) - before)).toBeLessThan(50)
      })
    }
  })
})

test.describe('E15 ユーザ検索（F12）', () => {
  test('大文字・@・日本語で見つかり、完全一致が先頭に出て、そのままフォローできる', async ({
    openApp,
    newUser,
  }) => {
    const id = `s${uid()}`
    const longer = await newUser({ username: `${id}_dev`, displayName: `さがす${id}` })
    const exact = await newUser({ username: id, displayName: `みつかる${id}` })
    const content = `検索から ${uid()}`
    await exact.post(content)
    const me = await newUser()
    const app = await openApp(me)
    await app.openTimeline()
    await app.page.getByRole('link', { name: '検索' }).click()

    const box = app.page.getByRole('searchbox', { name: 'ユーザを検索' })
    const rows = app.page.getByRole('list', { name: '検索結果' }).getByRole('listitem')
    for (const keyword of [id, id.toUpperCase(), `@${id}`]) {
      await box.fill(keyword)
      await expect(app.page).toHaveURL(`/search?q=${encodeURIComponent(keyword)}`)
      await expect(rows).toContainText([exact.account.displayName, longer.account.displayName])
    }
    await box.fill(`さがす${id}`)
    await expect(rows).toHaveCount(1)
    await expect(rows).toContainText(longer.account.displayName)

    // URL を直接開いても同じ結果が出る
    await app.page.goto(`/search?q=${id}`)
    await expect(rows).toHaveCount(2)
    await app.followButton(exact.account).click()
    await expect(app.unfollowButton(exact.account)).toBeVisible()
    await app.openTimeline('following')
    await expect(app.post(content)).toBeVisible()

    // 自分も結果に出るが、フォローボタンはない
    await app.page.goto(`/search?q=${me.account.username}`)
    await expect(rows).toHaveCount(1)
    await expect(rows.getByRole('button')).toHaveCount(0)
  })

  test('% は記号として扱い、21 人以上の結果は続きを読み込む', async ({ openApp, newUser }) => {
    const id = uid()
    // パスワードのハッシュ化が重いので、数人ずつ登録する
    for (let i = 0; i < 21; i += 7) {
      await Promise.all(Array.from({ length: 7 }, () => newUser({ displayName: `大勢${id}` })))
    }
    const app = await openApp(await newUser())
    await app.page.goto(`/search?q=${encodeURIComponent(`大勢${id}`)}`)
    const rows = app.page.getByRole('list', { name: '検索結果' }).getByRole('listitem')
    await expect(rows.first()).toBeVisible()
    await rows.last().scrollIntoViewIfNeeded()
    await expect(rows).toHaveCount(21)

    await app.page.getByRole('searchbox').fill(`${id}%`)
    await expect(app.page.getByText('に一致するユーザは見つかりませんでした')).toBeVisible()
  })
})
