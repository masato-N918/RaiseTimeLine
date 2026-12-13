import { useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { NavLink, Outlet, useLocation } from 'react-router'
import { useAuth } from '../features/auth/authContext'
import { reloadTimeline } from '../features/posts/queries'

/**
 * ログイン後の共通レイアウト（docs/03_screens.md 1章）。
 * PC は左にサイドメニュー。スマートフォンは上部のヘッダにログアウトを置く
 * （検索・プロフィールの画面ができたら、下部タブバーとプロフィール画面のメニューに移す）。
 */
export function AppLayout() {
  const { user, logout } = useAuth()
  const [pending, setPending] = useState(false)
  const queryClient = useQueryClient()
  const location = useLocation()

  // ホームにいるときに「ホーム」を押し直したら、先頭へ戻って最新を読み込む（F06 5章）
  const onHomeClick = () => {
    if (location.pathname === '/') {
      window.scrollTo({ top: 0 })
      void reloadTimeline(queryClient)
    }
  }

  const onLogout = async () => {
    setPending(true)
    try {
      await logout()
    } catch {
      // 通信に失敗しても手元のログイン状態は捨てているので、そのままログイン画面へ移る
    }
  }

  const logoutButton = (className: string) => (
    <button type="button" onClick={onLogout} disabled={pending} className={className}>
      ログアウト
    </button>
  )

  return (
    <div className="mx-auto flex min-h-screen max-w-[1000px]">
      <aside className="sticky top-0 hidden h-screen w-[240px] shrink-0 flex-col border-r border-line px-3 py-4 sm:flex">
        <p className="mb-4 px-3 text-xl font-bold text-primary">RaiseTimeLine</p>
        <nav className="flex flex-col gap-1">
          <NavLink
            to="/"
            end
            onClick={onHomeClick}
            className={({ isActive }) =>
              `rounded-full px-4 py-2 text-lg hover:bg-hover ${isActive ? 'font-bold' : ''}`
            }
          >
            ホーム
          </NavLink>
          {logoutButton(
            'rounded-full px-4 py-2 text-left text-lg hover:bg-hover disabled:opacity-50',
          )}
        </nav>
        {user && (
          <div className="mt-auto px-3 text-sm">
            <p className="font-bold">{user.displayName}</p>
            <p className="text-sub">@{user.username}</p>
          </div>
        )}
      </aside>

      <div className="min-w-0 flex-1 border-r border-line sm:max-w-[600px]">
        <header className="flex items-center justify-between border-b border-line px-4 py-2 sm:hidden">
          <span className="font-bold text-primary">RaiseTimeLine</span>
          {logoutButton('rounded-full border border-input px-3 py-1 text-sm disabled:opacity-50')}
        </header>
        <Outlet />
      </div>
    </div>
  )
}
