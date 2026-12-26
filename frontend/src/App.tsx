import { Route, Routes } from 'react-router'
import { AppLayout } from './components/AppLayout'
import { ScrollToTop } from './components/ScrollToTop'
import { GuestOnly, RequireAuth } from './features/auth/guards'
import { FollowListPage } from './pages/FollowListPage'
import { HomePage } from './pages/HomePage'
import { LikersPage } from './pages/LikersPage'
import { LoginPage } from './pages/LoginPage'
import { NotFoundPage } from './pages/NotFoundPage'
import { PostDetailPage } from './pages/PostDetailPage'
import { ProfileEditPage } from './pages/ProfileEditPage'
import { ProfilePage } from './pages/ProfilePage'
import { SearchPage } from './pages/SearchPage'
import { SignupPage } from './pages/SignupPage'

/** 画面のルーティング（docs/03_screens.md 1章）。 */
export function App() {
  return (
    <>
      <ScrollToTop />
      <Routes>
        <Route element={<GuestOnly />}>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/signup" element={<SignupPage />} />
        </Route>
        <Route element={<RequireAuth />}>
          <Route element={<AppLayout />}>
            <Route index element={<HomePage />} />
            <Route path="/posts/:postId" element={<PostDetailPage />} />
            <Route path="/posts/:postId/likes" element={<LikersPage />} />
            <Route path="/users/:username" element={<ProfilePage />} />
            <Route
              path="/users/:username/following"
              element={<FollowListPage key="following" kind="following" />}
            />
            <Route
              path="/users/:username/followers"
              element={<FollowListPage key="followers" kind="followers" />}
            />
            <Route path="/search" element={<SearchPage />} />
            <Route path="/settings/profile" element={<ProfileEditPage />} />
          </Route>
        </Route>
        <Route path="*" element={<NotFoundPage />} />
      </Routes>
    </>
  )
}
