import { createContext, useContext } from 'react'
import type { LoginInput, RegisterInput } from '../../api/auth'
import type { UserSummary } from '../../api/client'

/**
 * - loading: 画面を開いた直後。Cookie のリフレッシュトークンでログイン状態を復元している
 * - authenticated: ログイン中
 * - guest: 未ログイン
 */
export type AuthStatus = 'loading' | 'authenticated' | 'guest'

export type AuthContextValue = {
  status: AuthStatus
  user: UserSummary | null
  login: (input: LoginInput) => Promise<void>
  register: (input: RegisterInput) => Promise<void>
  logout: () => Promise<void>
  /** プロフィールを編集したあと、サイドメニューなどに出すログインユーザの情報を新しくする（F09）。 */
  updateUser: (user: UserSummary) => void
}

export const AuthContext = createContext<AuthContextValue | null>(null)

export function useAuth(): AuthContextValue {
  const value = useContext(AuthContext)
  if (!value) {
    throw new Error('useAuth は AuthProvider の中で使ってください')
  }
  return value
}
