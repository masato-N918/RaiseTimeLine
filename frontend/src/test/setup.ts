import '@testing-library/jest-dom/vitest'
import { cleanup } from '@testing-library/react'
import { afterEach, vi } from 'vitest'
import { setAccessToken } from '../api/client'

// jsdom は scrollTo を持たず、呼ぶたびに警告を出すので、何もしない関数にしておく（ScrollToTop が呼ぶ）
window.scrollTo = () => {}

afterEach(() => {
  cleanup()
  setAccessToken(null)
  vi.unstubAllGlobals()
  vi.restoreAllMocks()
})
