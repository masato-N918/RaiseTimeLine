import { act, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { InfiniteScrollFooter } from './InfiniteScroll'

/** 一覧の末尾（タイムライン・コメント一覧・ユーザ一覧で共通、F06）。 */

type Props = Parameters<typeof InfiniteScrollFooter>[0]

function renderFooter(overrides: Partial<Props> = {}) {
  const props: Props = {
    hasNextPage: true,
    isFetchingNextPage: false,
    isFetchNextPageError: false,
    fetchNextPage: vi.fn(),
    ...overrides,
  }
  const view = render(<InfiniteScrollFooter {...props} />)
  return { ...view, props }
}

/** jsdom には IntersectionObserver がないので、番兵が画面に入ったことを手で起こせる偽物に差し替える。 */
class FakeIntersectionObserver {
  static instances: FakeIntersectionObserver[] = []
  readonly callback: IntersectionObserverCallback
  readonly options?: IntersectionObserverInit
  disconnected = false

  constructor(callback: IntersectionObserverCallback, options?: IntersectionObserverInit) {
    this.callback = callback
    this.options = options
    FakeIntersectionObserver.instances.push(this)
  }

  observe() {}
  disconnect() {
    this.disconnected = true
  }

  /** 番兵が画面に入った（isIntersecting）／出た。 */
  fire(isIntersecting: boolean) {
    act(() => {
      this.callback(
        [{ isIntersecting } as IntersectionObserverEntry],
        this as unknown as IntersectionObserver,
      )
    })
  }
}

const latest = () => FakeIntersectionObserver.instances.at(-1)!

describe('InfiniteScrollFooter（IntersectionObserver がある環境）', () => {
  beforeEach(() => {
    FakeIntersectionObserver.instances = []
    vi.stubGlobal('IntersectionObserver', FakeIntersectionObserver)
  })

  it('末尾が画面に近づいたら続きを読む。下端の手前（400px）から先読みする', () => {
    const { props } = renderFooter()

    expect(latest().options).toEqual({ rootMargin: '400px' })
    latest().fire(false)
    expect(props.fetchNextPage).not.toHaveBeenCalled()

    latest().fire(true)
    expect(props.fetchNextPage).toHaveBeenCalledTimes(1)
    // 自動で読むので「さらに読み込む」ボタンは出さない
    expect(screen.queryByRole('button', { name: 'さらに読み込む' })).toBeNull()
  })

  it('続きがない・読み込み中なら、画面に入っても読まない', () => {
    const noNext = renderFooter({ hasNextPage: false })
    latest().fire(true)
    expect(noNext.props.fetchNextPage).not.toHaveBeenCalled()
    noNext.unmount()

    const fetching = renderFooter({ isFetchingNextPage: true })
    latest().fire(true)
    expect(fetching.props.fetchNextPage).not.toHaveBeenCalled()
    expect(screen.getByText('読み込み中…')).toBeInTheDocument()
  })

  it('状態が変わったら前の監視をやめ、画面から消えたら監視をやめる', () => {
    const { props, rerender, unmount } = renderFooter({ isFetchingNextPage: true })
    const first = latest()

    rerender(<InfiniteScrollFooter {...props} isFetchingNextPage={false} />)
    expect(first.disconnected).toBe(true)
    latest().fire(true)
    expect(props.fetchNextPage).toHaveBeenCalledTimes(1)

    unmount()
    expect(latest().disconnected).toBe(true)
  })
})

describe('InfiniteScrollFooter（IntersectionObserver がない環境）', () => {
  it('「さらに読み込む」ボタンで続きを読む', async () => {
    const user = userEvent.setup()
    const { props } = renderFooter()

    await user.click(screen.getByRole('button', { name: 'さらに読み込む' }))

    expect(props.fetchNextPage).toHaveBeenCalledTimes(1)
  })

  it('続きがなければボタンを出さない', () => {
    renderFooter({ hasNextPage: false })
    expect(screen.queryByRole('button')).toBeNull()
  })

  it('読み込みに失敗したら、エラーと再試行ボタンを出す', async () => {
    const user = userEvent.setup()
    const { props } = renderFooter({ isFetchNextPageError: true })

    expect(screen.getByRole('alert')).toHaveTextContent('読み込みに失敗しました')
    expect(screen.queryByRole('button', { name: 'さらに読み込む' })).toBeNull()
    await user.click(screen.getByRole('button', { name: '再試行' }))

    expect(props.fetchNextPage).toHaveBeenCalledTimes(1)
  })
})
