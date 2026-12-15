import { Link, useSearchParams } from 'react-router'
import type { TimelineType } from '../api/posts'
import { PostComposer } from '../features/posts/components/PostComposer'
import { Timeline } from '../features/posts/components/Timeline'
import { timelineTypeOf } from '../features/posts/timelineType'

const TABS: { type: TimelineType; label: string; to: string }[] = [
  { type: 'all', label: 'すべて', to: '/' },
  { type: 'following', label: 'フォロー中', to: '/?tab=following' },
]

/**
 * S03 タイムライン（F03・F06）。「すべて」と「フォロー中」をタブで切り替える。
 * タブは URL（?tab=following）に持つので、プロフィールから戻ったときも同じタブに戻る。
 */
export function HomePage() {
  const [search] = useSearchParams()
  const type = timelineTypeOf(search)
  return (
    <>
      <div className="sticky top-0 z-20 border-b border-line bg-white/85 backdrop-blur">
        <h1 className="px-4 pt-3 pb-1 text-xl font-bold">ホーム</h1>
        <nav aria-label="タイムラインの種類" className="flex">
          {TABS.map((tab) => (
            <Link
              key={tab.type}
              to={tab.to}
              replace
              aria-current={tab.type === type ? 'page' : undefined}
              className={`flex-1 py-3 text-center hover:bg-hover ${
                tab.type === type
                  ? 'font-bold text-text shadow-[inset_0_-4px_0_var(--color-primary)]'
                  : 'text-sub'
              }`}
            >
              {tab.label}
            </Link>
          ))}
        </nav>
      </div>
      <PostComposer />
      {/* タブごとに別の一覧（キャッシュも別）。切り替えたら作り直す */}
      <Timeline key={type} type={type} />
    </>
  )
}
