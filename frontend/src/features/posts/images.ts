/** 投稿画像のルール（F04 4章）。サーバでも中身（マジックナンバー）で確かめるので、ここは送る前の早めの案内。 */

export const POST_IMAGE_TYPES = ['image/jpeg', 'image/png', 'image/gif', 'image/webp']
export const MAX_POST_IMAGES = 4
export const MAX_POST_IMAGE_BYTES = 5 * 1024 * 1024

/** すでに count 枚あるところに files を足せるか。足せなければエラーの文言を返す。 */
export function validatePostImages(files: File[], count: number): string | undefined {
  if (count + files.length > MAX_POST_IMAGES) {
    return '画像は4枚まで添付できます'
  }
  if (files.some((f) => !POST_IMAGE_TYPES.includes(f.type))) {
    return 'JPEG・PNG・GIF・WebP の画像を選んでください'
  }
  if (files.some((f) => f.size > MAX_POST_IMAGE_BYTES)) {
    return '1枚5MB以下の画像を選んでください'
  }
  return undefined
}
