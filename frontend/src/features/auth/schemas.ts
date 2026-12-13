import { z } from 'zod'

/** 入力チェック（F01・F02 の 4章）。メッセージはバックエンドと同じにする。 */

const utf8Bytes = (value: string) => new TextEncoder().encode(value).length

export const loginSchema = z.object({
  email: z.string().trim().min(1, { error: 'メールアドレスを入力してください' }),
  password: z.string().min(1, { error: 'パスワードを入力してください' }),
})

export type LoginForm = z.infer<typeof loginSchema>

export const registerSchema = z
  .object({
    username: z.string().regex(/^[A-Za-z0-9_]{3,15}$/, {
      error: 'ユーザIDは3〜15文字の半角英数字と_で入力してください',
    }),
    displayName: z
      .string()
      .trim()
      .min(1, { error: '表示名は1〜50文字で入力してください' })
      .max(50, { error: '表示名は1〜50文字で入力してください' }),
    email: z
      .string()
      .trim()
      .max(255, { error: 'メールアドレスは255文字以内で入力してください' })
      .pipe(z.email({ error: 'メールアドレスの形式が正しくありません' })),
    password: z
      .string()
      .refine((v) => v.length >= 8 && /[A-Za-z]/.test(v) && /[0-9]/.test(v), {
        error: 'パスワードは8文字以上で、英字と数字を含めてください',
      })
      // BCrypt は 72 バイトを超えた部分を無視するため、上限をバイト数で決めている
      .refine((v) => utf8Bytes(v) <= 72, {
        error: 'パスワードは72バイト（半角72文字）以内で入力してください',
      }),
    passwordConfirm: z.string(),
  })
  .refine((v) => v.password === v.passwordConfirm, {
    error: 'パスワードが一致しません',
    path: ['passwordConfirm'],
  })

export type RegisterForm = z.input<typeof registerSchema>
