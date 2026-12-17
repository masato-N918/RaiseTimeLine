/** アイコン画像のルール（F09 4章）。サーバでも中身（マジックナンバー）で確かめるので、ここは送る前の早めの案内。 */

export const AVATAR_TYPES = ['image/jpeg', 'image/png', 'image/webp']
export const MAX_AVATAR_BYTES = 2 * 1024 * 1024
export const AVATAR_ERROR = 'JPEG・PNG・WebP の2MB以下の画像を選んでください'

/** 選んだファイルがアイコンに使えなければエラーの文言を返す。 */
export function validateAvatar(file: File): string | undefined {
  if (!AVATAR_TYPES.includes(file.type) || file.size > MAX_AVATAR_BYTES) {
    return AVATAR_ERROR
  }
  return undefined
}
