import { useId, useState, type ComponentProps, type ReactNode } from 'react'

/** フォームの共通部品（見た目は mock/css/style.css に合わせる）。 */

type FieldProps = {
  label: string
  hint?: string
  error?: string
  children: (props: { id: string; invalid: boolean; describedBy?: string }) => ReactNode
}

/** ラベル・入力欄・項目ごとのエラーをまとめる。 */
export function Field({ label, hint, error, children }: FieldProps) {
  const id = useId()
  const errorId = `${id}-error`
  return (
    <div className="mb-4">
      <label htmlFor={id} className="mb-1 block text-sm font-bold">
        {label}
        {hint && <span className="ml-1 text-xs font-normal text-sub">{hint}</span>}
      </label>
      {children({ id, invalid: !!error, describedBy: error ? errorId : undefined })}
      {error && (
        <p id={errorId} className="mt-1 text-[13px] text-danger">
          {error}
        </p>
      )}
    </div>
  )
}

type InputProps = ComponentProps<'input'> & {
  invalid?: boolean
  describedBy?: string
  /** 入力欄の前に出す文字（ユーザIDの「@」など） */
  addon?: string
}

const frame =
  'flex items-center rounded-md border bg-white focus-within:border-primary focus-within:ring-1 focus-within:ring-primary'

function frameClass(invalid?: boolean) {
  return `${frame} ${invalid ? 'border-danger' : 'border-input'}`
}

const inputClass = 'w-full min-w-0 bg-transparent px-3 py-2 text-[15px] outline-none'

export function TextInput({ invalid, describedBy, addon, ...props }: InputProps) {
  return (
    <div className={frameClass(invalid)}>
      {addon && <span className="pl-3 text-sub">{addon}</span>}
      <input
        className={inputClass}
        aria-invalid={invalid || undefined}
        aria-describedby={describedBy}
        {...props}
      />
    </div>
  )
}

type TextAreaProps = ComponentProps<'textarea'> & { invalid?: boolean; describedBy?: string }

/** 複数行の入力欄（プロフィールの自己紹介など）。 */
export function TextArea({ invalid, describedBy, ...props }: TextAreaProps) {
  return (
    <div className={frameClass(invalid)}>
      <textarea
        className={`${inputClass} resize-y`}
        aria-invalid={invalid || undefined}
        aria-describedby={describedBy}
        {...props}
      />
    </div>
  )
}

/** 表示切替ボタン付きのパスワード欄（S01）。 */
export function PasswordInput({ invalid, describedBy, ...props }: Omit<InputProps, 'addon'>) {
  const [visible, setVisible] = useState(false)
  return (
    <div className={frameClass(invalid)}>
      <input
        className={inputClass}
        type={visible ? 'text' : 'password'}
        aria-invalid={invalid || undefined}
        aria-describedby={describedBy}
        {...props}
      />
      <button
        type="button"
        className="mr-1 rounded-full px-2 py-1 text-sub hover:bg-hover"
        onClick={() => setVisible((v) => !v)}
        aria-label={visible ? 'パスワードを隠す' : 'パスワードを表示'}
        aria-pressed={visible}
      >
        {visible ? '🙈' : '👁'}
      </button>
    </div>
  )
}

/** フォーム全体のエラー（「メールアドレスまたはパスワードが違います」など）。 */
export function FormError({ message }: { message?: string }) {
  if (!message) return null
  return (
    <div role="alert" className="mb-4 rounded-md bg-danger/10 px-3 py-2 text-sm text-danger">
      {message}
    </div>
  )
}

export function SubmitButton({
  pending,
  pendingLabel,
  children,
}: {
  pending: boolean
  pendingLabel: string
  children: ReactNode
}) {
  return (
    <button
      type="submit"
      // 送信中は押せない（S01）
      disabled={pending}
      className="block w-full rounded-full bg-primary px-4 py-2.5 font-bold text-white hover:bg-primary-dark disabled:cursor-not-allowed disabled:opacity-50"
    >
      {pending ? pendingLabel : children}
    </button>
  )
}

/** ログイン・新規登録画面の外枠。 */
export function AuthCard({
  title,
  lead,
  children,
}: {
  title: string
  lead: string
  children: ReactNode
}) {
  return (
    <main className="flex min-h-screen items-start justify-center bg-hover px-4 py-12 sm:items-center">
      <div className="w-full max-w-[400px] rounded-2xl border border-line bg-white p-8 shadow-sm">
        <h1 className="mb-1 text-center text-[26px] font-bold">{title}</h1>
        <p className="mb-6 text-center text-sm text-sub">{lead}</p>
        {children}
      </div>
    </main>
  )
}
