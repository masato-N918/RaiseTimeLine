import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { fakeApi, json } from '../../test/fakeApi'
import { page, post, refresh, renderApp, TIMELINE } from '../../test/postFixtures'

/** いいね（F07）の画面テスト。ログインユーザは taro_dev。 */

/** 呼ばれてから resolve を呼ぶまで返らないレスポンス（押した直後の表示を確かめる）。 */
function deferred() {
  let resolve!: (response: Response) => void
  const promise = new Promise<Response>((r) => (resolve = r))
  return { promise, resolve }
}

const likeStatus = (postId: number, likeCount: number, likedByMe: boolean) =>
  json(200, { postId, likeCount, likedByMe })

describe('いいねボタン（F07）', () => {
  it('押した直後にいいね済み・件数+1 を表示し、サーバの値に合わせる', async () => {
    const put = deferred()
    const api = fakeApi({
      ...refresh,
      [TIMELINE]: () => page([post(1, { likeCount: 4 })]),
      'PUT /posts/1/likes/me': () => put.promise,
    })
    const user = userEvent.setup()
    renderApp()

    const card = await screen.findByRole('article')
    await user.click(within(card).getByRole('button', { name: 'いいねする' }))

    // API の応答を待たずに切り替わる（楽観的更新）
    expect(within(card).getByRole('button', { name: 'いいねを取り消す' })).toHaveAttribute(
      'aria-pressed',
      'true',
    )
    expect(within(card).getByLabelText('いいね 5件')).toBeInTheDocument()
    expect(api.count('PUT /posts/1/likes/me')).toBe(1)

    // 他のユーザも同時にいいねしていたら、サーバの件数に合わせる
    put.resolve(likeStatus(1, 7, true))
    expect(await within(card).findByLabelText('いいね 7件')).toBeInTheDocument()
  })

  it('いいね済みを押すと取り消す', async () => {
    const api = fakeApi({
      ...refresh,
      [TIMELINE]: () => page([post(1, { likeCount: 1, likedByMe: true })]),
      'DELETE /posts/1/likes/me': () => likeStatus(1, 0, false),
    })
    const user = userEvent.setup()
    renderApp()

    const card = await screen.findByRole('article')
    await user.click(within(card).getByRole('button', { name: 'いいねを取り消す' }))

    expect(within(card).getByRole('button', { name: 'いいねする' })).toBeInTheDocument()
    expect(within(card).getByLabelText('いいね 0件')).toBeInTheDocument()
    await waitFor(() => expect(api.count('DELETE /posts/1/likes/me')).toBe(1))
  })

  it('失敗したら表示を元に戻し「いいねできませんでした」と出す', async () => {
    fakeApi({
      ...refresh,
      [TIMELINE]: () => page([post(1, { likeCount: 2 })]),
      'PUT /posts/1/likes/me': () => json(500, { code: 'INTERNAL_ERROR', message: 'エラー' }),
    })
    const user = userEvent.setup()
    renderApp()

    const card = await screen.findByRole('article')
    await user.click(within(card).getByRole('button', { name: 'いいねする' }))

    expect(await within(card).findByRole('alert')).toHaveTextContent('いいねできませんでした')
    expect(within(card).getByRole('button', { name: 'いいねする' })).toBeInTheDocument()
    expect(within(card).getByLabelText('いいね 2件')).toBeInTheDocument()
  })

  it('削除済みの投稿なら「この投稿は削除されました」と出す', async () => {
    fakeApi({
      ...refresh,
      [TIMELINE]: () => page([post(1)]),
      'PUT /posts/1/likes/me': () =>
        json(404, { code: 'POST_NOT_FOUND', message: 'この投稿は存在しないか、削除されました' }),
    })
    const user = userEvent.setup()
    renderApp()

    const card = await screen.findByRole('article')
    await user.click(within(card).getByRole('button', { name: 'いいねする' }))

    expect(await within(card).findByRole('alert')).toHaveTextContent('この投稿は削除されました')
    expect(within(card).getByLabelText('いいね 0件')).toBeInTheDocument()
  })
})

describe('S09 いいねしたユーザ一覧（F07）', () => {
  it('いいね数を押すと、いいねしたユーザを表示する', async () => {
    const liker = (username: string, displayName: string, bio = '') => ({
      username,
      displayName,
      avatarUrl: null,
      bio,
      isMe: false,
      isFollowing: false,
      isFollowedBy: false,
    })
    fakeApi({
      ...refresh,
      [TIMELINE]: () => page([post(1, { likeCount: 2 })]),
      'GET /posts/1/likes?limit=20': () =>
        page([liker('jiro', 'じろう', 'Spring Boot 好き'), liker('hanako', 'はなこ')]),
    })
    const user = userEvent.setup()
    renderApp()

    await user.click(await screen.findByRole('link', { name: 'いいね 2件' }))

    expect(await screen.findByRole('heading', { name: 'いいねしたユーザ' })).toBeInTheDocument()
    const rows = within(await screen.findByRole('list', { name: 'いいねしたユーザ' })).getAllByRole(
      'listitem',
    )
    expect(rows).toHaveLength(2)
    expect(rows[0]).toHaveTextContent('じろう')
    expect(rows[0]).toHaveTextContent('@jiro')
    expect(rows[0]).toHaveTextContent('Spring Boot 好き')
    expect(rows[1]).toHaveTextContent('はなこ')
  })

  it('いいねが 0 件なら案内を出す', async () => {
    fakeApi({ ...refresh, 'GET /posts/1/likes?limit=20': () => page([]) })
    renderApp('/posts/1/likes')

    expect(await screen.findByText('まだいいねしたユーザはいません')).toBeInTheDocument()
  })
})
