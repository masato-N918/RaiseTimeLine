# 機能一覧

各機能の詳細は、機能ごとの「機能定義書」に書いています。
機能を追加するときは [テンプレート](_template.md) を複製し、この一覧に1行追加してください。

## 1. 機能一覧

| ID | 機能名 | 概要 | 優先度 | 定義書 |
|---|---|---|---|---|
| F01 | ユーザ登録 | ユーザID・表示名・メール・パスワードでアカウントを作成する | MVP | [F01](F01_user_registration.md) |
| F02 | ログイン／ログアウト | メールとパスワードでログインし、JWT で認証状態を保つ | MVP | [F02](F02_auth.md) |
| F03 | 投稿（テキスト） | 280文字までのテキストを投稿する | MVP | [F03](F03_post.md) |
| F04 | 画像投稿 | 投稿に画像を最大4枚添付する（S3に保存） | MVP | [F04](F04_post_image.md) |
| F05 | 投稿の編集・削除 | 自分の投稿の本文を編集・削除する | MVP | [F05](F05_post_edit_delete.md) |
| F06 | タイムライン | 「すべて」「フォロー中」の投稿を新しい順に表示する。いいね数・コメント数も表示 | MVP | [F06](F06_timeline.md) |
| F07 | いいね | 投稿にいいねする／取り消す。件数といいねしたユーザを表示 | MVP | [F07](F07_like.md) |
| F08 | コメント | 投稿にコメントする／自分のコメントを削除する。件数を表示 | MVP | [F08](F08_comment.md) |
| F09 | プロフィール | プロフィールの表示（投稿一覧・各種件数）と編集（アイコン・表示名・自己紹介） | MVP | [F09](F09_profile.md) |
| F10 | フォロー／フォロワー | ユーザをフォロー／解除する。フォロー中・フォロワーの一覧を表示 | MVP | [F10](F10_follow.md) |
| F11 | ユーザ探索 | 投稿・コメント・一覧のユーザ名からプロフィールへ移動し、フォローできる導線 | MVP | [F11](F11_user_discovery.md) |
| F12 | ユーザ検索 | ユーザID・表示名の部分一致でユーザを検索し、結果からプロフィールへ移動・フォローする | MVP | [F12](F12_user_search.md) |

優先度：**MVP** = 最初のリリースで必ず作る ／ **拡張** = 余裕があれば作る

### 将来拡張（今回は対象外）
| 仮ID | 機能名 |
|---|---|
| F90 | 投稿本文のキーワード検索（ユーザ検索は F12 で対応） |
| F91 | 通知 |
| F92 | リポスト・引用 |
| F93 | パスワード再設定・メール認証 |

---

## 2. 機能の関係

```mermaid
flowchart LR
  F01[F01 ユーザ登録] --> F02[F02 ログイン]
  F02 --> F03[F03 投稿]
  F03 --> F04[F04 画像投稿]
  F03 --> F05[F05 編集・削除]
  F03 --> F06[F06 タイムライン]
  F06 --> F07[F07 いいね]
  F06 --> F08[F08 コメント]
  F06 --> F11[F11 ユーザ探索]
  F11 --> F09[F09 プロフィール]
  F12[F12 ユーザ検索] --> F09
  F09 --> F10[F10 フォロー]
  F10 --> F06
```

---

## 3. トレーサビリティ表

各機能が、どの画面・API・テーブルに対応するかの一覧です。画面IDは [画面設計](../03_screens.md)、APIは [API設計](../05_api.md)、テーブルは [DB設計](../04_database.md) を参照。

| ID | 画面 | API | テーブル | 関連する非機能要件 |
|---|---|---|---|---|
| F01 | S02 | `POST /auth/register` | users, refresh_tokens | NFR-01, NFR-42 |
| F02 | S01, S05（スマートフォンのログアウト）, 全画面（サイドメニュー） | `POST /auth/login`, `GET /auth/me`, `POST /auth/refresh`, `POST /auth/logout` | users, refresh_tokens | NFR-01, NFR-02 |
| F03 | S03, S04 | `POST /posts`, `GET /posts/{postId}` | posts | NFR-04 |
| F04 | S03, S04, S05 | `POST /posts`（multipart） | post_images | NFR-05, NFR-09 |
| F05 | S03, S04, S05 | `PATCH /posts/{postId}`, `DELETE /posts/{postId}` | posts | NFR-03 |
| F06 | S03 | `GET /timeline`, `GET /timeline/new-count` | posts, post_images, likes, comments, follows | NFR-10〜12 |
| F07 | S03, S04, S05, S09 | `PUT/DELETE /posts/{postId}/likes/me`, `GET /posts/{postId}/likes` | likes | NFR-41 |
| F08 | S03, S04, S05 | `GET/POST /posts/{postId}/comments`, `DELETE /comments/{commentId}` | comments | NFR-03, NFR-04 |
| F09 | S05, S06 | `GET /users/{username}`, `GET /users/{username}/posts`, `PATCH /users/me`, `PUT/DELETE /users/me/avatar` | users | NFR-03, NFR-05 |
| F10 | S05, S07, S08, S09, S11 | `PUT/DELETE /users/{username}/follow`, `GET /users/{username}/following`, `GET /users/{username}/followers` | follows | — |
| F11 | S03, S04, S05, S07, S08, S09, S10, S11 | `GET /users/{username}`（F09と共通） | users, follows | — |
| F12 | S11, 全画面（メニュー） | `GET /users?q=` | users, follows | NFR-10, NFR-13 |

### 件数・状態フィールドの一貫性

画面・API・DBで、次の名前と意味を揃えます。

| フィールド | 意味 | 求め方 | 使う機能 |
|---|---|---|---|
| `likeCount` | 投稿のいいね数 | `likes` を投稿ごとに COUNT | F06, F07 |
| `commentCount` | 投稿のコメント数（削除済みは除く） | `comments` を `deleted_at IS NULL` で COUNT | F06, F08 |
| `likedByMe` | ログイン中のユーザがいいね済みか | `likes` に（自分, 投稿）の行があるか | F06, F07 |
| `isFollowing` | ログイン中のユーザが相手をフォロー中か | `follows` に（自分 → 相手）の行があるか | F07, F09, F10, F11, F12 |
| `isFollowedBy` | 相手がログイン中のユーザをフォロー中か | `follows` に（相手 → 自分）の行があるか | F07, F09, F10, F11, F12 |
| `postCount` / `followingCount` / `followerCount` | ユーザの投稿数・フォロー数・フォロワー数 | 各テーブルを COUNT | F09, F10 |
