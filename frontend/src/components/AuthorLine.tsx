import type { ReactNode } from 'react'
import type { UserSummary } from '../api/client'
import { UserLink } from './UserLink'

/**
 * 投稿・コメントの投稿者の行（表示名 @ユーザID · 投稿時刻）。
 *
 * 1 行に収まらないときは表示名・ユーザIDだけを「…」で省略し、後ろ（children：投稿時刻・編集済み）は常に表示する
 * （表示名が長いと時刻まで隠れてしまわないように。NFR-40）。
 */
export function AuthorLine({ author, children }: { author: UserSummary; children?: ReactNode }) {
  return (
    <p className="flex min-w-0 flex-1 items-baseline whitespace-nowrap">
      <UserLink
        username={author.username}
        className="flex min-w-0 items-baseline gap-1 hover:underline"
      >
        <span className="truncate font-bold">{author.displayName}</span>{' '}
        <span className="truncate text-sub">@{author.username}</span>
      </UserLink>
      {children && <span className="shrink-0 whitespace-pre text-sub">{children}</span>}
    </p>
  )
}
