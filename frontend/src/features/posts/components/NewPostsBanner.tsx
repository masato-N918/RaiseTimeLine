import { useQuery, useQueryClient } from '@tanstack/react-query'
import { getNewPostCount, type TimelineType } from '../../../api/posts'
import { postKeys, reloadTimeline } from '../queries'

/** 問い合わせの間隔（30 秒 ± 5 秒）。全員が同じ瞬間に問い合わせないよう、毎回少しずらす。 */
export const POLL_INTERVAL_MS = 30_000
const JITTER_MS = 5_000
/** サーバが数える上限。ここまで来たらそれ以上問い合わせない（「99+」と表示する）。 */
const MAX_COUNT = 100

/**
 * 新着の投稿を知らせるフローティングのボタン（S03、F06）。
 *
 * 一覧には自動で差し込まず、「↑ 新しい投稿 N件」を画面上部に浮かべて知らせる。押すと先頭へ戻り、
 * タイムラインを最新から読み直す。
 *
 * since は「最後にサーバから取得したときの先頭の投稿 id」。自分の投稿は投稿した時点で一覧に入るので、
 * サーバも数えない（他のユーザの投稿だけを数える）。
 *
 * 負荷対策：画面が裏にあるときは問い合わせない（TanStack Query の既定）、件数が上限に達したら止める、
 * 失敗しても再試行せず次の周期を待つ。サーバ側も最新の投稿 id を数秒キャッシュして答える。
 */
export function NewPostsBanner({ type, since }: { type: TimelineType; since: number }) {
  const queryClient = useQueryClient()
  const { data } = useQuery({
    queryKey: postKeys.newCount(type, since),
    queryFn: () => getNewPostCount(type, since),
    // 表示した直後は 0 件として扱い、すぐには問い合わせない（読み直して since が変わったときも同じ）
    initialData: { count: 0 },
    staleTime: Infinity,
    refetchInterval: (query) =>
      (query.state.data?.count ?? 0) >= MAX_COUNT
        ? false
        : POLL_INTERVAL_MS + Math.round((Math.random() * 2 - 1) * JITTER_MS),
    refetchIntervalInBackground: false,
    retry: false,
  })
  const count = data.count

  const showNewPosts = () => {
    queryClient.setQueryData(postKeys.newCount(type, since), { count: 0 })
    // smooth にすると、読み直しで一覧の高さが変わったときにスクロールが途中で止まるので、すぐに移る
    window.scrollTo({ top: 0 })
    void reloadTimeline(queryClient, type)
  }

  return (
    // 高さ 0 の sticky な入れ物に入れて、一覧を押し下げずに浮かべる（ホームのヘッダ＝見出し＋タブのすぐ下）
    <div className="pointer-events-none sticky top-[100px] z-10 flex h-0 justify-center">
      <div role="status" aria-live="polite">
        {count > 0 && (
          <button
            type="button"
            onClick={showNewPosts}
            className="pointer-events-auto mt-3 rounded-full bg-primary px-4 py-2 text-sm font-bold text-white shadow-lg hover:bg-primary-dark"
          >
            ↑ 新しい投稿 {count >= MAX_COUNT ? '99+' : count}件
          </button>
        )}
      </div>
    </div>
  )
}
