import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { fakeApi, json } from '../../test/fakeApi'
import { page, post, refresh, renderApp } from '../../test/postFixtures'
import { listUser, profile, userPostsKey } from '../../test/userFixtures'
import { isKeywordTooLong, normalizeKeyword } from './keyword'

/** S11 ユーザ検索（F12）の画面テスト。ログインユーザは taro_dev。 */

const searchKey = (q: string) => `GET /users?${new URLSearchParams({ q, limit: '20' })}`

describe('キーワードの正規化', () => {
  it('前後の空白と先頭の @ を取り除く', () => {
    expect(normalizeKeyword('  @hanako ')).toBe('hanako')
    expect(normalizeKeyword('@ hana')).toBe('hana')
    expect(normalizeKeyword('@')).toBe('')
    expect(normalizeKeyword('a@b')).toBe('a@b')
  })

  it('50 文字（絵文字1つ＝1文字）を超えたら長すぎる', () => {
    expect(isKeywordTooLong('😀'.repeat(50))).toBe(false)
    expect(isKeywordTooLong('あ'.repeat(51))).toBe(true)
  })
})

describe('S11 ユーザ検索（F12）', () => {
  it('未入力なら案内を出し、API を呼ばない', async () => {
    const api = fakeApi({ ...refresh })
    renderApp('/search')

    expect(await screen.findByText('ユーザIDや名前で検索できます')).toBeInTheDocument()
    expect(api.calls.filter((c) => c.key.startsWith('GET /users'))).toHaveLength(0)
  })

  it('入力が止まってから 1 回だけ検索し、結果を出す。自分の行にはフォローボタンを出さない', async () => {
    const api = fakeApi({
      ...refresh,
      [searchKey('hana')]: () =>
        page([
          listUser('hanako', { displayName: 'はなこ', isFollowedBy: true, bio: 'よろしく' }),
          listUser('taro_dev', { displayName: 'たろう' }),
        ]),
    })
    const user = userEvent.setup()
    renderApp('/search')

    await user.type(await screen.findByRole('searchbox', { name: 'ユーザを検索' }), '@hana')

    const list = await screen.findByRole('list', { name: '検索結果' })
    const rows = within(list).getAllByRole('listitem')
    expect(rows).toHaveLength(2)
    expect(within(rows[0]).getByText('フォローされています')).toBeInTheDocument()
    expect(within(rows[0]).getByText('よろしく')).toBeInTheDocument()
    expect(within(rows[1]).queryByRole('button')).not.toBeInTheDocument()
    // 1 文字ごとではなく、入力が止まってから先頭の @ を除いて 1 回だけ呼ぶ
    expect(api.count(searchKey('hana'))).toBe(1)
    expect(api.calls.filter((c) => c.key.startsWith('GET /users?'))).toHaveLength(1)
  })

  it('URL の ?q= を開くとその検索結果を出す', async () => {
    fakeApi({
      ...refresh,
      [searchKey('hana')]: () => page([listUser('hanako', { displayName: 'はなこ' })]),
    })
    renderApp('/search?q=hana')

    expect(await screen.findByRole('searchbox', { name: 'ユーザを検索' })).toHaveValue('hana')
    expect(await screen.findByText('はなこ')).toBeInTheDocument()
  })

  it('一致するユーザがいなければ、そのキーワードで見つからなかったと出す', async () => {
    fakeApi({ ...refresh, [searchKey('nobody')]: () => page([]) })
    renderApp('/search?q=nobody')

    expect(
      await screen.findByText('"nobody" に一致するユーザは見つかりませんでした'),
    ).toBeInTheDocument()
  })

  it('51 文字以上なら API を呼ばずにエラーを出す', async () => {
    const api = fakeApi({ ...refresh })
    renderApp(`/search?q=${'あ'.repeat(51)}`)

    expect(await screen.findByRole('alert')).toHaveTextContent(
      '検索キーワードを50文字以内で入力してください',
    )
    expect(api.calls.filter((c) => c.key.startsWith('GET /users'))).toHaveLength(0)
  })

  it('×で入力を消すと案内に戻る', async () => {
    fakeApi({ ...refresh, [searchKey('hana')]: () => page([listUser('hanako')]) })
    const user = userEvent.setup()
    renderApp('/search?q=hana')

    await screen.findByRole('list', { name: '検索結果' })
    await user.click(screen.getByRole('button', { name: '入力を消す' }))

    expect(screen.getByRole('searchbox', { name: 'ユーザを検索' })).toHaveValue('')
    expect(await screen.findByText('ユーザIDや名前で検索できます')).toBeInTheDocument()
  })

  it('行のフォローボタンでその場でフォローでき、行を押すとプロフィールへ移る', async () => {
    const api = fakeApi({
      ...refresh,
      [searchKey('hana')]: () => page([listUser('hanako', { displayName: 'はなこ' })]),
      'PUT /users/hanako/follow': () =>
        json(200, { username: 'hanako', isFollowing: true, isFollowedBy: false, followerCount: 1 }),
      'GET /users/hanako': () => json(200, profile('hanako', { isFollowing: true })),
      [userPostsKey('hanako')]: () => page([]),
      'GET /users/taro_dev': () => json(200, profile('taro_dev')),
    })
    const user = userEvent.setup()
    renderApp('/search?q=hana')

    const list = await screen.findByRole('list', { name: '検索結果' })
    await user.click(within(list).getByRole('button', { name: 'はなこさんをフォロー' }))
    expect(
      within(list).getByRole('button', { name: 'はなこさんのフォローを解除' }),
    ).toHaveTextContent('フォロー中')
    await waitFor(() => expect(api.count('PUT /users/hanako/follow')).toBe(1))

    await user.click(within(list).getByRole('link', { name: 'はなこさんのプロフィール' }))
    expect(await screen.findByRole('region', { name: 'プロフィール' })).toBeInTheDocument()
  })

  it('「フォロー中」が空のときの案内から検索画面へ移れる', async () => {
    fakeApi({
      ...refresh,
      'GET /timeline?type=following&limit=20': () => page([]),
      'GET /timeline?type=all&limit=20': () => page([post(1)]),
    })
    const user = userEvent.setup()
    renderApp('/?tab=following')

    await user.click(await screen.findByRole('link', { name: 'ユーザを検索' }))
    expect(await screen.findByRole('searchbox', { name: 'ユーザを検索' })).toBeInTheDocument()
  })
})
