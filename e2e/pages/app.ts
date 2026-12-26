import { expect, type Locator, type Page } from '@playwright/test'
import type { Account } from '../fixtures/api.ts'

/** 画面の操作のうち、複数のテストで使うもの。要素は role とラベルで探す。 */
export class App {
  constructor(readonly page: Page) {}

  // ---- 移動 ----

  async openTimeline(tab: 'all' | 'following' = 'all') {
    await this.page.goto(tab === 'all' ? '/' : '/?tab=following')
    await this.expectTimeline()
  }

  async openPost(postId: number) {
    await this.page.goto(`/posts/${postId}`)
    await expect(this.page.getByRole('article')).toBeVisible()
  }

  async openProfile(username: string) {
    await this.page.goto(`/users/${username}`)
    await expect(this.profile).toBeVisible()
  }

  async expectTimeline() {
    await expect(this.page.getByRole('heading', { name: 'ホーム' })).toBeVisible()
  }

  // ---- 認証 ----

  async signUp(account: Account) {
    await this.page.getByLabel('ユーザID').fill(account.username)
    await this.page.getByLabel('表示名').fill(account.displayName)
    await this.page.getByLabel('メールアドレス').fill(account.email)
    await this.page.getByRole('textbox', { name: /^パスワード（8文字以上/ }).fill(account.password)
    await this.page.getByRole('textbox', { name: 'パスワード（確認）' }).fill(account.password)
    await this.page.getByRole('button', { name: '登録する' }).click()
  }

  async logIn(email: string, password: string) {
    await this.page.getByLabel('メールアドレス').fill(email)
    await this.page.getByRole('textbox', { name: 'パスワード' }).fill(password)
    await this.page.getByRole('button', { name: 'ログイン', exact: true }).click()
  }

  // ---- 投稿 ----

  get postButton(): Locator {
    return this.page.getByRole('button', { name: '投稿', exact: true })
  }

  /** 画面から投稿し、一覧に出るまで待つ。 */
  async submitPost(content: string) {
    await this.page.getByPlaceholder('いまどうしてる？').fill(content)
    await this.postButton.click()
    await expect(this.post(content)).toBeVisible()
  }

  /** 本文で投稿カードを探す。 */
  post(content: string): Locator {
    return this.page.getByRole('article').filter({ hasText: content })
  }

  async expectCounts(post: Locator, counts: { likes: number; comments: number }) {
    await expect(post.getByRole('link', { name: `いいね ${counts.likes}件` })).toBeVisible()
    await expect(post.getByRole('link', { name: `コメント ${counts.comments}件` })).toBeVisible()
  }

  async submitComment(content: string) {
    await this.page.getByLabel('コメントの本文').fill(content)
    await this.page.getByRole('button', { name: '送信' }).click()
    await expect(this.comment(content)).toBeVisible()
  }

  comment(content: string): Locator {
    return this.page
      .getByRole('list', { name: 'コメント' })
      .getByRole('listitem')
      .filter({ hasText: content })
  }

  // ---- プロフィール ----

  get profile(): Locator {
    return this.page.getByRole('region', { name: 'プロフィール' })
  }
}
