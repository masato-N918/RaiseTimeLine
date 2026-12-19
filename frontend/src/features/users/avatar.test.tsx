import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { fakeApi, json } from '../../test/fakeApi'
import { mine, page, refresh, renderApp } from '../../test/postFixtures'
import { profile, userPostsKey as postsKey } from '../../test/userFixtures'
import { AVATAR_ERROR, MAX_AVATAR_BYTES, validateAvatar } from './avatar'

/** S06 プロフィール編集のアイコン（F09 A53・A54）。ログインユーザは taro_dev（表示名「たろう」）。 */

const NEW_URL = 'https://cdn.example.com/avatars/1/new.png'
const OLD_URL = 'https://cdn.example.com/avatars/1/old.png'

function image(name: string, type: string, size = 100) {
  return new File([new Uint8Array(size)], name, { type })
}

/** アイコンの画像（alt="" なので role では取れない）の src。無ければ頭文字の既定アイコン。 */
function avatarSrc(container: HTMLElement) {
  return container.querySelector('img')?.getAttribute('src') ?? null
}

beforeEach(() => {
  // jsdom には URL.createObjectURL がない
  vi.stubGlobal('URL', Object.assign(URL, { createObjectURL: vi.fn(() => 'blob:preview') }))
  URL.revokeObjectURL = vi.fn()
})

describe('S06 アイコンの変更（F09）', () => {
  it('選んだ画像をプレビューし、保存するとプロフィールと自分の投稿に反映される', async () => {
    const api = fakeApi({
      ...refresh,
      'GET /users/taro_dev': () => json(200, profile('taro_dev')),
      [postsKey('taro_dev')]: () => page([mine(1)]),
      'PUT /users/me/avatar': () => json(200, { avatarUrl: NEW_URL }),
      'PATCH /users/me': () => json(200, profile('taro_dev', { avatarUrl: NEW_URL })),
    })
    const user = userEvent.setup()
    renderApp('/users/taro_dev')
    await screen.findByRole('article', { name: 'たろうさんの投稿' })
    await user.click(screen.getByRole('link', { name: 'プロフィールを編集' }))

    await user.upload(await screen.findByLabelText('画像を変更'), image('me.png', 'image/png'))
    expect(avatarSrc(screen.getByTestId('avatar-preview'))).toBe('blob:preview')
    await user.click(screen.getByRole('button', { name: '保存' }))

    const header = await screen.findByRole('region', { name: 'プロフィール' })
    expect(avatarSrc(header)).toBe(NEW_URL)
    expect(avatarSrc(screen.getByRole('article', { name: 'たろうさんの投稿' }))).toBe(NEW_URL)
    // アイコンを先に送り、その後で表示名・自己紹介を送る
    expect(api.calls.map((c) => c.key).filter((k) => k.includes('/users/me'))).toEqual([
      'PUT /users/me/avatar',
      'PATCH /users/me',
    ])
    const form = api.calls.find((c) => c.key === 'PUT /users/me/avatar')!.init.body as FormData
    expect((form.get('avatar') as File).name).toBe('me.png')
  })

  it('アイコンを変えなければ表示名・自己紹介だけを送る', async () => {
    const api = fakeApi({
      ...refresh,
      'GET /users/taro_dev': () => json(200, profile('taro_dev', { avatarUrl: OLD_URL })),
      [postsKey('taro_dev')]: () => page([]),
      'PATCH /users/me': () => json(200, profile('taro_dev', { avatarUrl: OLD_URL })),
    })
    const user = userEvent.setup()
    renderApp('/settings/profile')

    expect(avatarSrc(await screen.findByTestId('avatar-preview'))).toBe(OLD_URL)
    await user.click(screen.getByRole('button', { name: '保存' }))

    await screen.findByRole('region', { name: 'プロフィール' })
    expect(api.count('PUT /users/me/avatar')).toBe(0)
    expect(api.count('DELETE /users/me/avatar')).toBe(0)
  })

  it('「削除」で既定のアイコンに戻す', async () => {
    const api = fakeApi({
      ...refresh,
      'GET /users/taro_dev': () => json(200, profile('taro_dev', { avatarUrl: OLD_URL })),
      [postsKey('taro_dev')]: () => page([]),
      'DELETE /users/me/avatar': () => new Response(null, { status: 204 }),
      'PATCH /users/me': () => json(200, profile('taro_dev')),
    })
    const user = userEvent.setup()
    renderApp('/settings/profile')

    await screen.findByTestId('avatar-preview')
    await user.click(screen.getByRole('button', { name: '削除' }))
    expect(avatarSrc(screen.getByTestId('avatar-preview'))).toBeNull()
    expect(screen.queryByRole('button', { name: '削除' })).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: '保存' }))

    const header = await screen.findByRole('region', { name: 'プロフィール' })
    expect(avatarSrc(header)).toBeNull()
    expect(api.count('DELETE /users/me/avatar')).toBe(1)
  })

  it.each([
    ['GIF', image('anim.gif', 'image/gif')],
    ['2MB 超', image('big.png', 'image/png', 2 * 1024 * 1024 + 1)],
  ])('%s の画像は選んだ時点でエラーを表示し、送らない', async (_, file) => {
    const api = fakeApi({
      ...refresh,
      'GET /users/taro_dev': () => json(200, profile('taro_dev')),
    })
    const user = userEvent.setup({ applyAccept: false })
    renderApp('/settings/profile')

    await user.upload(await screen.findByLabelText('画像を変更'), file)

    expect(screen.getByText('JPEG・PNG・WebP の2MB以下の画像を選んでください')).toBeInTheDocument()
    expect(avatarSrc(screen.getByTestId('avatar-preview'))).toBeNull()
    expect(api.count('PUT /users/me/avatar')).toBe(0)
  })

  it('サーバが画像を受け付けなければアイコン欄にエラーを出し、表示名・自己紹介は送らない', async () => {
    const api = fakeApi({
      ...refresh,
      'GET /users/taro_dev': () => json(200, profile('taro_dev')),
      'PUT /users/me/avatar': () =>
        json(400, {
          code: 'UNSUPPORTED_IMAGE_TYPE',
          message: '対応していない画像形式です',
          details: [
            { field: 'avatar', message: 'JPEG・PNG・WebP の2MB以下の画像を選んでください' },
          ],
        }),
    })
    const user = userEvent.setup()
    renderApp('/settings/profile')

    await user.upload(await screen.findByLabelText('画像を変更'), image('fake.png', 'image/png'))
    await user.click(screen.getByRole('button', { name: '保存' }))

    expect(
      await screen.findByText('JPEG・PNG・WebP の2MB以下の画像を選んでください'),
    ).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'プロフィールを編集' })).toBeInTheDocument()
    expect(api.count('PATCH /users/me')).toBe(0)
    expect(within(screen.getByTestId('avatar-preview')).queryByRole('img')).toBeNull()
  })
})

describe('validateAvatar（送る前の確認、F09 4章）', () => {
  it('JPEG・PNG・WebP の 2MB 以下を受け付ける', () => {
    for (const type of ['image/jpeg', 'image/png', 'image/webp']) {
      expect(validateAvatar(image('a', type, MAX_AVATAR_BYTES))).toBeUndefined()
    }
  })

  it('GIF（投稿画像では使える）や 2MB を超える画像は断る', () => {
    expect(validateAvatar(image('a.gif', 'image/gif'))).toBe(AVATAR_ERROR)
    expect(validateAvatar(image('a.png', 'image/png', MAX_AVATAR_BYTES + 1))).toBe(AVATAR_ERROR)
  })
})
