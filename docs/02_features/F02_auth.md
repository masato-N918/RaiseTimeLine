# F02 ログイン／ログアウト

| 項目 | 内容 |
|---|---|
| 機能ID | F02 |
| 優先度 | MVP |
| 関連要件 | BR-01, NFR-01, NFR-02, NFR-08 |
| 関連機能 | F01 |

## 1. 概要
メールアドレスとパスワードでログインする。認証には短命の JWT（アクセストークン、15分）を使い、以降の API リクエストでは `Authorization: Bearer <token>` ヘッダで本人を確認する。アクセストークンが切れたら、HttpOnly Cookie に入ったリフレッシュトークン（14日）で再発行する。ログアウトするとリフレッシュトークンをサーバで失効させ、ログイン画面に戻る。

## 2. ユーザーストーリー
- 登録済みのユーザとして、ログインしたい。なぜなら自分のアカウントで投稿したいから。
- ログイン中のユーザとして、ブラウザを開き直してもログインしたままでいたい。なぜなら毎回入力するのは面倒だから。
- 共用PCを使うユーザとして、ログアウトしたい。なぜなら他人に使われたくないから。

## 3. 対象画面
| 画面ID | 画面名 | この機能での役割 |
|---|---|---|
| S01 | ログイン | 入力フォーム |
| 全画面 | ヘッダ／サイドメニュー | ログアウトボタン、ログイン中ユーザの表示 |

## 4. 入力項目とバリデーション
| 項目 | 必須 | 型 | ルール | エラーメッセージ |
|---|---|---|---|---|
| email | ○ | 文字列 | メール形式 | 「メールアドレスを入力してください」 |
| password | ○ | 文字列 | 空でない | 「パスワードを入力してください」 |

## 5. 業務ルール
- 認証に失敗したときは、メールとパスワードのどちらが違うかを伝えない（「メールアドレスまたはパスワードが違います」）。
- アクセストークン（JWT）の有効期限は 15 分。期限が切れたら API は 401 を返す。フロントは `POST /auth/refresh` で再発行し、それも 401 ならログイン画面に移る。
- リフレッシュトークンの有効期限は 14 日。登録・ログイン時に発行し、`refresh_token` Cookie（`HttpOnly`・`Secure`・`SameSite=Strict`・`Path=/api/v1/auth`）で渡す。レスポンス本文には入れない。
  - `Secure` は https でしか送られないため、http で動かすローカル（`local` プロファイル）だけ外す。
- リフレッシュトークンは推測できない乱数（256 ビット）。DB には SHA-256 のハッシュだけを保存する（DB が漏れてもトークンとして使えない）。
- **ローテーション**：再発行のたびにリフレッシュトークンも新しくし、使ったものは失効させる。
- **再利用検知**：失効済みのリフレッシュトークンが送られたら、盗まれて使い回された可能性があるとみなし、同じ family（同じログインから続くトークン）をすべて失効させる。別の端末でのログイン（別 family）には影響しない。
- 同じトークンで再発行が同時に来ても二重に発行しないよう、行ロック（`SELECT ... FOR UPDATE`）をかけて処理する。
- JWT には `sub`（ユーザの内部ID）、`iat`、`exp` のみを入れ、個人情報は入れない。署名は HS256、秘密鍵は環境変数で渡す（NFR-08）。
- ログアウトでは、サーバがリフレッシュトークンを失効させて Cookie を消し、フロントはメモリ上のアクセストークンを破棄する。アクセストークン自体は期限（最大15分）まで有効だが、フロントが持たないので使われない。ログアウトは何度呼んでも 204（冪等）。
- 未ログインで認証が必要な画面を開いたら、ログイン画面に移し、ログイン後に元の画面へ戻す（ログイン画面から新規登録画面へ移っても引き継ぐ）。
- ログイン中にログイン・新規登録画面を開いたら、タイムラインへ移す。

### フロントエンドでの扱い（`frontend/src/api/client.ts`、`features/auth/`）
- 画面を開いたら `POST /auth/refresh` を呼び、成功すればログイン状態を復元する（失敗したら未ログイン）。確認が終わるまでは読み込み中の表示にする。
- 認証が必要な API が 401 を返したら、`/auth/refresh` で再発行して 1 回だけやり直す。再発行も 401 ならログイン画面へ移す。
- 同じリフレッシュトークンを 2 回送ると再利用検知でログインごと失効するため、再発行は同時に 1 回だけにまとめる。複数のタブも Web Locks API（`navigator.locks`）で順番に実行し、後のタブは前のタブが受け取った新しい Cookie を送る。
- ログアウトは通信に失敗しても、手元のアクセストークンとキャッシュ（TanStack Query）を捨ててログイン画面へ移る。
- 連続してログインに失敗した場合の制限（例：5回失敗で15分ロック）は将来拡張とする。

### 認証方式の比較（学習メモ）
| 方式 | 長所 | 短所 | 今回 |
|---|---|---|---|
| JWT（Bearer ヘッダ）のみ | サーバが状態を持たないので サーバの台数を増やしやすい。SPA と相性がよい | 発行済みトークンを途中で無効にしにくい。保存場所によっては XSS で盗まれる | 当初案 |
| 短命 JWT＋リフレッシュトークン（HttpOnly Cookie） | API の認証はステートレスのまま。リフレッシュトークンは JS から読めず、サーバで失効できる | 仕組みが少し複雑。リフレッシュトークンを DB に持つ | **採用** |
| セッション＋Cookie | サーバ側ですぐ無効にできる。HttpOnly Cookie で XSS に強い | サーバ間でセッションを共有する仕組み（Redis など）が必要。CSRF 対策が必要 | 比較用 |

- トークンの保存先：アクセストークンはフロントのメモリ（変数）だけに持ち、`localStorage` には保存しない。リフレッシュトークンは HttpOnly Cookie なので JavaScript から読めない。XSS で盗まれても被害を短時間に抑えられる。XSS 対策（NFR-04）は引き続き必ず行う。
- CSRF：リフレッシュトークンの Cookie は `SameSite=Strict` で、他サイトからのリクエストには付かない。また `Path=/api/v1/auth` に絞り、ほかの API には送らない。ほかの API は Cookie ではなく Bearer ヘッダで認証するので CSRF の影響を受けない。

## 6. 処理フロー
```mermaid
sequenceDiagram
  actor U as ユーザ
  participant F as フロント
  participant B as API
  participant D as DB
  U->>F: メール・パスワード入力
  F->>B: POST /auth/login
  B->>D: email でユーザ取得
  B->>B: BCrypt でパスワード照合
  alt 一致しない
    B-->>F: 401 INVALID_CREDENTIALS
    F-->>U: エラー表示
  else 一致
    B->>B: JWT 発行
    B->>D: リフレッシュトークン（ハッシュ）を保存
    B-->>F: 200（accessToken, user）＋ Set-Cookie: refresh_token
    F->>F: アクセストークンをメモリに保持
    F-->>U: タイムラインへ
  end
  Note over F,B: 以降のリクエスト
  F->>B: GET /timeline（Authorization: Bearer ...）
  B->>B: 署名・期限を検証
  B-->>F: 200 / 401
  Note over F,B: アクセストークンが切れた・画面を開き直した
  F->>B: POST /auth/refresh（Cookie: refresh_token）
  B->>D: ハッシュでトークン取得（行ロック）
  alt 有効
    B->>D: 古いトークンを失効、同じ family で新しいトークンを保存
    B-->>F: 200（accessToken, user）＋ Set-Cookie: 新しい refresh_token
  else 失効済み（再利用）
    B->>D: 同じ family を全部失効
    B-->>F: 401 ＋ Cookie 削除
  else 不明・期限切れ
    B-->>F: 401 ＋ Cookie 削除
    F-->>U: ログイン画面へ
  end
```

## 7. API
### `POST /api/v1/auth/login`（認証不要）
リクエスト：
```json
{ "email": "taro@example.com", "password": "passw0rd123" }
```
レスポンス（200）：
```json
{
  "accessToken": "eyJhbGciOi...",
  "expiresIn": 900,
  "user": { "username": "taro_dev", "displayName": "たろう", "avatarUrl": null }
}
```
レスポンスヘッダ：
```
Set-Cookie: refresh_token=<トークン>; Path=/api/v1/auth; Max-Age=1209600; Secure; HttpOnly; SameSite=Strict
```

### `POST /api/v1/auth/refresh`（認証不要。Cookie で本人確認）
リクエスト本文なし。`refresh_token` Cookie を送る（ブラウザが自動で付ける。フロントは `credentials: "include"` を指定する）。
レスポンス（200）：ログインと同じ本文と、新しい `refresh_token` の Set-Cookie。
失敗（401 `UNAUTHORIZED`）：Cookie がない・不明・期限切れ・失効済み。`refresh_token` を消す Set-Cookie（`Max-Age=0`）も返す。

### `POST /api/v1/auth/logout`（認証不要。Cookie で対象を特定）
リクエスト本文なし。`refresh_token` を失効させ、Cookie を消す。Cookie がなくても、失効済みでも 204 を返す。
レスポンス：204 No Content ＋ `refresh_token` を消す Set-Cookie。

### `GET /api/v1/auth/me`（認証必要）
アクセストークンが有効か確認し、ログイン中のユーザ情報を得る（画面を開き直したときは、先に `/auth/refresh` でアクセストークンを得る）。
レスポンス（200）：
```json
{ "username": "taro_dev", "displayName": "たろう", "avatarUrl": "https://cdn.example.com/avatars/1/xxx.png" }
```

## 8. 使用テーブル
| テーブル | 操作 | 備考 |
|---|---|---|
| users | SELECT | email で検索 |
| refresh_tokens | SELECT, INSERT, UPDATE | 発行・ローテーション・失効 |

## 9. エラーケース
| ケース | HTTP | エラーコード | 画面での表示 |
|---|---|---|---|
| メールまたはパスワードが違う | 401 | `INVALID_CREDENTIALS` | 「メールアドレスまたはパスワードが違います」 |
| アクセストークンなし・不正・期限切れ | 401 | `UNAUTHORIZED` | `/auth/refresh` で再発行して再試行 |
| リフレッシュトークンなし・不明・期限切れ・失効済み | 401 | `UNAUTHORIZED` | ログイン画面へ移動 |

## 10. 受け入れ条件
- **Given** 登録済みユーザ **When** 正しいメールとパスワードでログイン **Then** タイムラインが表示される
- **Given** ログイン済み **When** ブラウザを閉じて開き直す（14日以内） **Then** ログインしたままである
- **Given** ログイン済み **When** アクセストークンが切れた後に API を呼ぶ **Then** 自動で再発行され、操作を続けられる
- **Given** ログイン済み **When** ログアウト **Then** ログイン画面に移り、戻るボタンでもタイムラインは見られない
- **Given** 期限切れのアクセストークン **When** API を呼ぶ **Then** 401 が返る
- **Given** 期限切れ・失効済みのリフレッシュトークン **When** `/auth/refresh` を呼ぶ **Then** 401 が返り、Cookie が消され、ログイン画面に移る
- **Given** 一度使ったリフレッシュトークン **When** もう一度 `/auth/refresh` を呼ぶ **Then** 401 が返り、同じログインから続く最新のトークンも使えなくなる
- **Given** ログイン済み **When** ログアウト **Then** そのリフレッシュトークンでは再発行できない

## 11. 将来拡張・メモ
- ログイン失敗回数の制限、パスワード再設定。
- 期限切れ・失効済みの `refresh_tokens` 行を定期的に削除するバッチ。
- 「すべての端末からログアウト」（ユーザの全 family を失効）。
