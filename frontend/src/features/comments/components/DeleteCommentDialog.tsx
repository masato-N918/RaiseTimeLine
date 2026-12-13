import { ApiError } from '../../../api/client'
import { Dialog } from '../../../components/Dialog'
import { useDeleteComment } from '../queries'

/** コメントの削除確認ダイアログ（F08）。削除は取り消せない。 */
export function DeleteCommentDialog({
  postId,
  commentId,
  onClose,
}: {
  postId: number
  commentId: number
  onClose: () => void
}) {
  const deleteComment = useDeleteComment(postId)

  const onDelete = () => {
    deleteComment.mutate(commentId, {
      onSuccess: onClose,
      onError: (e) => {
        // すでに削除されていたら一覧から消えるので、ダイアログも閉じる
        if (e instanceof ApiError && e.code === 'COMMENT_NOT_FOUND') onClose()
      },
    })
  }

  return (
    <Dialog title="このコメントを削除しますか？" onClose={onClose}>
      <p className="mb-4 text-sm text-sub">削除すると元に戻せません。</p>
      {deleteComment.error && (
        <p role="alert" className="mb-3 text-sm text-danger">
          {deleteComment.error instanceof ApiError
            ? deleteComment.error.message
            : '削除に失敗しました'}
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
          disabled={deleteComment.isPending}
          className="rounded-full bg-danger px-4 py-1.5 font-bold text-white disabled:opacity-50"
        >
          {deleteComment.isPending ? '削除中…' : '削除する'}
        </button>
      </div>
    </Dialog>
  )
}
