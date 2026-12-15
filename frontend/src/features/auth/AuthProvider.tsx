import { useQueryClient } from '@tanstack/react-query'
import { useCallback, useEffect, useMemo, useState, type ReactNode } from 'react'
import * as authApi from '../../api/auth'
import { onSessionExpired, type AuthResponse, type UserSummary } from '../../api/client'
import { AuthContext, type AuthContextValue, type AuthStatus } from './authContext'

/** ログイン状態を持ち、ログイン・登録・ログアウトの操作を配る（F01・F02）。 */
export function AuthProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient()
  const [status, setStatus] = useState<AuthStatus>('loading')
  const [user, setUser] = useState<UserSummary | null>(null)

  const signIn = useCallback((result: AuthResponse) => {
    setUser(result.user)
    setStatus('authenticated')
  }, [])

  const signOut = useCallback(() => {
    setUser(null)
    setStatus('guest')
    // 前のユーザのデータを画面に残さない
    queryClient.clear()
  }, [queryClient])

  // 画面を開いたら、Cookie のリフレッシュトークンでログイン状態を復元する
  useEffect(() => {
    let active = true
    authApi
      .refresh()
      .then((result) => {
        if (active) signIn(result)
      })
      .catch(() => {
        if (active) {
          setUser(null)
          setStatus('guest')
        }
      })
    return () => {
      active = false
    }
  }, [signIn])

  // API の途中でリフレッシュトークンも切れたら、未ログインに戻す（RequireAuth がログイン画面へ移す）
  useEffect(() => onSessionExpired(signOut), [signOut])

  const value = useMemo<AuthContextValue>(
    () => ({
      status,
      user,
      login: async (input) => signIn(await authApi.login(input)),
      register: async (input) => signIn(await authApi.register(input)),
      logout: async () => {
        try {
          await authApi.logout()
        } finally {
          signOut()
        }
      },
      updateUser: setUser,
    }),
    [status, user, signIn, signOut],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
