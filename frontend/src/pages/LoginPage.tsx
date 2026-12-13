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
import { loginSchema, type LoginForm } from '../features/auth/schemas'

/** S01 ログイン（F02）。成功したら GuestOnly が元の画面（なければタイムライン）へ移す。 */
export function LoginPage() {
  const { login } = useAuth()
  const location = useLocation()
  const [formError, setFormError] = useState<string>()
  const {
    register,
    handleSubmit,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<LoginForm>({ resolver: zodResolver(loginSchema) })

  const onSubmit = handleSubmit(async (values) => {
    setFormError(undefined)
    try {
      await login(values)
    } catch (error) {
      setFormError(applyApiError(error, ['email', 'password'], setError))
    }
  })

  return (
    <AuthCard title="RaiseTimeLine" lead="ログインしてタイムラインを見よう">
      <form onSubmit={onSubmit} noValidate>
        <FormError message={formError} />
        <Field label="メールアドレス" error={errors.email?.message}>
          {(p) => <TextInput {...p} type="email" autoComplete="email" {...register('email')} />}
        </Field>
        <Field label="パスワード" error={errors.password?.message}>
          {(p) => (
            <PasswordInput {...p} autoComplete="current-password" {...register('password')} />
          )}
        </Field>
        <SubmitButton pending={isSubmitting} pendingLabel="ログイン中…">
          ログイン
        </SubmitButton>
      </form>
      <p className="mt-5 text-center text-sm text-sub">
        アカウントをお持ちでない方
        <br />
        {/* ログイン前に開こうとした画面を、新規登録画面にも引き継ぐ */}
        <Link to="/signup" state={location.state} className="text-primary hover:underline">
          → アカウントを作成
        </Link>
      </p>
    </AuthCard>
  )
}
