import { ApiError } from '../../../api/client'
import { Dialog } from '../../../components/Dialog'
import { useDeletePost } from '../queries'

/** 削除確認ダイアログ（F05）。削除は取り消せない。 */
export function DeletePostDialog({
  postId,
  onClose,
  onDeleted,
}: {
  postId: number
  onClose: () => void
  onDeleted?: () => void
}) {
  const deletePost = useDeletePost()

  const onDelete = () => {
    deletePost.mutate(postId, {
      onSuccess: () => {
        onClose()
        onDeleted?.()
      },
    })
  }

  return (
    <Dialog title="この投稿を削除しますか？" onClose={onClose}>
      <p className="mb-4 text-sm text-sub">削除すると元に戻せません。</p>
      {deletePost.error && (
        <p role="alert" className="mb-3 text-sm text-danger">
          {deletePost.error instanceof ApiError ? deletePost.error.message : '削除に失敗しました'}
        </p>
      )}
      <div className="flex justify-end gap-3">
        <button
          type="button"
          onClick={onClose}
          className="rounded-full border border-input px-4 py-1.5 font-bold hover:bg-hover"
        >
          キャンセル
        </button>
        <button
          type="button"
          onClick={onDelete}
          disabled={deletePost.isPending}
          className="rounded-full bg-danger px-4 py-1.5 font-bold text-white disabled:opacity-50"
        >
          {deletePost.isPending ? '削除中…' : '削除する'}
        </button>
      </div>
    </Dialog>
  )
}
