import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { Link, MemoryRouter, useNavigate } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ScrollToTop } from './ScrollToTop'

function Nav() {
  const navigate = useNavigate()
  return (
    <>
      <Link to="/users/hanako">プロフィール</Link>
      <Link to="/?tab=following">フォロー中</Link>
      <button onClick={() => navigate(-1)}>戻る</button>
    </>
  )
}

describe('ScrollToTop（F11）', () => {
  beforeEach(() => {
    vi.spyOn(window, 'scrollTo').mockImplementation(() => {})
    render(
      <MemoryRouter>
        <ScrollToTop />
        <Nav />
      </MemoryRouter>,
    )
  })

  it('別の画面へ移ると先頭に戻し、戻るときは何もしない', async () => {
    const user = userEvent.setup()
    expect(window.scrollTo).not.toHaveBeenCalled()

    await user.click(screen.getByRole('link', { name: 'プロフィール' }))
    expect(window.scrollTo).toHaveBeenCalledExactlyOnceWith({ top: 0 })

    await user.click(screen.getByRole('button', { name: '戻る' }))
    expect(window.scrollTo).toHaveBeenCalledTimes(1)
  })

  it('同じ画面のタブを切り替えただけでは動かさない', async () => {
    await userEvent.click(screen.getByRole('link', { name: 'フォロー中' }))
    expect(window.scrollTo).not.toHaveBeenCalled()
  })
})
