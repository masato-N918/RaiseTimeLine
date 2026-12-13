import type { UserListItem as UserListItemData } from '../../../api/users'
import { Avatar } from '../../../components/Avatar'

/**
 * ユーザ一覧の 1 行（S09 いいねしたユーザ。S07・S08・S11 でも使う予定）。
 *
 * フォローボタン（F10）と「フォローされています」の表示はフォロー機能（M6）で、
 * プロフィールへのリンク（F11）はプロフィール画面（M5）で足す。
 */
export function UserListItem({ user }: { user: UserListItemData }) {
  return (
    <li className="flex gap-3 border-b border-line px-4 py-3">
      <Avatar user={user} />
      <div className="min-w-0 flex-1">
        <p className="truncate text-[15px]">
          <span className="font-bold">{user.displayName}</span>{' '}
          <span className="text-sub">@{user.username}</span>
        </p>
        {user.bio && <p className="mt-1 text-[15px] break-words whitespace-pre-wrap">{user.bio}</p>}
      </div>
    </li>
  )
}
