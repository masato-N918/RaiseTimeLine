# F10 フォロー／フォロワー

| 項目 | 内容 |
|---|---|
| 機能ID | F10 |
| 優先度 | MVP |
| 関連要件 | BR-03, BR-05 |
| 関連機能 | F06（フォロー中タイムライン）、F09、F11 |

## 1. 概要
他のユーザをフォロー／フォロー解除する。承認は不要で、ボタンを押すとすぐにフォローできる。フォローしたユーザの投稿は「フォロー中」タイムラインに表示される。ユーザごとにフォロー中一覧・フォロワー一覧を表示する。

## 2. ユーザーストーリー
- ログインユーザとして、気になる人をフォローしたい。なぜなら「フォロー中」タイムラインでその人の投稿を追いたいから。
- ログインユーザとして、誰が自分をフォローしているか知りたい。なぜならフォローを返したいから。
- ログインユーザとして、ある人がフォローしている人を知りたい。なぜなら同じ関心を持つ人を見つけたいから。

## 3. 対象画面
| 画面ID | 画面名 | この機能での役割 |
|---|---|---|
| S05 | プロフィール | フォローボタン、フォロー数・フォロワー数（押すと S07 / S08 へ） |
| S07 | フォロー中一覧（`/users/{username}/following`） | そのユーザがフォローしている人 |
| S08 | フォロワー一覧（`/users/{username}/followers`） | そのユーザをフォローしている人 |
| S09 | いいねしたユーザ一覧 | 各行のフォローボタン |

## 4. 入力項目とバリデーション
入力項目なし（パスの `username` のみ）。

## 5. 業務ルール
- 全アカウント公開。フォローに承認は不要。
- 自分自身はフォローできない（API は 400、DB でも CHECK 制約で防ぐ）。
- 同じ相手を二重にフォローできない（主キー `(follower_id, followee_id)`）。
- API は冪等にする：フォロー済みの相手に `PUT` しても成功、フォローしていない相手に `DELETE` しても成功。
- フォローボタンの表示：

  | 状態 | ボタン | 備考 |
  |---|---|---|
  | 未フォロー | 「フォローする」（塗りつぶし） | 相手が自分をフォロー中なら「フォローバック」と表示 |
  | フォロー中 | 「フォロー中」（枠線） | マウスを乗せると「フォロー解除」（赤）に変わる |
  | 自分 | 表示しない | プロフィールでは「プロフィールを編集」 |

- 相手が自分をフォローしているとき、ユーザ名の横に「フォローされています」ラベルを表示する（`isFollowedBy`）。
- フォロー解除は確認ダイアログなしで即時実行する（再度フォローすれば戻せるため）。
- ボタンは楽観的更新（押した直後に表示とフォロワー数を切り替え、失敗したら戻す）。
- フォロー中一覧・フォロワー一覧は、フォローした日時の新しい順に20件ずつ表示する。各行：アイコン・表示名・`@username`・自己紹介（1行で省略）・「フォローされています」ラベル・フォローボタン。
- 一覧の各行を押すと、そのユーザのプロフィールへ移る（F11）。
- フォロー／フォロワーの一覧は、ログインユーザなら誰でも見られる。
- フォローしたことの通知は行わない（将来拡張）。

## 6. 処理フロー
```mermaid
sequenceDiagram
  actor U as ユーザ
  participant F as フロント
  participant B as API
  participant D as DB
  U->>F: 「フォローする」
  F->>F: すぐに「フォロー中」・フォロワー数+1
  F->>B: PUT /users/hanako/follow
  B->>D: username から相手のIDを取得
  alt 相手がいない
    B-->>F: 404
  else 自分自身
    B-->>F: 400
  else
    B->>D: INSERT INTO follows ... ON CONFLICT DO NOTHING
    B-->>F: 200（isFollowing=true, followerCount）
  end
  F->>F: 失敗時は表示を戻す
```

## 7. API
### `PUT /api/v1/users/{username}/follow`（認証必要）
フォローする。レスポンス（200）：
```json
{ "username": "hanako", "isFollowing": true, "isFollowedBy": true, "followerCount": 9 }
```

### `DELETE /api/v1/users/{username}/follow`（認証必要）
フォローを解除する。レスポンス（200）：
```json
{ "username": "hanako", "isFollowing": false, "isFollowedBy": true, "followerCount": 8 }
```

### `GET /api/v1/users/{username}/following?cursor=&limit=20`（認証必要）
### `GET /api/v1/users/{username}/followers?cursor=&limit=20`（認証必要）
レスポンス（200）：ユーザ一覧オブジェクト（F07 のいいねしたユーザ一覧と共通）
```json
{
  "items": [
    {
      "username": "jiro",
      "displayName": "じろう",
      "avatarUrl": null,
      "bio": "Spring Boot 好き",
      "isMe": false,
      "isFollowing": true,
      "isFollowedBy": false
    }
  ],
  "nextCursor": "eyJjcmVhdGVkQXQiOi4uLn0"
}
```
- `isFollowing` / `isFollowedBy` は「ログイン中のユーザから見た」関係を表す（一覧の持ち主から見た関係ではない）。

## 8. 使用テーブル
| テーブル | 操作 | 備考 |
|---|---|---|
| follows | INSERT, DELETE, SELECT | 主キー `(follower_id, followee_id)`、インデックス `(followee_id, created_at DESC)`、`(follower_id, created_at DESC)` |
| users | SELECT | username → id の変換、一覧の表示情報 |

## 9. エラーケース
| ケース | HTTP | エラーコード | 画面での表示 |
|---|---|---|---|
| 相手のユーザが存在しない | 404 | `USER_NOT_FOUND` | 表示を戻す |
| 自分自身をフォロー | 400 | `CANNOT_FOLLOW_SELF` | （ボタンを出さないので通常は起きない） |
| 通信エラー | — | — | 表示を戻し「フォローできませんでした」 |

## 10. 受け入れ条件
- **Given** はなこさんを未フォロー **When** プロフィールで「フォローする」 **Then** ボタンが「フォロー中」になり、はなこさんのフォロワー数が1増え、「フォロー中」タイムラインにはなこさんの投稿が出る
- **Given** フォロー中 **When** 「フォロー解除」 **Then** 「フォロー中」タイムラインからはなこさんの投稿が消える
- **Given** はなこさんが自分をフォロー中 **When** はなこさんのプロフィールを開く **Then** 「フォローされています」と「フォローバック」ボタンが表示される
- **Given** 自分のIDで `PUT /users/{自分}/follow` を呼ぶ **Then** 400 が返る
- **Given** はなこさんのフォロワー一覧 **When** 表示 **Then** 各行に「自分から見た」フォローボタンが表示され、自分の行にはボタンがない

## 11. 将来拡張・メモ
- フォローされたことの通知、おすすめユーザの表示、ブロック・ミュート、鍵アカウント（承認制フォロー）。
