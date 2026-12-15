/** プロフィール（F09）のクエリキー。投稿の作成・削除で投稿数を取り直すため、posts/queries からも使う。 */
export const profileKeys = {
  all: ['profile'] as const,
  detail: (username: string) => ['profile', username] as const,
}
