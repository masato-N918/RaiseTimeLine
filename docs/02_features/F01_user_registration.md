# F01 ユーザ登録

| 項目 | 内容 |
|---|---|
| 機能ID | F01 |
| 優先度 | MVP |
| 関連要件 | BR-01, NFR-01, NFR-42 |
| 関連機能 | F02（登録後に自動ログイン） |

## 1. 概要
ユーザID・表示名・メールアドレス・パスワードを入力してアカウントを作成する。登録が終わるとそのままログイン状態になり、タイムラインへ移る。

## 2. ユーザーストーリー
- 初めて使う人として、アカウントを作りたい。なぜなら投稿やいいねをしたいから。
- 登録する人として、使いたいユーザIDがすでに使われているか知りたい。なぜなら別のIDを考える必要があるから。

## 3. 対象画面
| 画面ID | 画面名 | この機能での役割 |
|---|---|---|
| S02 | 新規登録 | 入力フォーム |
| S01 | ログイン | 「アカウントを作成」リンクで S02 へ |

## 4. 入力項目とバリデーション
| 項目 | 必須 | 型 | ルール | エラーメッセージ |
|---|---|---|---|---|
| username（ユーザID） | ○ | 文字列 | 3〜15文字、半角英数字と `_` のみ（`^[A-Za-z0-9_]{3,15}$`）。大文字小文字を区別せず一意 | 「ユーザIDは3〜15文字の半角英数字と_で入力してください」「このユーザIDはすでに使われています」 |
| displayName（表示名） | ○ | 文字列 | 1〜50文字。前後の空白は取り除く | 「表示名は1〜50文字で入力してください」 |
| email | ○ | 文字列 | メール形式、255文字以内。大文字小文字を区別せず一意 | 「メールアドレスの形式が正しくありません」「メールアドレスは255文字以内で入力してください」「このメールアドレスはすでに登録されています」 |
| password | ○ | 文字列 | 8文字以上、かつ UTF-8 で72バイト以内（BCrypt は72バイトを超えた部分を無視するため。半角なら72文字、全角は1文字3バイト）。英字と数字をそれぞれ1文字以上含む | 「パスワードは8文字以上で、英字と数字を含めてください」／72バイト超：「パスワードは72バイト（半角72文字）以内で入力してください」 |
| passwordConfirm | ○ | 文字列 | password と一致（フロントのみで確認） | 「パスワードが一致しません」 |

## 5. 業務ルール
- username は登録後に変更できない（プロフィールURL `/users/{username}` に使うため）。
- username・email は保存時に小文字にそろえ、一意制約で重複を防ぐ（同時登録にも対応）。
- 予約語は username に使えない（大文字小文字を区別しない。エラーは 400 `VALIDATION_ERROR`、メッセージ「このユーザIDは使用できません」）。一覧：`admin`, `administrator`, `api`, `auth`, `explore`, `help`, `home`, `login`, `logout`, `me`, `notifications`, `posts`, `register`, `root`, `search`, `settings`, `signup`, `support`, `system`, `timeline`, `users`（実装：`NotReservedUsernameValidator`）。
- パスワードは BCrypt でハッシュ化して保存する（NFR-01）。
- 登録に成功したら JWT を発行して返す（F02 と同じ形式）。

## 6. 処理フロー
```mermaid
sequenceDiagram
  actor U as ユーザ
  participant F as フロント
  participant B as API
  participant D as DB
  U->>F: フォーム入力・送信
  F->>F: 入力チェック
  F->>B: POST /auth/register
  B->>B: Bean Validation
  B->>D: username / email の重複確認
  alt 重複あり
    B-->>F: 409 Conflict
    F-->>U: 項目の下にエラー表示
  else 重複なし
    B->>B: パスワードを BCrypt でハッシュ化
    B->>D: INSERT users
    B->>B: JWT 発行
    B->>D: INSERT refresh_tokens
    B-->>F: 201 Created（accessToken, user）＋ Set-Cookie: refresh_token
    F->>F: アクセストークンをメモリに保持
    F-->>U: タイムラインへ移動
  end
```

## 7. API
### `POST /api/v1/auth/register`（認証不要）
リクエスト：
```json
{
  "username": "taro_dev",
  "displayName": "たろう",
  "email": "taro@example.com",
  "password": "passw0rd123"
}
```
レスポンス（201）：
```json
{
  "accessToken": "eyJhbGciOi...",
  "expiresIn": 900,
  "user": {
    "username": "taro_dev",
    "displayName": "たろう",
    "avatarUrl": null
  }
}
```
登録後はそのままログイン状態になる。ログインと同じく、リフレッシュトークンを `refresh_token` Cookie（HttpOnly）で返す（詳細は [F02](F02_auth.md)）。

## 8. 使用テーブル
| テーブル | 操作 | 備考 |
|---|---|---|
| users | SELECT, INSERT | username・email の一意制約 |
| refresh_tokens | INSERT | リフレッシュトークンの発行（[F02](F02_auth.md)） |

## 9. エラーケース
| ケース | HTTP | エラーコード | 画面での表示 |
|---|---|---|---|
| 入力形式の誤り | 400 | `VALIDATION_ERROR` | 項目ごとにメッセージ |
| username が重複 | 409 | `USERNAME_TAKEN` | username 欄の下に表示 |
| email が重複 | 409 | `EMAIL_TAKEN` | email 欄の下に表示 |
| ログイン中に登録画面を開いた | — | — | タイムラインへ移動 |

## 10. 受け入れ条件
- **Given** 未使用の username と email **When** 正しい内容で登録 **Then** アカウントが作られ、ログイン状態でタイムラインが表示される
- **Given** `Taro_Dev` が登録済み **When** `taro_dev` で登録 **Then** 「このユーザIDはすでに使われています」と表示される
- **Given** 登録完了 **When** DB を確認 **Then** パスワードは平文ではなくハッシュで保存されている
- **Given** パスワードが7文字 **When** 送信 **Then** 登録されず、エラーが表示される

## 11. 将来拡張・メモ
- メールアドレス認証、利用規約への同意チェック。
- username の使用可否を入力中に確認する API（`GET /auth/username-availability?username=`）。
