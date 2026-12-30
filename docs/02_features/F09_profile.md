# F09 プロフィール

| 項目 | 内容 |
|---|---|
| 機能ID | F09 |
| 優先度 | MVP |
| 関連要件 | BR-05, NFR-03, NFR-05 |
| 関連機能 | F04（画像保存の仕組み）、F10、F11 |

## 1. 概要
ユーザのプロフィール画面を表示する。アイコン・表示名・`@username`・自己紹介・登録日・投稿数・フォロー数・フォロワー数と、そのユーザの投稿一覧を表示する。自分のプロフィールでは、アイコン・表示名・自己紹介を編集できる。

## 2. ユーザーストーリー
- ログインユーザとして、自分を紹介する文章とアイコンを設定したい。なぜなら他の受講生に自分を知ってもらいたいから。
- 閲覧するユーザとして、ある人の投稿をまとめて読みたい。なぜならフォローするか決めたいから。

## 3. 対象画面
| 画面ID | 画面名 | この機能での役割 |
|---|---|---|
| S05 | プロフィール（`/users/{username}`） | プロフィール情報と投稿一覧 |
| S06 | プロフィール編集（`/settings/profile`） | 編集フォーム |

## 4. 入力項目とバリデーション（編集）
| 項目 | 必須 | 型 | ルール | エラーメッセージ |
|---|---|---|---|---|
| displayName | ○ | 文字列 | 1〜50文字（前後の空白を除いてから数える。登録時の F01 と同じ） | 「表示名は1〜50文字で入力してください」 |
| bio（自己紹介） | × | 文字列 | 0〜160文字（絵文字1つ＝1文字で数える）。改行可。投稿本文と同じく前後の空白を除き、3つ以上続く改行は2つにまとめてから数える。省略したら空 | 「自己紹介は160文字以内で入力してください」 |
| avatar（アイコン） | × | ファイル | JPEG / PNG / WebP、2MB 以下、縦横それぞれ 8192px 以下。正方形に切り抜いて表示（保存は元画像） | 「JPEG・PNG・WebP の2MB以下の画像を選んでください」 |

## 5. 業務ルール
- プロフィールは、ログインしていれば誰のものでも見られる（全アカウント公開）。
- 編集できるのは自分のプロフィールだけ。編集 API は `/users/me` に対して行い、他人の情報を指定できない作りにする（NFR-03）。
- username と email はこの画面では変更できない（`PATCH /users/me` に送っても無視する）。
- URL の username は大文字小文字を区別しない（`/users/Hanako` でも hanako のプロフィールを表示する）。
- アイコン未設定時は既定のアイコン（表示名の最初の1文字を、username から決まる色の丸に重ねたもの）を表示する。画像ではなく画面側で描く。
- アイコンを変更したら、古い画像は S3 から削除する。S3 キー：`avatars/{userId}/{UUID}.{拡張子}`（拡張子はファイルの中身で判定した形式から付ける）。
- 画像の検証・EXIF などのメタデータの削除は投稿画像（F04 5章）と同じ仕組みを使う。
- 新しい画像を S3 に保存 → DB の `avatar_key` を更新 → **コミットが成功してから**古い画像を削除する。DB の更新に失敗したら、先に保存した新しい画像を削除する（古いアイコンは壊れない）。
- 画面では保存ボタンを押したときに、アイコン（A53・A54）→ 表示名・自己紹介（A52）の順に送る。アイコンでエラーになったら A52 は送らない。
- 「削除」（A54）は未設定のときに呼んでも 204（冪等）。
- 件数：
  - `postCount`：削除済みを除いた投稿数
  - `followingCount`：フォローしている人数
  - `followerCount`：フォロワーの人数
- フォロー数・フォロワー数を押すと、フォロー中一覧（S07）／フォロワー一覧（S08）へ移る（F10）。
- 画面右上のボタン：自分なら「プロフィールを編集」、他人なら「フォローする／フォロー中」（F10）。相手が自分をフォローしていれば「フォローされています」と表示（F11）。
- 投稿一覧はタイムライン（F06）と同じ表示・同じページング（新しい順、20件ずつ）。

## 6. 処理フロー
```mermaid
sequenceDiagram
  actor U as ユーザ
  participant F as フロント
  participant B as API
  participant S as S3
  participant D as DB
  U->>F: /users/hanako を開く
  F->>B: GET /users/hanako
  F->>B: GET /users/hanako/posts
  B-->>F: プロフィール・投稿一覧
  F-->>U: 表示
  Note over U,D: 自分のプロフィールを編集
  U->>F: アイコンを選び「保存」
  F->>B: PUT /users/me/avatar（multipart）
  B->>S: 新しい画像を PutObject
  B->>D: UPDATE users SET avatar_key
  B->>S: 古い画像を DeleteObject
  F->>B: PATCH /users/me（displayName, bio）
  B->>D: UPDATE users
  B-->>F: 200（更新後のプロフィール）
```

## 7. API
### `GET /api/v1/users/{username}`（認証必要）
レスポンス（200）：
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

### `GET /api/v1/users/{username}/posts?cursor=&limit=20`（認証必要）
レスポンスはタイムライン（F06）と同じ形（`items`, `nextCursor`）。

### `PATCH /api/v1/users/me`（認証必要）
リクエスト：
```json
{ "displayName": "はなこ🌸", "bio": "Java と React を勉強中です" }
```
レスポンス（200）：更新後のプロフィール（`GET /users/{username}` と同じ形）

### `PUT /api/v1/users/me/avatar`（認証必要、multipart）
| パート名 | 型 | 内容 |
|---|---|---|
| avatar | file | アイコン画像 |

レスポンス（200）：`{ "avatarUrl": "https://cdn.example.com/avatars/2/b7.png" }`

### `DELETE /api/v1/users/me/avatar`（認証必要）
アイコンを既定に戻す。レスポンス：204

## 8. 使用テーブル
| テーブル | 操作 | 備考 |
|---|---|---|
| users | SELECT, UPDATE | display_name, bio, avatar_key |
| posts, follows | SELECT | 件数・投稿一覧 |

## 9. エラーケース
| ケース | HTTP | エラーコード | 画面での表示 |
|---|---|---|---|
| ユーザが存在しない | 404 | `USER_NOT_FOUND` | 404 画面（S10） |
| 入力が不正 | 400 | `VALIDATION_ERROR` | 項目ごとに表示 |
| アイコンの形式・サイズが不正 | 400 / 413 | `UNSUPPORTED_IMAGE_TYPE` / `IMAGE_TOO_LARGE` | 選択時に表示 |

## 10. 受け入れ条件
- **Given** 投稿3件（うち1件削除済み） **When** プロフィールを開く **Then** 投稿数 2 と、2件の投稿が表示される
- **Given** 自分のプロフィール **When** 表示名・自己紹介・アイコンを変えて保存 **Then** プロフィールとタイムラインの自分の投稿に新しい表示名・アイコンが反映される
- **Given** 他人のプロフィール **When** 表示 **Then** 編集ボタンではなくフォローボタンが表示される
- **Given** 存在しない username **When** `/users/nobody` を開く **Then** 404 画面が表示される

## 11. 将来拡張・メモ
- 実装の段階：M5 では先に表示・編集（表示名・自己紹介）・投稿一覧を作り（Issue #15）、アイコンの変更（A53・A54）は画像保存の仕組み（S3 互換ストレージ）と一緒に作った（Issue #19）。
- フォロー数・フォロワー数・`isFollowing`・`isFollowedBy` は M6（Issue #17）で実際の値にした。4 つまとめて 1 本の SQL で取得する。それまでは 0 / false を返していた。
- ヘッダ画像、Webサイト・GitHub へのリンク欄、「いいね」タブ（いいねした投稿の一覧）、退会機能。
