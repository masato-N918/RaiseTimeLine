# F12 ユーザ検索

| 項目 | 内容 |
|---|---|
| 機能ID | F12 |
| 優先度 | MVP |
| 関連要件 | BR-05, NFR-13 |
| 関連機能 | F09（プロフィール）、F10（フォロー）、F11（ユーザ探索） |

## 1. 概要
キーワードを入力して、ユーザID（`username`）と表示名（`displayName`）の**部分一致**でユーザを検索する。結果の行からプロフィールへ移動でき、その場でフォローもできる。投稿本文の検索は対象外。

## 2. ユーザーストーリー
- ログインユーザとして、知り合いのユーザIDや名前で検索したい。なぜならタイムラインに投稿が流れてこなくても、すぐに見つけてフォローしたいから。
- 登録したばかりのユーザとして、名前の一部で人を探したい。なぜならまだ誰もフォローしておらず、「フォロー中」タイムラインが空だから。

## 3. 対象画面
| 画面ID | 画面名 | この機能での役割 |
|---|---|---|
| S11 | ユーザ検索（`/search?q=`） | 検索欄と検索結果の一覧 |
| 共通レイアウト | サイドメニュー／下部タブバー | 「検索」から S11 へ移動 |
| S03 | タイムライン | 「フォロー中」が空のときの案内に「ユーザを検索」リンク |

## 4. 入力項目とバリデーション
| 項目 | 必須 | 型 | ルール | エラーメッセージ |
|---|---|---|---|---|
| q（キーワード） | ○ | 文字列 | 前後の空白と先頭の `@` を取り除いて 1〜50文字（コードポイント単位） | 「検索キーワードを50文字以内で入力してください」 |
| cursor | × | 文字列 | 前回のレスポンスの `nextCursor` | |

- キーワードが空のときは API を呼ばず、画面に「ユーザIDや名前で検索できます」と案内する。

## 5. 業務ルール
- 検索対象は `username` と `display_name`。**大文字小文字を区別しない部分一致**とする。
- キーワードに含まれる `%` `_` `\` は、LIKE のワイルドカードとして扱わずに文字としてエスケープする。
- 並び順：①`username` の完全一致 → ②`username` の前方一致 → ③その他の部分一致。同じ順位の中では `username` の昇順。
- 20件ずつ返し、下までスクロールすると続きを読み込む（カーソル方式、NFR-10 と同じ形）。カーソルは最後の行の「順位（0〜2）と `username`」を Base64URL にしたもの（`username` は一意なので並び順が一意に決まる。実装：`UserSearchCursor`）。
- 自分も結果に含める（`isMe: true`、フォローボタンは出さない）。
- 各行は F10 の一覧と同じ表示にする（共通部品 `UserListItem`）：アイコン・表示名・`@username`・自己紹介（1行で省略）・「フォローされています」ラベル・フォローボタン。
- 行のアイコン・表示名を押すとプロフィール（S05）へ移り、フォローボタンを押すとその場でフォロー／解除できる（F10）。
- 入力中は 300ms 待ってから検索する（打つたびに API を呼ばない）。キーワードは URL の `?q=` に入れ、再読み込みや戻るで同じ結果を表示できるようにする。`?q=` は履歴を増やさないよう置き換える（プロフィールから戻ると検索結果に戻る）。
- フロントでも同じ規則（前後の空白・先頭の `@` を除く、50文字まで）で正規化し、空なら API を呼ばない。51文字以上は API を呼ばずに検索欄の下にエラーを出す。

## 6. 処理フロー
```mermaid
sequenceDiagram
  actor U as ユーザ
  participant F as フロント
  participant B as API
  participant D as DB
  U->>F: 検索欄に「hana」と入力
  F->>F: 300ms 待つ・URL を /search?q=hana に
  F->>B: GET /users?q=hana&limit=20
  B->>D: lower(username) / lower(display_name) を LIKE '%hana%' で検索（pg_trgm の GIN インデックス）
  B->>D: 結果ユーザの isFollowing / isFollowedBy をまとめて取得
  D-->>B: 結果
  B-->>F: { items: [...], nextCursor }
  F-->>U: ユーザ一覧（フォローボタン付き）
  U->>F: 「フォローする」
  F->>B: PUT /users/hanako/follow（F10）
```

## 7. API
### `GET /api/v1/users?q={キーワード}&cursor=&limit=20`
レスポンス（200）：
```json
{
  "items": [
    {
      "username": "hanako",
      "displayName": "はなこ",
      "avatarUrl": null,
      "bio": "Java と React を勉強中です",
      "isMe": false,
      "isFollowing": true,
      "isFollowedBy": true
    }
  ],
  "nextCursor": null
}
```
- `items` の各要素は [API設計](../05_api.md) の「ユーザ一覧オブジェクト」と同じ。
- 結果が0件のときは `items: []`（404 にはしない）。
- `isFollowing` / `isFollowedBy` は結果のユーザIDのリストでまとめて取得し、1行ごとに SQL を発行しない（NFR-12 と同じ考え方）。
- パスを `/users/search` にしないのは、`search` というユーザIDの `GET /users/{username}` とぶつかるため。

## 8. 使用テーブル
| テーブル | 操作 | 備考 |
|---|---|---|
| users | SELECT | `lower(username)`・`lower(display_name)` に pg_trgm の GIN インデックス |
| follows | SELECT | フォロー状態の取得（F10） |

```sql
-- :q はエスケープ済みのキーワード（実装は UserRepository。lower(:q) の代わりに、アプリで小文字にそろえた値を渡す）
SELECT u.*
FROM users u
WHERE lower(u.username) LIKE '%' || lower(:q) || '%' ESCAPE '\'
   OR lower(u.display_name) LIKE '%' || lower(:q) || '%' ESCAPE '\'
ORDER BY CASE
           WHEN lower(u.username) = lower(:q) THEN 0
           WHEN lower(u.username) LIKE lower(:q) || '%' ESCAPE '\' THEN 1
           ELSE 2
         END,
         u.username
LIMIT 21;
-- 2ページ目以降は WHERE に (CASE ... END, u.username) > (:rank, :username) を足す
```

- 完全一致（順位 0）の比較だけは、エスケープしていないキーワードと比べる。
- SQL は件数によらず 2 本（検索・フォロー関係のまとめ取得。テストで確認）。インデックスは V7 のマイグレーションで作る。

## 9. エラーケース
| ケース | HTTP | エラーコード | 画面での表示 |
|---|---|---|---|
| キーワードが空・51文字以上 | 400 | `VALIDATION_ERROR` | 空なら案内を表示（API を呼ばない）、長すぎる場合は検索欄の下にエラー |
| 一致するユーザがいない | 200 | — | 「"◯◯" に一致するユーザは見つかりませんでした」 |
| 未ログイン | 401 | `UNAUTHORIZED` | ログイン画面へ |

## 10. 受け入れ条件
- **Given** `hanako`（はなこ）が登録済み **When** 「hana」で検索 **Then** はなこさんが結果に出る
- **Given** 同上 **When** 「HANA」「@hanako」「はな」で検索 **Then** いずれもはなこさんが結果に出る
- **Given** `jiro` と `jiro_dev` が登録済み **When** 「jiro」で検索 **Then** `jiro` が先頭に出る
- **Given** 検索結果 **When** 行のアイコンか表示名を押す **Then** そのユーザのプロフィールが開く
- **Given** 検索結果に未フォローのユーザ **When** 「フォローする」 **Then** ボタンが「フォロー中」になり、「フォロー中」タイムラインにその人の投稿が出る
- **Given** 検索結果に自分 **When** 表示 **Then** 自分の行にはフォローボタンが出ない
- **Given** 「%」で検索 **When** 実行 **Then** 全ユーザではなく、`%` を含むユーザだけが出る（0件）
- **Given** 一致するユーザが21人以上 **When** 下までスクロール **Then** 続きの結果が読み込まれる
- **Given** `/search?q=hana` を開く **When** 表示 **Then** 「hana」の検索結果が出る

## 11. 将来拡張・メモ
- 投稿本文のキーワード検索（F90）。
- 検索結果の並び順にフォロワー数や「フォロー中の人にフォローされている」ことを加味する。
- 入力中の候補表示（サジェスト）。
- `pg_trgm` は Amazon RDS for PostgreSQL でも使える拡張。Flyway のマイグレーション（V7）で `CREATE EXTENSION IF NOT EXISTS pg_trgm;` を実行する。
- trigram は3文字単位の索引なので、2文字以下のキーワード（「はな」など）ではインデックスが効かず全件を走査する。想定規模（NFR-13）では問題ないが、ユーザが大きく増えたら見直す。
