import type { UserListItem as UserListItemData } from '../../../api/users'
import { Avatar } from '../../../components/Avatar'
import { UserLink } from '../../../components/UserLink'
import { FollowButton, FollowedByBadge } from '../../follows/components/FollowButton'

/**
 * ユーザ一覧の 1 行（S07 フォロー中・S08 フォロワー・S09 いいねしたユーザ。S11 でも使う予定）。
 *
 * - アイコン・名前を押すとプロフィールへ移る（F11）
 * - 「フォローされています」ラベルとフォローボタンで、プロフィールへ移らずにその場でフォローできる（F10・F11）。自分の行には出さない
 * - 自己紹介は 1 行で省略する（F10 5章）
 */
export function UserListItem({ user }: { user: UserListItemData }) {
  return (
    <li className="flex gap-3 border-b border-line px-4 py-3">
      <UserLink
        username={user.username}
        label={`${user.displayName}さんのプロフィール`}
        className="self-start"
      >
        <Avatar user={user} />
      </UserLink>
      <div className="min-w-0 flex-1">
        <div className="flex items-start gap-2">
          <p className="min-w-0 flex-1 text-[15px]">
            <UserLink username={user.username} className="block truncate hover:underline">
              <span className="font-bold">{user.displayName}</span>
            </UserLink>
            <span className="text-sub">@{user.username}</span>
            <FollowedByBadge user={user} />
          </p>
          <FollowButton user={user} small />
        </div>
        {user.bio && <p className="mt-1 truncate text-[15px]">{user.bio}</p>}
      </div>
    </li>
  )
}
