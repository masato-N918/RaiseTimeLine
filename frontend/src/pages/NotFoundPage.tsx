import { Link } from 'react-router'

/** S10 404（見つかりません）。 */
export function NotFoundPage() {
  return (
    <main className="flex min-h-screen flex-col items-center justify-center gap-4 px-4 text-center">
      <h1 className="text-2xl font-bold">ページが見つかりません</h1>
      <p className="text-sub">URL が間違っているか、削除された可能性があります。</p>
      <Link to="/" className="rounded-full bg-primary px-5 py-2 font-bold text-white">
        タイムラインへ
      </Link>
    </main>
  )
}
