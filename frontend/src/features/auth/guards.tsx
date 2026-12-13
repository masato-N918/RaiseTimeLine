import { Navigate, Outlet, useLocation } from 'react-router'
import { useAuth } from './authContext'
import { redirectTarget, type FromState } from './redirect'

/** ログインが必要な画面。未ログインならログイン画面へ移し、ログイン後に元の画面へ戻す（F02 5章）。 */
export function RequireAuth() {
  const { status } = useAuth()
  const location = useLocation()
  if (status === 'loading') {
    return <FullPageSpinner />
  }
  if (status === 'guest') {
    return <Navigate to="/login" replace state={{ from: location } satisfies FromState} />
  }
  return <Outlet />
}

/**
 * ログイン・新規登録の画面。ログイン中に開いたらタイムラインへ移す（F01 9章）。
 * ログイン・登録に成功したときも、ここで元の画面（なければタイムライン）へ移す。
 */
export function GuestOnly() {
  const { status } = useAuth()
  const location = useLocation()
  if (status === 'loading') {
    return <FullPageSpinner />
  }
  if (status === 'authenticated') {
    return <Navigate to={redirectTarget(location.state)} replace />
  }
  return <Outlet />
}

function FullPageSpinner() {
  return (
    <div className="flex min-h-screen items-center justify-center" role="status">
      <span className="size-8 animate-spin rounded-full border-4 border-primary/30 border-t-primary" />
      <span className="sr-only">読み込み中</span>
    </div>
  )
}
