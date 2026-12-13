import type { Location } from 'react-router'

/** ログイン画面から戻る先（ログイン前に開こうとした画面）。 */
export type FromState = { from?: Location }

/** ログイン後に移る先。ログイン・登録画面そのものには戻さない。 */
export function redirectTarget(state: unknown): string {
  const from = (state as FromState | null)?.from
  if (!from || from.pathname === '/login' || from.pathname === '/signup') {
    return '/'
  }
  return from.pathname + from.search + from.hash
}
