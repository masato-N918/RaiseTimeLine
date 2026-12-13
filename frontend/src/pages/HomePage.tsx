import { useAuth } from '../features/auth/authContext'

/** S03 タイムライン（仮）。投稿・タイムラインは M2（F03・F06）で作る。 */
export function HomePage() {
  const { user } = useAuth()
  return (
    <>
      <h1 className="sticky top-0 border-b border-line bg-white/85 px-4 py-3 text-xl font-bold backdrop-blur">
        ホーム
      </h1>
      <section className="px-4 py-10 text-center text-sub">
        <p className="mb-2 text-text">ようこそ、{user?.displayName} さん</p>
        <p className="text-sm">タイムラインはこれから作ります。</p>
      </section>
    </>
  )
}
