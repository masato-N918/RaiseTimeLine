import type { ReactNode } from 'react'
import { Link } from 'react-router'

/** ユーザのプロフィール（S05）へのリンク。投稿者・コメントした人・ユーザ一覧の行から使う（F11 の導線）。 */
export function UserLink({
  username,
  className,
  label,
  children,
}: {
  username: string
  className?: string
  label?: string
  children: ReactNode
}) {
  return (
    <Link to={`/users/${encodeURIComponent(username)}`} aria-label={label} className={className}>
      {children}
    </Link>
  )
}
