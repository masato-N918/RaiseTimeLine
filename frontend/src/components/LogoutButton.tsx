import { useState } from 'react'
import { useAuth } from '../features/auth/authContext'

/** ログアウトボタン。PC はサイドメニュー、スマートフォンは自分のプロフィール画面に置く（docs/03_screens.md 1章）。 */
export function LogoutButton({ className }: { className: string }) {
  const { logout } = useAuth()
  const [pending, setPending] = useState(false)

  const onLogout = async () => {
    setPending(true)
    try {
      await logout()
    } catch {
      // 通信に失敗しても手元のログイン状態は捨てているので、そのままログイン画面へ移る
    }
  }

  return (
    <button type="button" onClick={onLogout} disabled={pending} className={className}>
      ログアウト
    </button>
  )
}
