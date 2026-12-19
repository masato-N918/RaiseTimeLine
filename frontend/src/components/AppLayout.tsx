import { useQueryClient } from '@tanstack/react-query'
import { Link, NavLink, Outlet, useLocation } from 'react-router'
import { useAuth } from '../features/auth/authContext'
import { reloadTimeline } from '../features/posts/queries'
import { timelineTypeOf } from '../features/posts/timelineType'
import { LogoutButton } from './LogoutButton'

/**
 * ログイン後の共通レイアウト（docs/03_screens.md 1章）。
 * PC は左にサイドメニュー（ホーム／検索／プロフィール／ログアウト）。
 * スマートフォンは下部にタブバー（ホーム／検索／プロフィール）を置き、ログアウトは自分のプロフィール画面に出す。
 */
export function AppLayout() {
  const { user } = useAuth()
  const queryClient = useQueryClient()
  const location = useLocation()

  const onHome = location.pathname === '/'
  const homeTo = onHome ? `/${location.search}` : '/'
  // ホームにいるときに「ホーム」を押し直したら、今のタブのまま先頭へ戻って最新を読み込む（F06 5章）
  const onHomeClick = () => {
    if (onHome) {
      window.scrollTo({ top: 0 })
      void reloadTimeline(queryClient, timelineTypeOf(new URLSearchParams(location.search)))
    }
  }

  const sideClass = ({ isActive }: { isActive: boolean }) =>
    `rounded-full px-4 py-2 text-lg hover:bg-hover ${isActive ? 'font-bold' : ''}`
  const tabClass = ({ isActive }: { isActive: boolean }) =>
    `flex-1 py-3 text-center text-sm ${isActive ? 'font-bold text-primary' : 'text-sub'}`

  return (
    <div className="mx-auto flex min-h-screen max-w-[1000px]">
      <aside className="sticky top-0 hidden h-screen w-[240px] shrink-0 flex-col border-r border-line px-3 py-4 sm:flex">
        <p className="mb-4 px-3 text-xl font-bold text-primary">RaiseTimeLine</p>
        <nav className="flex flex-col gap-1">
          <NavLink to={homeTo} end onClick={onHomeClick} className={sideClass}>
            ホーム
          </NavLink>
          <NavLink to="/search" className={sideClass}>
            検索
          </NavLink>
          {user && (
            <NavLink to={`/users/${user.username}`} end className={sideClass}>
              プロフィール
            </NavLink>
          )}
          <LogoutButton className="rounded-full px-4 py-2 text-left text-lg hover:bg-hover disabled:opacity-50" />
        </nav>
        {user && (
          <div className="mt-auto px-3 text-sm">
            <p className="font-bold">{user.displayName}</p>
            <p className="text-sub">@{user.username}</p>
          </div>
        )}
      </aside>

      {/* スマートフォンは下部のタブバーに隠れないよう、下に余白をとる */}
      <div className="min-w-0 flex-1 border-r border-line pb-14 sm:max-w-[600px] sm:pb-0">
        <header className="border-b border-line px-4 py-2 sm:hidden">
          <Link to="/" className="font-bold text-primary">
            RaiseTimeLine
          </Link>
        </header>
        <Outlet />
      </div>

      <nav
        aria-label="タブバー"
        className="fixed inset-x-0 bottom-0 z-30 flex border-t border-line bg-white sm:hidden"
      >
        <NavLink to={homeTo} end onClick={onHomeClick} className={tabClass}>
          ホーム
        </NavLink>
        <NavLink to="/search" className={tabClass}>
          検索
        </NavLink>
        {user && (
          <NavLink to={`/users/${user.username}`} end className={tabClass}>
            プロフィール
          </NavLink>
        )}
      </nav>
    </div>
  )
}
