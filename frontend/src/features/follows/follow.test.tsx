import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { fakeApi, json } from '../../test/fakeApi'
import { page, post, refresh, renderApp, TIMELINE } from '../../test/postFixtures'
import { listUser, profile, userPostsKey } from '../../test/userFixtures'

/** フォロー（F10）と「フォロー中」タイムライン（F06）の画面テスト。ログインユーザは taro_dev。 */

/** 呼ばれてから resolve を呼ぶまで返らないレスポンス（押した直後の表示を確かめる）。 */
function deferred() {
  let resolve!: (response: Response) => void
  const promise = new Promise<Response>((r) => (resolve = r))
  return { promise, resolve }
}

const status = (isFollowing: boolean, isFollowedBy: boolean, followerCount: number) =>
  json(200, { username: 'hanako', isFollowing, isFollowedBy, followerCount })

const header = () => screen.findByRole('region', { name: 'プロフィール' })

describe('S05 プロフィールのフォローボタン（F10）', () => {
  it('「フォローされています」と「フォローバック」を表示し、押した直後にフォロー中・フォロワー数+1 になる', async () => {
    const put = deferred()
    const api = fakeApi({
      ...refresh,
      'GET /users/hanako': () =>
        json(200, profile('hanako', { isFollowedBy: true, followerCount: 8 })),
      [userPostsKey('hanako')]: () => page([]),
      'PUT /users/hanako/follow': () => put.promise,
      'GET /users/taro_dev': () => json(200, profile('taro_dev')),
    })
    const user = userEvent.setup()
    renderApp('/users/hanako')

    const region = await header()
    expect(within(region).getByText('フォローされています')).toBeInTheDocument()
    await user.click(within(region).getByRole('button', { name: 'はなこさんをフォローバック' }))

    // API の応答を待たずに切り替わる（楽観的更新）
    expect(
      within(region).getByRole('button', { name: 'はなこさんのフォローを解除' }),
    ).toHaveTextContent('フォロー中')
    expect(within(region).getByRole('link', { name: /フォロワー/ })).toHaveTextContent(
      '9 フォロワー',
    )
    expect(api.count('PUT /users/hanako/follow')).toBe(1)

    // 他のユーザも同時にフォローしていたら、サーバの件数に合わせる
    put.resolve(status(true, true, 10))
    await waitFor(() =>
      expect(within(region).getByRole('link', { name: /フォロワー/ })).toHaveTextContent(
        '10 フォロワー',
      ),
    )
  })

  it('フォロー中を押すと確認なしで解除する', async () => {
    const api = fakeApi({
      ...refresh,
      'GET /users/hanako': () =>
        json(200, profile('hanako', { isFollowing: true, followerCount: 1 })),
      [userPostsKey('hanako')]: () => page([]),
      'DELETE /users/hanako/follow': () => status(false, false, 0),
      'GET /users/taro_dev': () => json(200, profile('taro_dev')),
    })
    const user = userEvent.setup()
    renderApp('/users/hanako')

    const region = await header()
    await user.click(within(region).getByRole('button', { name: 'はなこさんのフォローを解除' }))

    expect(within(region).getByRole('button', { name: 'はなこさんをフォロー' })).toHaveTextContent(
      'フォローする',
    )
    expect(within(region).getByRole('link', { name: /フォロワー/ })).toHaveTextContent(
      '0 フォロワー',
    )
    await waitFor(() => expect(api.count('DELETE /users/hanako/follow')).toBe(1))
  })

  it('失敗したら元に戻して「フォローできませんでした」と表示する', async () => {
    fakeApi({
      ...refresh,
      'GET /users/hanako': () => json(200, profile('hanako', { followerCount: 3 })),
      [userPostsKey('hanako')]: () => page([]),
      'PUT /users/hanako/follow': () =>
        json(500, { code: 'INTERNAL_ERROR', message: 'サーバでエラーが発生しました' }),
    })
    const user = userEvent.setup()
    renderApp('/users/hanako')

    const region = await header()
    await user.click(within(region).getByRole('button', { name: 'はなこさんをフォロー' }))

    expect(await within(region).findByRole('alert')).toHaveTextContent('フォローできませんでした')
    expect(within(region).getByRole('button', { name: 'はなこさんをフォロー' })).toBeInTheDocument()
    expect(within(region).getByRole('link', { name: /フォロワー/ })).toHaveTextContent(
      '3 フォロワー',
    )
  })

  it('自分のプロフィールにはフォローボタンを出さない', async () => {
    fakeApi({
      ...refresh,
      'GET /users/taro_dev': () => json(200, profile('taro_dev', { followerCount: 2 })),
      [userPostsKey('taro_dev')]: () => page([]),
    })
    renderApp('/users/taro_dev')

    const region = await header()
    expect(within(region).getByRole('link', { name: 'プロフィールを編集' })).toBeInTheDocument()
    expect(within(region).queryByRole('button', { name: /フォロー/ })).not.toBeInTheDocument()
  })
})

describe('S07・S08 フォロー中一覧・フォロワー一覧（F10）', () => {
  it('フォロワー数からフォロワー一覧へ移り、各行に自分から見たフォローボタンを出す（自分の行は出さない）', async () => {
    fakeApi({
      ...refresh,
      'GET /users/hanako': () => json(200, profile('hanako', { followerCount: 3 })),
      [userPostsKey('hanako')]: () => page([]),
      'GET /users/hanako/followers?limit=20': () =>
        page([
          listUser('jiro', { isFollowing: true }),
          listUser('taro_dev'),
          listUser('saburo', { isFollowedBy: true, bio: 'よろしく' }),
        ]),
      'PUT /users/saburo/follow': () =>
        json(200, { username: 'saburo', isFollowing: true, isFollowedBy: true, followerCount: 1 }),
      'GET /users/taro_dev': () => json(200, profile('taro_dev')),
    })
    const user = userEvent.setup()
    renderApp('/users/hanako')

    await user.click(within(await header()).getByRole('link', { name: /フォロワー/ }))

    const list = await screen.findByRole('list', { name: 'フォロワー' })
    const rows = within(list).getAllByRole('listitem')
    expect(rows).toHaveLength(3)
    expect(within(rows[0]).getByRole('button', { name: 'jiroさんのフォローを解除' })).toBeVisible()
    expect(within(rows[1]).queryByRole('button')).not.toBeInTheDocument()
    expect(within(rows[2]).getByText('フォローされています')).toBeInTheDocument()
    expect(within(rows[2]).getByText('よろしく')).toBeInTheDocument()

    // 一覧の行からその場でフォローできる
    await user.click(within(rows[2]).getByRole('button', { name: 'saburoさんをフォローバック' }))
    expect(
      within(rows[2]).getByRole('button', { name: 'saburoさんのフォローを解除' }),
    ).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'フォロワー' })).toHaveAttribute('aria-current', 'page')
  })

  it('タブでフォロー中一覧に切り替えられ、行からプロフィールへ移れる', async () => {
    fakeApi({
      ...refresh,
      'GET /users/hanako': () => json(200, profile('hanako')),
      'GET /users/hanako/followers?limit=20': () => page([]),
      'GET /users/hanako/following?limit=20': () => page([listUser('jiro')]),
      'GET /users/jiro': () => json(200, profile('jiro', { displayName: 'じろう' })),
      [userPostsKey('jiro')]: () => page([]),
    })
    const user = userEvent.setup()
    renderApp('/users/hanako/followers')

    expect(await screen.findByText('まだフォロワーはいません')).toBeInTheDocument()
    await user.click(screen.getByRole('link', { name: 'フォロー中' }))
    const list = await screen.findByRole('list', { name: 'フォロー中のユーザ' })

    await user.click(within(list).getByRole('link', { name: 'jiroさんのプロフィール' }))
    expect(await screen.findByRole('heading', { name: 'じろう' })).toBeInTheDocument()
  })

  it('存在しないユーザなら「このアカウントは存在しません」と表示する', async () => {
    const notFound = () =>
      json(404, { code: 'USER_NOT_FOUND', message: 'このユーザは存在しません' })
    fakeApi({
      ...refresh,
      'GET /users/nobody': notFound,
      'GET /users/nobody/following?limit=20': notFound,
    })
    renderApp('/users/nobody/following')

    expect(await screen.findByText('このアカウントは存在しません')).toBeInTheDocument()
  })
})

describe('S03 「フォロー中」タブ（F06）', () => {
  it('タブを切り替えると type=following で読み込み、URL にタブを持つ', async () => {
    const api = fakeApi({
      ...refresh,
      [TIMELINE]: () => page([post(1, { content: 'すべての投稿' })]),
      'GET /timeline?type=following&limit=20': () =>
        page([post(2, { content: 'フォロー中の人の投稿' })]),
    })
    const user = userEvent.setup()
    renderApp()

    await screen.findByText('すべての投稿')
    await user.click(screen.getByRole('link', { name: 'フォロー中' }))

    expect(await screen.findByText('フォロー中の人の投稿')).toBeInTheDocument()
    expect(screen.queryByText('すべての投稿')).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'フォロー中' })).toHaveAttribute('aria-current', 'page')
    expect(api.count('GET /timeline?type=following&limit=20')).toBe(1)
  })

  it('「フォロー中」が空なら、フォローの案内と「すべて」へのリンクを出す', async () => {
    fakeApi({
      ...refresh,
      'GET /timeline?type=following&limit=20': () => page([]),
      [TIMELINE]: () => page([post(1, { content: 'すべての投稿' })]),
    })
    const user = userEvent.setup()
    renderApp('/?tab=following')

    expect(
      await screen.findByText('ユーザをフォローするとここに投稿が表示されます'),
    ).toBeInTheDocument()
    await user.click(screen.getByRole('link', { name: '「すべて」を見る' }))
    expect(await screen.findByText('すべての投稿')).toBeInTheDocument()
  })
})
