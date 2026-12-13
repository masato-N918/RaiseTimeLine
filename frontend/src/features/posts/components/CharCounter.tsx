/** 残り文字数（F03）。超えたら赤く表示する。 */
export function CharCounter({ remaining }: { remaining: number }) {
  return (
    <span
      aria-live="polite"
      className={`text-sm ${remaining < 0 ? 'font-bold text-danger' : remaining <= 20 ? 'text-[#ffad1f]' : 'text-sub'}`}
    >
      残り {remaining} 文字
    </span>
  )
}
