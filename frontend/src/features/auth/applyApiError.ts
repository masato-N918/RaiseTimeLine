import type { FieldValues, Path, UseFormSetError } from 'react-hook-form'
import { ApiError } from '../../api/client'

/** 重複エラーは、その項目の下に出す（F01 9章）。 */
const FIELD_BY_CODE: Record<string, string> = {
  USERNAME_TAKEN: 'username',
  EMAIL_TAKEN: 'email',
}

/**
 * API のエラーをフォームに反映する。項目に出せるもの（入力チェック・重複）は項目の下に出し、
 * それ以外はフォーム全体のエラーとして返す。
 */
export function applyApiError<T extends FieldValues>(
  error: unknown,
  fields: readonly Path<T>[],
  setError: UseFormSetError<T>,
): string | undefined {
  if (!(error instanceof ApiError)) {
    return 'エラーが発生しました。時間をおいて再度お試しください'
  }
  const known = new Set<string>(fields)
  let applied = false
  for (const detail of error.details) {
    if (known.has(detail.field)) {
      setError(detail.field as Path<T>, { message: detail.message })
      applied = true
    }
  }
  const field = FIELD_BY_CODE[error.code]
  if (field && known.has(field)) {
    setError(field as Path<T>, { message: error.message })
    applied = true
  }
  return applied ? undefined : error.message
}
