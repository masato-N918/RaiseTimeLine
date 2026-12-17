import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { PostImage } from '../../api/posts'
import { fakeApi, json } from '../../test/fakeApi'
import { mine, page, post, refresh, renderApp, TIMELINE } from '../../test/postFixtures'

/** 投稿画像（F04）の画面テスト。ログインユーザは taro_dev。 */

function file(name: string, type = 'image/png', size = 100) {
  return new File([new Uint8Array(size)], name, { type })
}

function images(n: number): PostImage[] {
  return Array.from({ length: n }, (_, i) => ({
    url: `https://cdn.example.com/posts/1/${i}.png`,
    sortOrder: i,
    width: 1200,
    height: 800,
  }))
}

beforeEach(() => {
  // jsdom には URL.createObjectURL がない。選んだ順に blob:1, blob:2 … を返す
  let n = 0
  URL.createObjectURL = vi.fn(() => `blob:${++n}`)
  URL.revokeObjectURL = vi.fn()
})

describe('投稿フォームの画像（F04）', () => {
  it('選んだ画像をプレビューし、×で取り消して、残りを選んだ順に送る', async () => {
    const api = fakeApi({
      ...refresh,
      [TIMELINE]: () => page([]),
      'POST /posts': () => json(201, mine(1, { content: '', images: images(2) })),
    })
    const user = userEvent.setup()
    renderApp()

    const picker = await screen.findByLabelText('画像を追加')
    await user.upload(picker, [file('a.png'), file('b.jpg', 'image/jpeg')])
    await user.upload(picker, file('c.webp', 'image/webp'))
    const previews = screen.getByRole('list', { name: '添付する画像' })
    expect(within(previews).getAllByRole('img')).toHaveLength(3)

    await user.click(screen.getByRole('button', { name: '添付画像2を取り消す' }))
    expect(
      within(previews)
        .getAllByRole('img')
        .map((i) => i.getAttribute('src')),
    ).toEqual(['blob:1', 'blob:3'])
    expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:2')

    // 本文がなくても、画像があれば投稿できる
    await user.click(screen.getByRole('button', { name: '投稿' }))

    const card = await screen.findByRole('article', { name: 'たろうさんの投稿' })
    expect(within(card).getAllByRole('button', { name: /^画像\d+を拡大$/ })).toHaveLength(2)
    expect(screen.queryByRole('list', { name: '添付する画像' })).not.toBeInTheDocument()
    const body = api.calls.find((c) => c.key === 'POST /posts')!.init.body as FormData
    expect(body.get('content')).toBe('')
    expect((body.getAll('images') as File[]).map((f) => f.name)).toEqual(['a.png', 'c.webp'])
  })

  it('4枚選んだら、それ以上は追加できない', async () => {
    fakeApi({ ...refresh, [TIMELINE]: () => page([]) })
    const user = userEvent.setup()
    renderApp()

    const picker = await screen.findByLabelText('画像を追加')
    await user.upload(picker, [file('1.png'), file('2.png'), file('3.png')])
    await user.upload(picker, [file('4.png'), file('5.png')])
    expect(screen.getByRole('alert')).toHaveTextContent('画像は4枚まで添付できます')
    expect(screen.getAllByRole('button', { name: /を取り消す$/ })).toHaveLength(3)

    await user.upload(picker, file('4.png'))
    expect(screen.getAllByRole('button', { name: /を取り消す$/ })).toHaveLength(4)
    expect(picker).toBeDisabled()
  })

  it.each([
    ['形式が違う', file('a.svg', 'image/svg+xml'), 'JPEG・PNG・GIF・WebP の画像を選んでください'],
    [
      '5MB 超',
      file('big.png', 'image/png', 5 * 1024 * 1024 + 1),
      '1枚5MB以下の画像を選んでください',
    ],
  ])('%s画像は選んだ時点でエラーにする', async (_, bad, message) => {
    const api = fakeApi({ ...refresh, [TIMELINE]: () => page([]) })
    const user = userEvent.setup({ applyAccept: false })
    renderApp()

    await user.upload(await screen.findByLabelText('画像を追加'), bad)

    expect(screen.getByRole('alert')).toHaveTextContent(message)
    expect(screen.queryByRole('list', { name: '添付する画像' })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: '投稿' })).toBeDisabled()
    expect(api.count('POST /posts')).toBe(0)
  })

  it('サーバのエラー（偽装ファイルなど）は文言を表示し、選んだ画像は残す', async () => {
    fakeApi({
      ...refresh,
      [TIMELINE]: () => page([]),
      'POST /posts': () =>
        json(400, {
          code: 'UNSUPPORTED_IMAGE_TYPE',
          message: '対応していない画像形式です',
          details: [{ field: 'images', message: 'JPEG・PNG・GIF・WebP の画像を選んでください' }],
        }),
    })
    const user = userEvent.setup()
    renderApp()

    await user.upload(await screen.findByLabelText('画像を追加'), file('fake.png'))
    await user.click(screen.getByRole('button', { name: '投稿' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'JPEG・PNG・GIF・WebP の画像を選んでください',
    )
    expect(screen.getAllByRole('button', { name: /を取り消す$/ })).toHaveLength(1)
  })
})

describe('投稿の画像の表示と拡大（F04）', () => {
  it('画像を押すと拡大表示し、← → で移動、Esc で閉じる。投稿詳細へは移らない', async () => {
    fakeApi({ ...refresh, [TIMELINE]: () => page([post(1, { images: images(3) })]) })
    const user = userEvent.setup()
    renderApp()

    const card = await screen.findByRole('article', { name: 'はなこさんの投稿' })
    await user.click(within(card).getByRole('button', { name: '画像2を拡大' }))

    const dialog = screen.getByRole('dialog', { name: '画像 2 / 3' })
    expect(within(dialog).getByRole('img')).toHaveAttribute('src', images(3)[1].url)
    await user.keyboard('{ArrowRight}')
    expect(screen.getByRole('dialog', { name: '画像 3 / 3' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: '次の画像' })).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: '前の画像' }))
    expect(screen.getByRole('dialog', { name: '画像 2 / 3' })).toBeInTheDocument()
    await user.keyboard('{Escape}')

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    // タイムラインのまま（カードのクリックで投稿詳細へ移っていない）
    expect(screen.getByRole('textbox', { name: '投稿の本文' })).toBeInTheDocument()
  })

  it('本文のない画像だけの投稿も表示できる', async () => {
    fakeApi({ ...refresh, [TIMELINE]: () => page([post(1, { content: '', images: images(1) })]) })
    renderApp()

    const card = await screen.findByRole('article', { name: 'はなこさんの投稿' })
    expect(within(card).getByRole('button', { name: '画像1を拡大' })).toBeInTheDocument()
  })

  it('画像のある自分の投稿は、本文を空にして保存できる', async () => {
    const api = fakeApi({
      ...refresh,
      [TIMELINE]: () => page([mine(1, { content: '消す本文', images: images(1) })]),
      'PATCH /posts/1': () => json(200, mine(1, { content: '', images: images(1) })),
    })
    const user = userEvent.setup()
    renderApp()

    const card = await screen.findByRole('article', { name: 'たろうさんの投稿' })
    await user.click(within(card).getByRole('button', { name: /メニュー/ }))
    await user.click(screen.getByRole('menuitem', { name: '編集' }))
    const dialog = screen.getByRole('dialog')
    await user.clear(within(dialog).getByRole('textbox'))
    await user.click(within(dialog).getByRole('button', { name: '保存' }))

    expect(api.count('PATCH /posts/1')).toBe(1)
  })
})
