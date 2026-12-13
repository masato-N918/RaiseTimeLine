import { PostComposer } from '../features/posts/components/PostComposer'
import { Timeline } from '../features/posts/components/Timeline'

/** S03 タイムライン（F03・F06）。「フォロー中」タブはフォロー機能（F10、M6）と一緒に作る。 */
export function HomePage() {
  return (
    <>
      <h1 className="sticky top-0 z-20 border-b border-line bg-white/85 px-4 py-3 text-xl font-bold backdrop-blur">
        ホーム
      </h1>
      <PostComposer />
      <Timeline />
    </>
  )
}
