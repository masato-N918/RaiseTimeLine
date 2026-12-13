import type { ReactNode } from 'react'

/**
 * 本文の URL をリンクにする（F03 5章）。
 *
 * 本文は HTML として描画しない（NFR-04）。文字列はそのまま React のテキストとして渡すので、
 * `<script>` などは文字として表示される。`http://`・`https://` で始まる部分だけを `<a>` にする。
 */
const URL_PATTERN = /https?:\/\/[A-Za-z0-9\-._~:/?#[\]@!$&'()*+,;=%]+/g
/** URL の直後に付きやすい句読点・閉じかっこは URL に含めない */
const TRAILING_PUNCTUATION = /[.,!?:;'")\]]+$/

export function linkify(text: string): ReactNode[] {
  const nodes: ReactNode[] = []
  let last = 0
  for (const match of text.matchAll(URL_PATTERN)) {
    const url = match[0].replace(TRAILING_PUNCTUATION, '')
    const start = match.index
    if (url.length <= 'https://'.length) {
      continue
    }
    if (start > last) {
      nodes.push(text.slice(last, start))
    }
    nodes.push(
      <a
        key={start}
        href={url}
        target="_blank"
        rel="noopener noreferrer"
        className="text-primary hover:underline"
        // 投稿カードのクリック（詳細へ移る）を起こさない
        onClick={(e) => e.stopPropagation()}
      >
        {url}
      </a>,
    )
    last = start + url.length
  }
  if (last < text.length) {
    nodes.push(text.slice(last))
  }
  return nodes
}
