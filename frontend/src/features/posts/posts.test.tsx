import { act, fireEvent, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { fakeApi, json } from '../../test/fakeApi'
import {
  commentsKey,
  mine,
  page,
  post,
  refresh,
  renderApp,
  TIMELINE,
} from '../../test/postFixtures'

/** 投稿・タイムライン（F03・F05・F06）の画面テスト。ログインユーザは taro_dev。 */

const articles = () => screen.queryAllByRole('article')

afterEach(() => {
  vi.useRealTimers()
})

describe('S03 投稿フォーム（F03）', () => {
  it('投稿するとタイムラインの先頭に表示され、フォームが空になる', async () => {
    const api = fakeApi({
      ...refresh,
      [TIMELINE]: () => page([post(1)]),
      'POST /posts': () => json(201, mine(2, { content: 'こんにちは' })),
    })
    const user = userEvent.setup()
    renderApp()

    await screen.findByText('投稿1')
    const textarea = screen.getByRole('textbox', { name: '投稿の本文' })
    await user.type(textarea, 'こんにちは')
    await user.click(screen.getByRole('button', { name: '投稿' }))

    const first = await screen.findByRole('article', { name: 'たろうさんの投稿' })
    expect(articles()[0]).toBe(first)
    expect(within(first).getByText('こんにちは')).toBeInTheDocument()
    expect(within(first).getByLabelText('いいね 0件')).toBeInTheDocument()
    expect(within(first).getByLabelText('コメント 0件')).toBeInTheDocument()
    expect(textarea).toHaveValue('')
    // multipart（FormData）で送る
    const body = api.calls.find((c) => c.key === 'POST /posts')!.init.body as FormData
    expect(body.get('content')).toBe('こんにちは')
  })

  it('続けて押しても 1 件だけ送り、失敗したら送り直せる', async () => {
    const api = fakeApi({
      ...refresh,
      [TIMELINE]: () => page([]),
      'POST /posts': [() => json(500, {}), () => json(201, mine(2, { content: 'こんにちは' }))],
    })
    const user = userEvent.setup()
    renderApp()

    await user.type(await screen.findByRole('textbox', { name: '投稿の本文' }), 'こんにちは')
    // 「投稿中…」に変わる前に 2 回目のクリックが届いた場合
    const button = screen.getByRole('button', { name: '投稿' })
    fireEvent.click(button)
    fireEvent.click(button)
    await screen.findByRole('alert')
    expect(api.count('POST /posts')).toBe(1)

    await user.click(screen.getByRole('button', { name: '投稿' }))
    expect(await screen.findByRole('article')).toHaveTextContent('こんにちは')
    expect(api.count('POST /posts')).toBe(2)
  })

  it('残り文字数を表示し、281文字では投稿ボタンを押せない', async () => {
    fakeApi({ ...refresh, [TIMELINE]: () => page([]) })
    renderApp()

    const textarea = await screen.findByRole('textbox', { name: '投稿の本文' })
    const button = screen.getByRole('button', { name: '投稿' })
    expect(button).toBeDisabled()
    expect(screen.getByText('残り 280 文字')).toBeInTheDocument()

    await act(async () => {
      textarea.focus()
    })
    const user = userEvent.setup()
    await user.click(textarea)
    await user.paste('あ'.repeat(280))
    expect(screen.getByText('残り 0 文字')).toBeInTheDocument()
    expect(button).toBeEnabled()

    await user.type(textarea, 'あ')
    expect(screen.getByText('残り -1 文字')).toBeInTheDocument()
    expect(button).toBeDisabled()
  })

  it('本文の HTML は文字列として表示する', async () => {
    fakeApi({
      ...refresh,
      [TIMELINE]: () => page([post(1, { content: '<script>alert(1)</script>' })]),
    })
    renderApp()

    const card = await screen.findByRole('article')
    expect(within(card).getByText('<script>alert(1)</script>')).toBeInTheDocument()
    expect(card.querySelector('script')).toBeNull()
  })
})

describe('S03 タイムライン（F06）', () => {
  it('続きを読み込む', async () => {
    const api = fakeApi({
      ...refresh,
      [TIMELINE]: () =>
        page(
          Array.from({ length: 20 }, (_, i) => post(25 - i)),
          '6',
        ),
      'GET /timeline?type=all&limit=20&cursor=6': () =>
        page(Array.from({ length: 5 }, (_, i) => post(5 - i))),
    })
    const user = userEvent.setup()
    renderApp()

    await screen.findByText('投稿25')
    expect(articles()).toHaveLength(20)

    // jsdom には IntersectionObserver がないので、ボタンで読み込む
    await user.click(screen.getByRole('button', { name: 'さらに読み込む' }))

    await screen.findByText('投稿1')
    expect(articles()).toHaveLength(25)
    expect(api.count('GET /timeline?type=all&limit=20&cursor=6')).toBe(1)
    expect(screen.queryByRole('button', { name: 'さらに読み込む' })).toBeNull()
  })

  it('投稿が0件なら案内を出す', async () => {
    fakeApi({ ...refresh, [TIMELINE]: () => page([]) })
    renderApp()

    expect(await screen.findByText('まだ投稿がありません')).toBeInTheDocument()
  })

  it('読み込みに失敗したら再試行できる', async () => {
    fakeApi({
      ...refresh,
      [TIMELINE]: [
        () => json(500, { code: 'INTERNAL_ERROR', message: 'error' }),
        () => page([post(1)]),
      ],
    })
    const user = userEvent.setup()
    renderApp()

    expect(await screen.findByText('読み込みに失敗しました')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: '再試行' }))

    expect(await screen.findByText('投稿1')).toBeInTheDocument()
  })
})

describe('新着の投稿（F06）', () => {
  it('新着があればフローティングのボタンを出し、押すと最新を読み込む', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    vi.spyOn(Math, 'random').mockReturnValue(0.5) // ゆらぎ 0 → ちょうど 30 秒
    vi.spyOn(window, 'scrollTo').mockImplementation(() => {})
    const api = fakeApi({
      ...refresh,
      [TIMELINE]: [() => page([post(10)]), () => page([post(12), post(11), post(10)])],
      'GET /timeline/new-count?type=all&since=10': () => json(200, { count: 2 }),
      'GET /timeline/new-count?type=all&since=12': () => json(200, { count: 0 }),
    })
    const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })
    renderApp()

    await screen.findByText('投稿10')
    // 表示した直後は問い合わせない
    expect(api.count('GET /timeline/new-count?type=all&since=10')).toBe(0)
    expect(screen.queryByRole('button', { name: /新しい投稿/ })).toBeNull()

    await act(() => vi.advanceTimersByTimeAsync(30_000))

    const banner = await screen.findByRole('button', { name: '↑ 新しい投稿 2件' })
    await user.click(banner)

    expect(await screen.findByText('投稿12')).toBeInTheDocument()
    expect(articles()).toHaveLength(3)
    expect(window.scrollTo).toHaveBeenCalledWith({ top: 0 })
    expect(screen.queryByRole('button', { name: /新しい投稿/ })).toBeNull()
  })

  it('自分が投稿しても、それより前に入っていた他のユーザの新着を見逃さない', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    vi.spyOn(Math, 'random').mockReturnValue(0.5)
    const api = fakeApi({
      ...refresh,
      [TIMELINE]: () => page([post(10)]),
      'POST /posts': () => json(201, mine(12, { content: '自分の投稿' })),
      // 基準は「最後に取得した先頭」の 10 のまま。はなこの 11 が数えられる（自分の 12 はサーバが数えない）
      'GET /timeline/new-count?type=all&since=10': () => json(200, { count: 1 }),
    })
    const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })
    renderApp()

    await screen.findByText('投稿10')
    await user.type(screen.getByRole('textbox', { name: '投稿の本文' }), '自分の投稿')
    await user.click(screen.getByRole('button', { name: '投稿' }))
    await screen.findByText('自分の投稿', { selector: 'p' })

    await act(() => vi.advanceTimersByTimeAsync(30_000))

    expect(await screen.findByRole('button', { name: '↑ 新しい投稿 1件' })).toBeInTheDocument()
    expect(api.calls.some((c) => c.key.includes('since=12'))).toBe(false)
  })

  it('投稿が0件のときも新着を知らせる', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    vi.spyOn(Math, 'random').mockReturnValue(0.5)
    fakeApi({
      ...refresh,
      [TIMELINE]: () => page([]),
      'GET /timeline/new-count?type=all&since=0': () => json(200, { count: 2 }),
    })
    renderApp()

    await screen.findByText('まだ投稿がありません')
    await act(() => vi.advanceTimersByTimeAsync(30_000))

    expect(await screen.findByRole('button', { name: '↑ 新しい投稿 2件' })).toBeInTheDocument()
  })

  it('100件以上は 99+ と表示する', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    vi.spyOn(Math, 'random').mockReturnValue(0.5)
    fakeApi({
      ...refresh,
      [TIMELINE]: () => page([post(10)]),
      'GET /timeline/new-count?type=all&since=10': () => json(200, { count: 100 }),
    })
    renderApp()

    await screen.findByText('投稿10')
    await act(() => vi.advanceTimersByTimeAsync(30_000))

    expect(await screen.findByRole('button', { name: '↑ 新しい投稿 99+件' })).toBeInTheDocument()
  })
})

describe('投稿の編集・削除（F05）', () => {
  it('他人の投稿にはメニューを出さない', async () => {
    fakeApi({ ...refresh, [TIMELINE]: () => page([post(1), mine(2)]) })
    renderApp()

    const others = await screen.findByRole('article', { name: 'はなこさんの投稿' })
    expect(within(others).queryByRole('button', { name: '投稿のメニュー' })).toBeNull()
    const own = screen.getByRole('article', { name: 'たろうさんの投稿' })
    expect(within(own).getByRole('button', { name: '投稿のメニュー' })).toBeInTheDocument()
  })

  it('本文を編集すると「編集済み」と表示される', async () => {
    const api = fakeApi({
      ...refresh,
      [TIMELINE]: () => page([mine(1, { content: '誤字あり' })]),
      'PATCH /posts/1': () =>
        json(200, mine(1, { content: '誤字なし', editedAt: new Date().toISOString() })),
    })
    const user = userEvent.setup()
    renderApp()

    await user.click(await screen.findByRole('button', { name: '投稿のメニュー' }))
    await user.click(screen.getByRole('menuitem', { name: '編集' }))
    const dialog = screen.getByRole('dialog', { name: '投稿を編集' })
    const textarea = within(dialog).getByRole('textbox')
    await user.clear(textarea)
    await user.type(textarea, '誤字なし')
    await user.click(within(dialog).getByRole('button', { name: '保存' }))

    expect(await screen.findByText('誤字なし')).toBeInTheDocument()
    expect(screen.getByText(/編集済み/)).toBeInTheDocument()
    expect(screen.queryByRole('dialog')).toBeNull()
    const patch = api.calls.find((c) => c.key === 'PATCH /posts/1')!
    expect(JSON.parse(String(patch.init.body))).toEqual({ content: '誤字なし' })
  })

  it('本文を変えていなければ保存できない', async () => {
    fakeApi({ ...refresh, [TIMELINE]: () => page([mine(1, { content: 'そのまま' })]) })
    const user = userEvent.setup()
    renderApp()

    await user.click(await screen.findByRole('button', { name: '投稿のメニュー' }))
    await user.click(screen.getByRole('menuitem', { name: '編集' }))
    const dialog = screen.getByRole('dialog', { name: '投稿を編集' })
    const save = within(dialog).getByRole('button', { name: '保存' })
    expect(save).toBeDisabled()

    await user.type(within(dialog).getByRole('textbox'), '！')
    expect(save).toBeEnabled()
  })

  it('サーバの入力エラーは編集ダイアログに出し、閉じない', async () => {
    fakeApi({
      ...refresh,
      [TIMELINE]: () => page([mine(1, { content: '誤字あり' })]),
      'PATCH /posts/1': () =>
        json(400, {
          code: 'VALIDATION_ERROR',
          message: '入力内容を確認してください',
          details: [{ field: 'content', message: '本文は280文字以内で入力してください' }],
        }),
    })
    const user = userEvent.setup()
    renderApp()

    await user.click(await screen.findByRole('button', { name: '投稿のメニュー' }))
    await user.click(screen.getByRole('menuitem', { name: '編集' }))
    const dialog = screen.getByRole('dialog', { name: '投稿を編集' })
    await user.type(within(dialog).getByRole('textbox'), '！')
    await user.click(within(dialog).getByRole('button', { name: '保存' }))

    expect(await within(dialog).findByRole('alert')).toHaveTextContent(
      '本文は280文字以内で入力してください',
    )
    expect(screen.getByRole('dialog', { name: '投稿を編集' })).toBeInTheDocument()
  })

  it('削除すると一覧から消える', async () => {
    fakeApi({
      ...refresh,
      [TIMELINE]: () => page([mine(2), post(1)]),
      'DELETE /posts/2': () => new Response(null, { status: 204 }),
    })
    const user = userEvent.setup()
    renderApp()

    await user.click(await screen.findByRole('button', { name: '投稿のメニュー' }))
    await user.click(screen.getByRole('menuitem', { name: '削除' }))
    const dialog = screen.getByRole('dialog', { name: 'この投稿を削除しますか？' })
    await user.click(within(dialog).getByRole('button', { name: '削除する' }))

    await vi.waitFor(() => expect(articles()).toHaveLength(1))
    expect(screen.queryByText('投稿2')).toBeNull()
  })

  it('削除できなければダイアログにサーバの文言を出し、投稿は残す（F05 9章）', async () => {
    fakeApi({
      ...refresh,
      [TIMELINE]: () => page([mine(2)]),
      'DELETE /posts/2': () =>
        json(403, { code: 'FORBIDDEN', message: 'この操作は許可されていません' }),
    })
    const user = userEvent.setup()
    renderApp()

    await user.click(await screen.findByRole('button', { name: '投稿のメニュー' }))
    await user.click(screen.getByRole('menuitem', { name: '削除' }))
    const dialog = screen.getByRole('dialog', { name: 'この投稿を削除しますか？' })
    await user.click(within(dialog).getByRole('button', { name: '削除する' }))

    expect(await within(dialog).findByRole('alert')).toHaveTextContent(
      'この操作は許可されていません',
    )
    expect(within(dialog).getByRole('button', { name: '削除する' })).toBeEnabled()
    expect(articles()).toHaveLength(1)
  })

  it('キャンセルすると削除しない', async () => {
    const api = fakeApi({ ...refresh, [TIMELINE]: () => page([mine(2)]) })
    const user = userEvent.setup()
    renderApp()

    await user.click(await screen.findByRole('button', { name: '投稿のメニュー' }))
    await user.click(screen.getByRole('menuitem', { name: '削除' }))
    await user.click(screen.getByRole('button', { name: 'キャンセル' }))

    expect(screen.queryByRole('dialog')).toBeNull()
    expect(articles()).toHaveLength(1)
    expect(api.count('DELETE /posts/2')).toBe(0)
  })
})

describe('S04 投稿詳細（F03）', () => {
  it('本文をクリックすると投稿詳細に移る', async () => {
    fakeApi({
      ...refresh,
      [TIMELINE]: () => page([post(1)]),
      'GET /posts/1': () => json(200, post(1)),
      [commentsKey(1)]: () => page([]),
    })
    const user = userEvent.setup()
    renderApp()

    await user.click(await screen.findByText('投稿1'))

    expect(await screen.findByRole('heading', { name: '投稿' })).toBeInTheDocument()
    expect(screen.getByText('投稿1')).toBeInTheDocument()
  })

  it('削除済みの投稿は「存在しないか、削除されました」と表示する', async () => {
    fakeApi({
      ...refresh,
      'GET /posts/9': () =>
        json(404, { code: 'POST_NOT_FOUND', message: 'この投稿は存在しないか、削除されました' }),
    })
    renderApp('/posts/9')

    expect(await screen.findByText('この投稿は存在しないか、削除されました')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'タイムラインへ' })).toBeInTheDocument()
  })

  it('詳細画面で削除するとタイムラインに戻る', async () => {
    fakeApi({
      ...refresh,
      'GET /posts/3': () => json(200, mine(3)),
      [commentsKey(3)]: () => page([]),
      'DELETE /posts/3': () => new Response(null, { status: 204 }),
      [TIMELINE]: () => page([]),
    })
    const user = userEvent.setup()
    renderApp('/posts/3')

    await user.click(await screen.findByRole('button', { name: '投稿のメニュー' }))
    await user.click(screen.getByRole('menuitem', { name: '削除' }))
    await user.click(screen.getByRole('button', { name: '削除する' }))

    expect(await screen.findByRole('heading', { name: 'ホーム' })).toBeInTheDocument()
  })
})
