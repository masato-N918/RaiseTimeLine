import { z } from 'zod'
import { countChars, normalizeContent } from '../posts/content'

/** プロフィール編集の入力チェック（F09 4章）。メッセージはバックエンドと同じにする。 */

export const MAX_BIO_LENGTH = 160

export const profileSchema = z.object({
  // 表示名は登録時（F01）と同じルール
  displayName: z
    .string()
    .trim()
    .min(1, { error: '表示名は1〜50文字で入力してください' })
    .max(50, { error: '表示名は1〜50文字で入力してください' }),
  // 自己紹介は投稿本文と同じく、前後の空白を除き、続く改行をまとめてから数える（絵文字1つ＝1文字）
  bio: z
    .string()
    .transform(normalizeContent)
    .refine((v) => countChars(v) <= MAX_BIO_LENGTH, {
      error: '自己紹介は160文字以内で入力してください',
    }),
})

export type ProfileFormInput = z.input<typeof profileSchema>
export type ProfileFormOutput = z.output<typeof profileSchema>
