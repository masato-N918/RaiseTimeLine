import { randomUUID } from 'node:crypto'
import { expect, type APIRequestContext, type APIResponse } from '@playwright/test'

/** 他のテストや前回の実行と重ならない文字列（英小文字と数字 10 文字）。 */
export const uid = () => randomUUID().replaceAll('-', '').slice(0, 10)

export type Account = { username: string; displayName: string; email: string; password: string }

export type UploadFile = { name: string; mimeType: string; buffer: Buffer }

/** 登録に使う値。ユーザIDは 15 文字以内（F01）。 */
export function newAccount(overrides: Partial<Account> = {}): Account {
  const id = uid()
  return {
    username: `e2e_${id}`,
    displayName: `テスト${id}`,
    email: `e2e_${id}@example.com`,
    password: 'e2e-password-1',
    ...overrides,
  }
}

/**
 * 1 人のユーザとして API を呼ぶ。テストの準備（投稿・いいねなど）と、画面を通さない確認に使う。
 * 画面で確かめたい操作には使わない。
 */
export class UserApi {
  private constructor(
    private readonly request: APIRequestContext,
    readonly account: Account,
    private readonly token: string,
  ) {}

  static async register(request: APIRequestContext, account: Account): Promise<UserApi> {
    const { username, displayName, email, password } = account
    const response = await request.post('/api/v1/auth/register', {
      data: { username, displayName, email, password },
    })
    expect(response.status(), await response.text()).toBe(201)
    const { accessToken } = (await response.json()) as { accessToken: string }
    return new UserApi(request, account, accessToken)
  }

  /** 成功・失敗を問わず、そのままのレスポンスを返す。 */
  send(
    method: string,
    path: string,
    options: { data?: unknown; multipart?: FormData } = {},
  ): Promise<APIResponse> {
    return this.request.fetch(`/api/v1${path}`, {
      method,
      headers: { Authorization: `Bearer ${this.token}` },
      ...options,
    })
  }

  private async ok(...args: Parameters<UserApi['send']>): Promise<APIResponse> {
    const response = await this.send(...args)
    expect(response.ok(), `${args[0]} ${args[1]}: ${await response.text()}`).toBe(true)
    return response
  }

  /** 投稿して id を返す。 */
  async post(content: string): Promise<number> {
    const form = new FormData()
    form.append('content', content)
    const response = await this.ok('POST', '/posts', { multipart: form })
    return ((await response.json()) as { id: number }).id
  }

  async deletePost(postId: number) {
    await this.ok('DELETE', `/posts/${postId}`)
  }

  async like(postId: number) {
    await this.ok('PUT', `/posts/${postId}/likes/me`)
  }

  async comment(postId: number, content: string) {
    await this.ok('POST', `/posts/${postId}/comments`, { data: { content } })
  }

  async follow(username: string) {
    await this.ok('PUT', `/users/${username}/follow`)
  }
}
