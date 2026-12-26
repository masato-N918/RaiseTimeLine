import { useLayoutEffect } from 'react'
import { useLocation, useNavigationType } from 'react-router'

/**
 * 別の画面へ移ったら、先頭から表示する（F11 5章）。
 *
 * 「戻る」「進む」（POP）では何もせず、ブラウザが元のスクロール位置に戻すのに任せる。
 * パスだけを見るので、タイムラインのタブの切り替えや検索（?tab= や ?q= だけの変化）では動かない。
 */
export function ScrollToTop() {
  const { pathname } = useLocation()
  const navigationType = useNavigationType()

  useLayoutEffect(() => {
    if (navigationType !== 'POP') {
      window.scrollTo({ top: 0 })
    }
    // 移り方は画面を移った時点の値だけを使う。同じ画面のまま変わっても先頭へは戻さない
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [pathname])

  return null
}
