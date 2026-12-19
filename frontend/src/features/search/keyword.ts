import { countChars } from '../posts/content'

/** ユーザ検索のキーワード（F12 4章）。メッセージはバックエンドと同じにする。 */

export const MAX_KEYWORD_LENGTH = 50
export const KEYWORD_TOO_LONG = '検索キーワードを50文字以内で入力してください'

/** 前後の空白と先頭の @ を取り除く（バックエンドと同じ規則）。空ならまだ検索しない。 */
export function normalizeKeyword(raw: string): string {
  const s = raw.trim()
  return s.startsWith('@') ? s.slice(1).trim() : s
}

/** 50 文字（絵文字1つ＝1文字）を超えるか。超えるなら API を呼ばずにエラーを出す。 */
export function isKeywordTooLong(keyword: string): boolean {
  return countChars(keyword) > MAX_KEYWORD_LENGTH
}

/** 検索結果のクエリキー。フォロー・解除のあとに行を書き換えるため、follows/queries からも使う。 */
export const searchKeys = {
  all: ['user-search'] as const,
  result: (keyword: string) => ['user-search', keyword] as const,
}
