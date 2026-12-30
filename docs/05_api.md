# API設計

各APIの詳しい仕様（入力チェック・業務ルール・例）は、各機能定義書に書いています。この文書では、全APIで共通のルールとエンドポイントの一覧を定めます。

## 1. 共通仕様

| 項目 | 内容 |
|---|---|
| 方式 | REST / JSON（画像を送るAPIだけ `multipart/form-data`） |
| ベースURL | `/api/v1`（本番は `https://<ドメイン>/api/v1`。CloudFront が `/api/*` を ALB 経由でアプリへ渡す） |
| 文字コード | UTF-8 |
| 日時 | ISO 8601 の UTC（例：`2026-12-05T03:00:00Z`）。画面で JST に変換 |
| JSON のキー | キャメルケース（`likeCount`） |
| 認証 | `Authorization: Bearer <JWT>`（アクセストークン、15分）。`/auth/register`・`/auth/login`・`/auth/refresh`・`/auth/logout` 以外は必須。リフレッシュトークンは `refresh_token` Cookie（HttpOnly、`Path=/api/v1/auth`）でやり取りする（[F02](02_features/F02_auth.md)） |
| ユーザの指定 | URL では内部IDではなく `username` を使う。自分自身は `me` |
| CORS | ローカルは `http://localhost:5173`、本番は CloudFront の URL（`APP_CORS_ALLOWED_ORIGINS_0`）だけを許可する。本番は画面と API が同じドメインだが、アプリからは別オリジンに見えるため許可が必要（[インフラ構成](07_infrastructure.md) 1.1） |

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
- カーソルの中身はAPI側の都合で決める文字列で、フロントは中身を解釈せずそのまま送り返す（投稿一覧は投稿ID、コメント一覧はコメントID、いいねしたユーザ・フォロー中・フォロワーの一覧は「作成日時＋ユーザID」を Base64URL にしたもの、ユーザ検索は「順位＋username」を Base64URL にしたもの）。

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
| A20 | GET | `/timeline?type=all\|following` | タイムライン | 必要 | [F06](02_features/F06_timeline.md) |
| A21 | GET | `/timeline/new-count?type=all\|following&since={投稿ID}` | 新着の投稿数（自分の投稿は除く。最大100、新着ボタン用） | 必要 | [F06](02_features/F06_timeline.md) |
| A30 | PUT | `/posts/{postId}/likes/me` | いいねする | 必要 | [F07](02_features/F07_like.md) |
| A31 | DELETE | `/posts/{postId}/likes/me` | いいねを取り消す | 必要 | [F07](02_features/F07_like.md) |
| A32 | GET | `/posts/{postId}/likes` | いいねしたユーザ一覧（いいねした日時の新しい順） | 必要 | [F07](02_features/F07_like.md) |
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
springdoc-openapi で、実装（Controller・DTO・注釈）から OpenAPI 3.1 の仕様書を生成します。

| 確認方法 | 内容 |
|---|---|
| [`docs/api/openapi.yaml`](api/openapi.yaml) | 生成した仕様書（コミット済み）。サーバを起動しなくても読め、PR で API の変更が差分として見える |
| Swagger UI（`http://localhost:8080/swagger-ui.html`） | `local` プロファイルのときだけ有効。右上の Authorize にアクセストークンを入れると、認証が必要な API も試せる。本番では `/v3/api-docs`・Swagger UI とも 404 |

### 4.1 生成の仕組み
- `OpenApiDocumentTest` が MockMvc で `/v3/api-docs.yaml` を取得し、コミット済みの `docs/api/openapi.yaml` と比べる。**違えば `./gradlew test` が失敗する**ので、実装と仕様書のずれに気づける
- API を変えたら `./gradlew updateOpenApi`（`backend/` で実行）で仕様書を書き換え、同じ PR でコミットする
- テストの仕組み（Testcontainers）で動くので、DB・S3 の準備やサーバの起動は不要（Docker は必要）

### 4.2 注釈の書き方
| 書くこと | 書き方 |
|---|---|
| 機能のまとまり | クラスに `@Tag(name = OpenApiConfig.TAG_POST)`（タグの順番・説明は `OpenApiConfig` に定義） |
| API 番号・概要 | `@Operation(operationId = "createPost", summary = "A10: 投稿", description = "...")`。operationId は一意で安定した名前にする |
| 成功時のステータス | 200 以外（201・204）は `@ApiResponse(responseCode = "201", description = "...")` |
| その API 固有のエラー | `@ApiErrors({ErrorCode.FORBIDDEN, ErrorCode.POST_NOT_FOUND})`。ステータス・説明・例は `ErrorCode` から組み立てる |
| 全 API 共通のエラー | 書かない。400 `VALIDATION_ERROR`・500 `INTERNAL_ERROR`、認証が必要な API には 401 `UNAUTHORIZED` を自動で付ける |
| 認証が不要な API | `@SecurityRequirements`（中身なし）で全体の Bearer 認証を外す |
| 項目の説明 | 入力チェック（`@Size`・`@Pattern` など）は自動で反映される。独自の検証や分かりにくい項目だけ `@Schema(description = ...)` を付ける |

- 業務ルール・受け入れ条件の正は、これまでどおり機能定義書（`docs/02_features/`）。`openapi.yaml` は、実装から生成したリクエスト・レスポンスの形の一覧として使う
