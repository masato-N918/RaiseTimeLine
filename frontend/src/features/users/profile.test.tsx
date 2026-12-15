import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import type { Profile } from '../../api/users'
import { fakeApi, json } from '../../test/fakeApi'
import { mine, page, post, refresh, renderApp, TIMELINE } from '../../test/postFixtures'

/** プロフィール（F09）の画面テスト。ログインユーザは taro_dev（表示名「たろう」）。 */

function profile(username: string, overrides: Partial<Profile> = {}): Profile {
  return {
    username,
    displayName: username === 'taro_dev' ? 'たろう' : 'はなこ',
    bio: '',
    avatarUrl: null,
    createdAt: '2026-11-01T00:00:00Z',
    postCount: 0,
    followingCount: 0,
    followerCount: 0,
    isMe: username === 'taro_dev',
    isFollowing: false,
    isFollowedBy: false,
    ...overrides,
  }
}

const postsKey = (username: string) => `GET /users/${username}/posts?limit=20`

describe('S05 プロフィール（F09）', () => {
  it('他人のプロフィールでは情報と投稿一覧を表示し、編集ボタンは出さない', async () => {
    fakeApi({
      ...refresh,
      'GET /users/hanako': () =>
        json(200, profile('hanako', { bio: 'Java と React を\n勉強中です', postCount: 2 })),
      [postsKey('hanako')]: () => page([post(2), post(1)]),
    })
    renderApp('/users/hanako')

    const header = await screen.findByRole('region', { name: 'プロフィール' })
    expect(within(header).getByText('はなこ')).toBeInTheDocument()
    expect(within(header).getByText('@hanako')).toBeInTheDocument()
    expect(within(header).getByText(/Java と React を/)).toBeInTheDocument()
    expect(within(header).getByText('2026年11月')).toBeInTheDocument()
    expect(within(header).getByText('投稿').parentElement).toHaveTextContent('2 投稿')
    expect(within(header).getByText('フォロワー').parentElement).toHaveTextContent('0 フォロワー')
    expect(screen.queryByRole('link', { name: 'プロフィールを編集' })).not.toBeInTheDocument()
    expect(await screen.findAllByRole('article')).toHaveLength(2)
  })

  it('自分のプロフィールでは「プロフィールを編集」を表示する', async () => {
    fakeApi({
      ...refresh,
      'GET /users/taro_dev': () => json(200, profile('taro_dev')),
      [postsKey('taro_dev')]: () => page([]),
    })
    renderApp('/users/taro_dev')

    expect(await screen.findByRole('link', { name: 'プロフィールを編集' })).toHaveAttribute(
      'href',
      '/settings/profile',
    )
    expect(await screen.findByText('まだ投稿がありません')).toBeInTheDocument()
  })

  it('存在しないユーザなら「このアカウントは存在しません」と表示する', async () => {
    fakeApi({
      ...refresh,
      'GET /users/nobody': () =>
        json(404, { code: 'USER_NOT_FOUND', message: 'このユーザは存在しません' }),
    })
    renderApp('/users/nobody')

    expect(await screen.findByText('このアカウントは存在しません')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'タイムラインへ' })).toHaveAttribute('href', '/')
  })

  it('タイムラインの投稿者名からプロフィールへ移れる（F11）', async () => {
    fakeApi({
      ...refresh,
      [TIMELINE]: () => page([post(1)]),
      'GET /users/hanako': () => json(200, profile('hanako', { postCount: 1 })),
      [postsKey('hanako')]: () => page([post(1)]),
    })
    const user = userEvent.setup()
    renderApp()

    const card = await screen.findByRole('article')
    await user.click(within(card).getByRole('link', { name: 'はなこさんのプロフィール' }))

    expect(await screen.findByRole('region', { name: 'プロフィール' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'はなこ' })).toBeInTheDocument()
  })
})

describe('S06 プロフィール編集（F09）', () => {
  it('表示名・自己紹介を保存すると、プロフィール・サイドメニュー・自分の投稿に反映される', async () => {
    const api = fakeApi({
      ...refresh,
      'GET /users/taro_dev': () => json(200, profile('taro_dev', { bio: '前の自己紹介' })),
      [postsKey('taro_dev')]: () => page([mine(1)]),
      'PATCH /users/me': () =>
        json(200, profile('taro_dev', { displayName: 'たろう🌸', bio: '新しい自己紹介' })),
    })
    const user = userEvent.setup()
    renderApp('/users/taro_dev')

    await screen.findByRole('article', { name: 'たろうさんの投稿' })
    await user.click(screen.getByRole('link', { name: 'プロフィールを編集' }))

    const displayName = await screen.findByRole('textbox', { name: /表示名/ })
    const bio = screen.getByRole('textbox', { name: /自己紹介/ })
    expect(displayName).toHaveValue('たろう')
    expect(bio).toHaveValue('前の自己紹介')
    await user.clear(displayName)
    await user.type(displayName, 'たろう🌸')
    await user.clear(bio)
    await user.type(bio, '新しい自己紹介')
    expect(screen.getByText('残り 153 文字')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: '保存' }))

    // プロフィールに戻り、新しい表示名で表示される
    const header = await screen.findByRole('region', { name: 'プロフィール' })
    expect(within(header).getByText('たろう🌸')).toBeInTheDocument()
    expect(within(header).getByText('新しい自己紹介')).toBeInTheDocument()
    expect(screen.getByRole('article', { name: 'たろう🌸さんの投稿' })).toBeInTheDocument()
    expect(screen.getByRole('complementary')).toHaveTextContent('たろう🌸')
    const body = api.calls.find((c) => c.key === 'PATCH /users/me')!.init.body
    expect(JSON.parse(body as string)).toEqual({ displayName: 'たろう🌸', bio: '新しい自己紹介' })
  })

  it('入力が正しくなければ送信せずに項目ごとにエラーを表示する', async () => {
    const api = fakeApi({
      ...refresh,
      'GET /users/taro_dev': () => json(200, profile('taro_dev')),
    })
    const user = userEvent.setup()
    renderApp('/settings/profile')

    const displayName = await screen.findByRole('textbox', { name: /表示名/ })
    await user.clear(displayName)
    await user.type(displayName, '   ')
    await user.click(screen.getByRole('textbox', { name: /自己紹介/ }))
    await user.paste('😀'.repeat(161))
    expect(screen.getByText('残り -1 文字')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: '保存' }))

    expect(await screen.findByText('表示名は1〜50文字で入力してください')).toBeInTheDocument()
    expect(screen.getByText('自己紹介は160文字以内で入力してください')).toBeInTheDocument()
    expect(api.count('PATCH /users/me')).toBe(0)
  })

  it('サーバの入力エラーは項目の下に表示する', async () => {
    fakeApi({
      ...refresh,
      'GET /users/taro_dev': () => json(200, profile('taro_dev')),
      'PATCH /users/me': () =>
        json(400, {
          code: 'VALIDATION_ERROR',
          message: '入力内容に誤りがあります',
          details: [{ field: 'displayName', message: '表示名は1〜50文字で入力してください' }],
        }),
    })
    const user = userEvent.setup()
    renderApp('/settings/profile')

    await screen.findByRole('textbox', { name: /表示名/ })
    await user.click(screen.getByRole('button', { name: '保存' }))

    expect(await screen.findByText('表示名は1〜50文字で入力してください')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'プロフィールを編集' })).toBeInTheDocument()
  })
})
