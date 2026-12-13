# API設計

各APIの詳しい仕様（入力チェック・業務ルール・例）は、各機能定義書に書いています。この文書では、全APIで共通のルールとエンドポイントの一覧を定めます。

## 1. 共通仕様

| 項目 | 内容 |
|---|---|
| 方式 | REST / JSON（画像を送るAPIだけ `multipart/form-data`） |
| ベースURL | `/api/v1`（本番は `https://<ドメイン>/api/v1`。ALB が `/api/*` を EC2 へ振り分ける） |
| 文字コード | UTF-8 |
| 日時 | ISO 8601 の UTC（例：`2026-12-05T03:00:00Z`）。画面で JST に変換 |
| JSON のキー | キャメルケース（`likeCount`） |
| 認証 | `Authorization: Bearer <JWT>`（アクセストークン、15分）。`/auth/register`・`/auth/login`・`/auth/refresh`・`/auth/logout` 以外は必須。リフレッシュトークンは `refresh_token` Cookie（HttpOnly、`Path=/api/v1/auth`）でやり取りする（[F02](02_features/F02_auth.md)） |
| ユーザの指定 | URL では内部IDではなく `username` を使う。自分自身は `me` |
| CORS | ローカル開発時のみ `http://localhost:5173` を許可。本番はフロントと API を同じドメインにして CORS 不要にする |

### 1.1 HTTPステータス
| ステータス | 使う場面 |
|---|---|
| 200 OK | 取得・更新の成功 |
| 201 Created | 作成の成功（登録、投稿、コメント） |
| 204 No Content | 削除の成功（返す内容がないとき） |
| 400 Bad Request | 入力チェックエラー |
| 401 Unauthorized | 未ログイン、トークンが不正・期限切れ |
| 403 Forbidden | 他人のデータを変更しようとした |
| 404 Not Found | データがない・削除済み |
| 409 Conflict | 重複（username・email） |
| 413 Payload Too Large | ファイルが大きすぎる |
| 500 Internal Server Error | 想定外のエラー |

### 1.2 エラーレスポンス
すべてのエラーを同じ形で返します（Spring の `@RestControllerAdvice` でまとめて処理）。
```json
{
  "code": "VALIDATION_ERROR",
  "message": "入力内容に誤りがあります",
  "details": [
    { "field": "content", "message": "280文字以内で入力してください" }
  ]
}
```

| エラーコード | HTTP | 意味 |
|---|---|---|
| `VALIDATION_ERROR` | 400 | 入力チェックエラー（`details` に項目ごとの内容） |
| `CANNOT_FOLLOW_SELF` | 400 | 自分自身をフォロー |
| `TOO_MANY_IMAGES` | 400 | 画像が5枚以上 |
| `UNSUPPORTED_IMAGE_TYPE` | 400 | 対応していない画像形式 |
| `INVALID_CREDENTIALS` | 401 | メールまたはパスワードが違う |
| `UNAUTHORIZED` | 401 | 未ログイン・トークン不正（リフレッシュトークンの不明・期限切れ・失効済みも含む） |
| `FORBIDDEN` | 403 | 権限がない |
| `USER_NOT_FOUND` / `POST_NOT_FOUND` / `COMMENT_NOT_FOUND` | 404 | データがない |
| `NOT_FOUND` | 404 | 存在しない URL |
| `USERNAME_TAKEN` / `EMAIL_TAKEN` | 409 | 重複 |
| `IMAGE_TOO_LARGE` | 413 | 画像が大きすぎる |
| `STORAGE_ERROR` | 500 | S3 への保存失敗 |
| `INTERNAL_ERROR` | 500 | その他 |

- 上の表にない 4xx（405 Method Not Allowed、415 Unsupported Media Type など）は、HTTP ステータス名（例：`METHOD_NOT_ALLOWED`）を `code` にして同じ形で返す。
- 本文の JSON が読めない（形式が壊れている）ときは 400 `VALIDATION_ERROR`（`details` は空）。
- パスやクエリの値が不正（`/posts/abc`、`limit=100`、必須パラメータがない など）なときも 400 `VALIDATION_ERROR`（`details` にパラメータ名）。

### 1.3 ページング（カーソル方式）
一覧APIはすべて同じ形です。
- リクエスト：`?cursor=<前回のnextCursor>&limit=20`（`limit` は 1〜50、既定 20）
- レスポンス：
```json
{ "items": [ ... ], "nextCursor": "961" }
```
- `nextCursor` が `null` なら最後のページ。
- カーソルの中身はAPI側の都合で決める文字列で、フロントは中身を解釈せずそのまま送り返す（投稿一覧は投稿ID、フォロー一覧などは「作成日時＋ID」を Base64 にしたもの）。

## 2. 共通オブジェクト

### 投稿オブジェクト
```json
{
  "id": 980,
  "content": "今日は JPA の N+1 問題を勉強した",
  "images": [
    { "url": "https://cdn.example.com/posts/980/3f1c.jpg", "sortOrder": 0, "width": 1200, "height": 800 }
  ],
  "author": { "username": "hanako", "displayName": "はなこ", "avatarUrl": "https://cdn.example.com/avatars/2/a1.png" },
  "likeCount": 5,
  "commentCount": 2,
  "likedByMe": true,
  "isMine": false,
  "createdAt": "2026-12-05T02:10:00Z",
  "editedAt": null
}
```

### ユーザ一覧オブジェクト（いいねしたユーザ・フォロー中・フォロワー・ユーザ検索）
```json
{
  "username": "jiro",
  "displayName": "じろう",
  "avatarUrl": null,
  "bio": "Spring Boot 好き",
  "isMe": false,
  "isFollowing": true,
  "isFollowedBy": false
}
```

### プロフィールオブジェクト
```json
{
  "username": "hanako",
  "displayName": "はなこ",
  "bio": "Java と React を勉強中です",
  "avatarUrl": "https://cdn.example.com/avatars/2/a1.png",
  "createdAt": "2026-11-01T00:00:00Z",
  "postCount": 42,
  "followingCount": 10,
  "followerCount": 8,
  "isMe": false,
  "isFollowing": false,
  "isFollowedBy": true
}
```

## 3. エンドポイント一覧

| No | メソッド | パス | 概要 | 認証 | 機能 |
|---|---|---|---|---|---|
| A01 | POST | `/auth/register` | ユーザ登録 | 不要 | [F01](02_features/F01_user_registration.md) |
| A02 | POST | `/auth/login` | ログイン | 不要 | [F02](02_features/F02_auth.md) |
| A03 | GET | `/auth/me` | ログイン中のユーザ情報 | 必要 | [F02](02_features/F02_auth.md) |
| A04 | POST | `/auth/refresh` | アクセストークンの再発行（Cookie のリフレッシュトークンを使う） | 不要（Cookie） | [F02](02_features/F02_auth.md) |
| A05 | POST | `/auth/logout` | ログアウト（リフレッシュトークンの失効、204） | 不要（Cookie） | [F02](02_features/F02_auth.md) |
| A10 | POST | `/posts` | 投稿（テキスト・画像、multipart） | 必要 | [F03](02_features/F03_post.md), [F04](02_features/F04_post_image.md) |
| A11 | GET | `/posts/{postId}` | 投稿1件 | 必要 | [F03](02_features/F03_post.md) |
| A12 | PATCH | `/posts/{postId}` | 投稿の編集（本人） | 必要 | [F05](02_features/F05_post_edit_delete.md) |
| A13 | DELETE | `/posts/{postId}` | 投稿の削除（本人） | 必要 | [F05](02_features/F05_post_edit_delete.md) |
| A20 | GET | `/timeline?type=all\|following` | タイムライン（`following` は M6 まで 400） | 必要 | [F06](02_features/F06_timeline.md) |
| A21 | GET | `/timeline/new-count?type=all&since={投稿ID}` | 新着の投稿数（自分の投稿は除く。最大100、新着ボタン用） | 必要 | [F06](02_features/F06_timeline.md) |
| A30 | PUT | `/posts/{postId}/likes/me` | いいねする | 必要 | [F07](02_features/F07_like.md) |
| A31 | DELETE | `/posts/{postId}/likes/me` | いいねを取り消す | 必要 | [F07](02_features/F07_like.md) |
| A32 | GET | `/posts/{postId}/likes` | いいねしたユーザ一覧（`isFollowing`・`isFollowedBy` は M6 まで false） | 必要 | [F07](02_features/F07_like.md) |
| A40 | GET | `/posts/{postId}/comments` | コメント一覧（古い順） | 必要 | [F08](02_features/F08_comment.md) |
| A41 | POST | `/posts/{postId}/comments` | コメントする | 必要 | [F08](02_features/F08_comment.md) |
| A42 | DELETE | `/comments/{commentId}` | コメント削除（本人） | 必要 | [F08](02_features/F08_comment.md) |
| A50 | GET | `/users/{username}` | プロフィール | 必要 | [F09](02_features/F09_profile.md), [F11](02_features/F11_user_discovery.md) |
| A51 | GET | `/users/{username}/posts` | ユーザの投稿一覧 | 必要 | [F09](02_features/F09_profile.md) |
| A52 | PATCH | `/users/me` | プロフィール編集 | 必要 | [F09](02_features/F09_profile.md) |
| A53 | PUT | `/users/me/avatar` | アイコン変更（multipart） | 必要 | [F09](02_features/F09_profile.md) |
| A54 | DELETE | `/users/me/avatar` | アイコンを既定に戻す | 必要 | [F09](02_features/F09_profile.md) |
| A55 | GET | `/users?q={キーワード}` | ユーザ検索（ユーザID・表示名の部分一致） | 必要 | [F12](02_features/F12_user_search.md) |
| A60 | PUT | `/users/{username}/follow` | フォローする | 必要 | [F10](02_features/F10_follow.md) |
| A61 | DELETE | `/users/{username}/follow` | フォロー解除 | 必要 | [F10](02_features/F10_follow.md) |
| A62 | GET | `/users/{username}/following` | フォロー中一覧 | 必要 | [F10](02_features/F10_follow.md) |
| A63 | GET | `/users/{username}/followers` | フォロワー一覧 | 必要 | [F10](02_features/F10_follow.md) |
| — | GET | `/actuator/health` | ヘルスチェック（ALB用、`/api/v1` の外） | 不要 | NFR-24 |

### 設計メモ：いいね・フォローに PUT / DELETE を使う理由
`POST /posts/{id}/like` だと、2回送ると「2回いいね」の意味になってしまいます。`PUT .../likes/me`（「自分のいいねがある状態にする」）と `DELETE .../likes/me`（「ない状態にする」）にすると、何度送っても結果が同じ（**冪等**）になり、連打や通信の再送に強くなります。

## 4. API仕様書の自動生成
実装時は springdoc-openapi を導入し、`/swagger-ui.html` で API 仕様を確認・試せるようにします（本番では無効にする）。
