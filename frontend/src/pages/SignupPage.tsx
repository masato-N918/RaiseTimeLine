import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { Link, useLocation } from 'react-router'
import {
  AuthCard,
  Field,
  FormError,
  PasswordInput,
  SubmitButton,
  TextInput,
} from '../components/form'
import { applyApiError } from '../features/auth/applyApiError'
import { useAuth } from '../features/auth/authContext'
import { registerSchema, type RegisterForm } from '../features/auth/schemas'

const FIELDS = ['username', 'displayName', 'email', 'password', 'passwordConfirm'] as const

/** S02 新規登録（F01）。登録するとそのままログイン状態になる。 */
export function SignupPage() {
  const { register: signUp } = useAuth()
  const location = useLocation()
  const [formError, setFormError] = useState<string>()
  const {
    register,
    handleSubmit,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<RegisterForm>({
    resolver: zodResolver(registerSchema),
    // 送信したときにチェックし、その後は入力のたびにチェックし直す（React Hook Form の既定）。
    // フォーカスが外れたときにチェックすると、エラー文で「登録する」ボタンがずれて押せないことがある
    mode: 'onSubmit',
    reValidateMode: 'onChange',
  })

  const onSubmit = handleSubmit(async (values) => {
    setFormError(undefined)
    try {
      await signUp({
        username: values.username,
        displayName: values.displayName.trim(),
        email: values.email.trim(),
        password: values.password,
      })
    } catch (error) {
      setFormError(applyApiError(error, FIELDS, setError))
    }
  })

  return (
    <AuthCard title="アカウントを作成" lead="RaiseTimeLine をはじめよう">
      <form onSubmit={onSubmit} noValidate>
        <FormError message={formError} />
        <Field
          label="ユーザID"
          hint="（3〜15文字・半角英数字と_／登録後は変更できません）"
          error={errors.username?.message}
        >
          {(p) => <TextInput {...p} addon="@" autoComplete="username" {...register('username')} />}
        </Field>
        <Field label="表示名" hint="（1〜50文字）" error={errors.displayName?.message}>
          {(p) => <TextInput {...p} autoComplete="nickname" {...register('displayName')} />}
        </Field>
        <Field label="メールアドレス" error={errors.email?.message}>
          {(p) => <TextInput {...p} type="email" autoComplete="email" {...register('email')} />}
        </Field>
        <Field
          label="パスワード"
          hint="（8文字以上・英字と数字を含む）"
          error={errors.password?.message}
        >
          {(p) => <PasswordInput {...p} autoComplete="new-password" {...register('password')} />}
        </Field>
        <Field label="パスワード（確認）" error={errors.passwordConfirm?.message}>
          {(p) => (
            <PasswordInput {...p} autoComplete="new-password" {...register('passwordConfirm')} />
          )}
        </Field>
        <SubmitButton pending={isSubmitting} pendingLabel="登録中…">
          登録する
        </SubmitButton>
      </form>
      <p className="mt-5 text-center text-sm text-sub">
        <Link to="/login" state={location.state} className="text-primary hover:underline">
          → ログインはこちら
        </Link>
      </p>
    </AuthCard>
  )
}
