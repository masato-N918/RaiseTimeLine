import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { fakeApi, json } from '../../test/fakeApi'
import { comment, commentsKey, page, post, refresh, renderApp } from '../../test/postFixtures'

/** コメント（F08）の画面テスト。ログインユーザは taro_dev。 */

const taro = { username: 'taro_dev', displayName: 'たろう', avatarUrl: null }

const commentItems = async () =>
  within(await screen.findByRole('list', { name: 'コメント' })).queryAllByRole('listitem')

describe('S04 コメント（F08）', () => {
  it('コメントを古い順に表示し、自分のコメントにだけ削除ボタンを出す', async () => {
    fakeApi({
      ...refresh,
      'GET /posts/1': () => json(200, post(1, { commentCount: 2 })),
      [commentsKey(1)]: () =>
        page([
          comment(10, 1, { content: 'fetch join を使うと解決できますよ' }),
          comment(11, 1, { content: 'ありがとう', author: taro, isMine: true }),
        ]),
    })
    renderApp('/posts/1')

    const items = await commentItems()
    expect(items).toHaveLength(2)
    expect(items[0]).toHaveTextContent('fetch join を使うと解決できますよ')
    expect(within(items[0]).queryByRole('button', { name: '削除' })).toBeNull()
    expect(within(items[1]).getByRole('button', { name: '削除' })).toBeInTheDocument()
  })

  it('コメントすると一覧の末尾に追加し、コメント数をサーバの値にする', async () => {
    const api = fakeApi({
      ...refresh,
      'GET /posts/1': () => json(200, post(1)),
      [commentsKey(1)]: () => page([]),
      'POST /posts/1/comments': () =>
        json(201, {
          comment: comment(20, 1, { content: '試してみます', author: taro, isMine: true }),
          commentCount: 1,
        }),
    })
    const user = userEvent.setup()
    renderApp('/posts/1')

    expect(await screen.findByText('まだコメントはありません')).toBeInTheDocument()
    const textarea = screen.getByRole('textbox', { name: 'コメントの本文' })
    const submit = screen.getByRole('button', { name: '送信' })
    // 空のときは送信できない
    expect(submit).toBeDisabled()

    await user.type(textarea, '試してみます')
    // 「送信中…」に変わる前に 2 回目のクリックが届いても、1 件だけ送る
    fireEvent.click(submit)
    fireEvent.click(submit)

    const items = await commentItems()
    expect(api.count('POST /posts/1/comments')).toBe(1)
    expect(items).toHaveLength(1)
    expect(items[0]).toHaveTextContent('試してみます')
    expect(screen.getByLabelText('コメント 1件')).toBeInTheDocument()
    expect(textarea).toHaveValue('')
    const body = api.calls.find((c) => c.key === 'POST /posts/1/comments')!.init.body
    expect(JSON.parse(body as string)).toEqual({ content: '試してみます' })
  })

  it('自分のコメントを削除すると一覧から消え、コメント数が減る', async () => {
    fakeApi({
      ...refresh,
      'GET /posts/1': () => json(200, post(1, { commentCount: 2 })),
      [commentsKey(1)]: () =>
        page([comment(10, 1), comment(11, 1, { content: '消す', author: taro, isMine: true })]),
      'DELETE /comments/11': () => json(200, { postId: 1, commentCount: 1 }),
    })
    const user = userEvent.setup()
    renderApp('/posts/1')

    const items = await commentItems()
    await user.click(within(items[1]).getByRole('button', { name: '削除' }))
    await user.click(
      within(screen.getByRole('dialog', { name: 'このコメントを削除しますか？' })).getByRole(
        'button',
        { name: '削除する' },
      ),
    )

    await waitFor(async () => expect(await commentItems()).toHaveLength(1))
    expect(screen.queryByText('消す')).toBeNull()
    expect(screen.getByLabelText('コメント 1件')).toBeInTheDocument()
    expect(screen.queryByRole('dialog')).toBeNull()
  })

  it('すでに削除されていたコメントは一覧から取り除き、コメント数を取り直す（F08 9章）', async () => {
    const api = fakeApi({
      ...refresh,
      // 別のタブで消したので、取り直すとコメント数は 1
      'GET /posts/1': [
        () => json(200, post(1, { commentCount: 2 })),
        () => json(200, post(1, { commentCount: 1 })),
      ],
      [commentsKey(1)]: () =>
        page([comment(10, 1), comment(11, 1, { content: '消す', author: taro, isMine: true })]),
      'DELETE /comments/11': () =>
        json(404, {
          code: 'COMMENT_NOT_FOUND',
          message: 'このコメントは存在しないか、削除されました',
        }),
    })
    const user = userEvent.setup()
    renderApp('/posts/1')

    const items = await commentItems()
    await user.click(within(items[1]).getByRole('button', { name: '削除' }))
    await user.click(
      within(screen.getByRole('dialog', { name: 'このコメントを削除しますか？' })).getByRole(
        'button',
        { name: '削除する' },
      ),
    )

    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull())
    expect(await commentItems()).toHaveLength(1)
    expect(screen.queryByText('消す')).toBeNull()
    expect(await screen.findByLabelText('コメント 1件')).toBeInTheDocument()
    expect(api.count('GET /posts/1')).toBe(2)
  })

  it('削除できなければダイアログにサーバの文言を出し、コメントは残す', async () => {
    fakeApi({
      ...refresh,
      'GET /posts/1': () => json(200, post(1, { commentCount: 1 })),
      [commentsKey(1)]: () =>
        page([comment(11, 1, { content: '消す', author: taro, isMine: true })]),
      'DELETE /comments/11': () =>
        json(403, { code: 'FORBIDDEN', message: 'この操作は許可されていません' }),
    })
    const user = userEvent.setup()
    renderApp('/posts/1')

    const items = await commentItems()
    await user.click(within(items[0]).getByRole('button', { name: '削除' }))
    const dialog = screen.getByRole('dialog', { name: 'このコメントを削除しますか？' })
    await user.click(within(dialog).getByRole('button', { name: '削除する' }))

    expect(await within(dialog).findByRole('alert')).toHaveTextContent(
      'この操作は許可されていません',
    )
    expect(await commentItems()).toHaveLength(1)
    expect(screen.getByLabelText('コメント 1件')).toBeInTheDocument()
  })

  it('タイムラインのコメント数を押すと投稿詳細に移る', async () => {
    fakeApi({
      ...refresh,
      'GET /timeline?type=all&limit=20': () => page([post(1, { commentCount: 3 })]),
      'GET /posts/1': () => json(200, post(1, { commentCount: 3 })),
      [commentsKey(1)]: () => page([]),
    })
    const user = userEvent.setup()
    renderApp()

    await user.click(await screen.findByRole('link', { name: 'コメント 3件' }))

    expect(await screen.findByRole('textbox', { name: 'コメントの本文' })).toBeInTheDocument()
  })
})
