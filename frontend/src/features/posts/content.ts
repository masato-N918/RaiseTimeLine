/** 投稿本文のルール（F03 4・5章）。バックエンドの PostContentPolicy と同じ処理にする。 */

export const MAX_POST_LENGTH = 280

/** 改行コードをそろえ、前後の空白・改行を取り除き、3 つ以上続く改行を 2 つにまとめる。 */
export function normalizeContent(raw: string): string {
  return raw
    .replace(/\r\n?/g, '\n')
    .trim()
    .replace(/\n{3,}/g, '\n\n')
}

/** 文字数を Unicode のコードポイント単位で数える（絵文字1つ＝1文字）。 */
export function countChars(text: string): number {
  return [...text].length
}

/** 入力中の本文の状態。投稿ボタンを押せるかどうかと、残り文字数。 */
export function checkContent(raw: string) {
  const length = countChars(normalizeContent(raw))
  return {
    remaining: MAX_POST_LENGTH - length,
    tooLong: length > MAX_POST_LENGTH,
    empty: length === 0,
  }
}
