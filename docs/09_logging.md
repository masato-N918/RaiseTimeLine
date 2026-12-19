# ログ設計

バックエンド（Spring Boot）のアプリケーションログの方針です。Datadog などの外部サービスは使わず、**標準出力に出したログを、ローカルではコンソール、AWS では CloudWatch Logs で見る**前提にします（NFR-22）。

フロントエンドはログをサーバへ送りません（9章の「将来の拡張」を参照）。

## 1. 目的

| 目的 | ログから分かるようにすること |
|---|---|
| 障害調査 | いつ・誰の・どのリクエストで・何が起きたか。エラーのログと、そのリクエストのアクセスログを結び付けられる |
| セキュリティ監視 | ログイン失敗が続いていないか、リフレッシュトークンが盗まれて使い回されていないか |
| 性能の確認 | どの API が遅いか（処理時間）（NFR-11・NFR-13） |

## 2. 出力先

- **標準出力だけに出す。** アプリからファイルには書かない（ローテーションや削除をアプリが気にしなくてよい。[The Twelve-Factor App](https://12factor.net/ja/logs) の考え方）。
- ローカル：`./gradlew bootRun` や IDE のコンソールに出る。
- AWS（本番）：EC2 上の Docker のログドライバ `awslogs` で CloudWatch Logs に送る。

| 項目 | 値 |
|---|---|
| ロググループ | `/raisetimeline/backend` |
| 保持期間 | 30日（過ぎたものは自動で消える。消さないと料金がかかり続ける） |

## 3. 形式

**local・本番とも、1行1件の JSON（構造化ログ）で出します。** 環境で形式を変えないので、ローカルで確かめた項目名がそのまま CloudWatch Logs Insights の検索で使えます。

- Spring Boot 標準の構造化ログを使い、形式は ECS（Elastic Common Schema）にする（`logging.structured.format.console: ecs`）。ライブラリの追加はいらない。
- **時刻は日本時間（JST）で、`+09:00` のオフセットを付けた ISO-8601** にする（例：`2026-12-19T10:00:00.123+09:00`）。オフセットが付いているので、ツールに読み込んでも UTC と取り違えない。ECS の既定は UTC（末尾が `Z`）なので、アプリで書き換える。サーバやコンテナのタイムゾーン設定には左右されない。
- 例外はスタックトレースも同じ1件の JSON に入る（行ごとに別のログに分かれない）。

出力例（読みやすいよう改行している。実際は1行）：

```json
{
  "@timestamp": "2026-12-19T10:00:00.123+09:00",
  "log": { "level": "INFO", "logger": "com.example.raisetimeline.common.logging.RequestLoggingFilter" },
  "process": { "pid": 12345, "thread": { "name": "http-nio-8080-exec-1" } },
  "service": { "name": "raisetimeline" },
  "message": "GET /api/v1/timeline 200 35ms",
  "requestId": "4f1c2b7e-...",
  "userId": "42",
  "event": "http.access",
  "method": "GET",
  "path": "/api/v1/timeline",
  "status": 200,
  "durationMs": 35,
  "ecs": { "version": "8.11" }
}
```

ローカルで読みやすくしたいときは `jq` で整形する：

```bash
./gradlew bootRun | jq -R 'fromjson? // .'          # JSON は整形し、JSON でない行（Gradle の出力）はそのまま
./gradlew bootRun | jq -R -r 'fromjson? | "\(.["@timestamp"]) \(.log.level) \(.message)"'   # 時刻・レベル・メッセージだけ
```

## 4. ログレベルの使い分け

| レベル | 使うとき | 例 |
|---|---|---|
| ERROR | 人が対応する必要がある。利用者にエラーが返った（5xx） | 想定外の例外、S3 への保存失敗 |
| WARN | 異常だが処理は続けられる。続くようなら調べる | ログイン失敗、リフレッシュトークンの再利用検知、S3 の削除失敗 |
| INFO | 普段の動きの記録 | アクセスログ、登録・ログイン・ログアウト、起動 |
| DEBUG | 開発中の調査用。本番では出さない | 読めなかった画像の詳細 |

- 4xx（入力エラー・401・403・404 など）は利用者側の問題なので、個別のログは出さず、アクセスログの `status` で分かるようにする。
- ログを出したうえで例外をそのまま投げ直すこと（同じエラーが二重に出る）はしない。例外のログは、最後に受け止める場所（`GlobalExceptionHandler` など）で1回だけ出す。

## 5. 共通項目

すべてのログに次の項目を付けます（SLF4J の MDC を使う）。

| 項目 | 内容 |
|---|---|
| `requestId` | リクエストごとの ID。リクエストヘッダ `X-Request-Id` があればそれを使い（英数字・`-`・`_` で 64 文字以内のときだけ）、なければ UUID を作る。レスポンスヘッダ `X-Request-Id` でも返すので、利用者から問い合わせがあったときにログと照合できる |
| `userId` | 認証済みのリクエストならユーザ ID。未認証なら付けない |

- 受け取った `X-Request-Id` の形式を確かめるのは、改行などを入れてにせのログ行を作られる（ログインジェクション）のを防ぐため。
- リクエストの処理が終わったら MDC を消す（スレッドが使い回されるので、消さないと別のリクエストに ID が残る）。

## 6. 出すログ（イベント一覧）

イベントのログには、検索しやすいよう `event` 項目を付けます。

| event | レベル | いつ | 項目 | 出す場所 |
|---|---|---|---|---|
| `http.access` | INFO | リクエストの処理が終わったとき（`/actuator/health` は除く） | `method`, `path`（クエリ文字列は含めない）, `status`, `durationMs` | `RequestLoggingFilter` |
| `auth.register` | INFO | ユーザ登録に成功した | `userId` | `AuthService` |
| `auth.login.success` | INFO | ログインに成功した | `userId` | `AuthService` |
| `auth.login.failure` | WARN | ログインに失敗した（メールアドレスかパスワードが違う） | なし（メールアドレスは出さない。いつ・何回起きたかと `requestId` で追う） | `AuthService` |
| `auth.logout` | INFO | ログアウトした | なし | `AuthService` |
| `auth.refresh.reuse` | WARN | 失効済みのリフレッシュトークンが使われ、同じ family を全部失効した（盗用の疑い） | `userId` | `RefreshTokenService` |
| `storage.put.failure` | ERROR | S3 への保存に失敗した | `key`（S3 のキー） | `S3ImageStorage` |
| `storage.delete.failure` | WARN | S3 からの削除に失敗した（DB は消えているので処理は続ける） | `key` | `S3ImageStorage` |
| （なし） | ERROR | 想定外の例外（500 を返す） | スタックトレース | `GlobalExceptionHandler` |

- 401・403 は `http.access` の `status` で分かるので、個別には出さない。
- 投稿・いいね・コメント・フォローなどの通常の操作は、`http.access` のメソッド・パス・`userId` で追えるので、個別には出さない。

## 7. 出してはいけないもの

次の値は、**どのレベルでも**ログに出しません（NFR-01）。例外のメッセージやオブジェクトの `toString()` 経由で出てしまわないかも気を付けます。

| 出さないもの | 理由 |
|---|---|
| パスワード（平文・ハッシュとも） | 漏れたら即座に不正ログインされる |
| アクセストークン（JWT）・リフレッシュトークン | 漏れたらその人になりすませる |
| `Authorization` ヘッダ・`Cookie` ヘッダ | 上記のトークンが入っている |
| メールアドレス | 個人情報。ユーザは `userId` で識別する |
| 投稿・コメントの本文、プロフィールの自己紹介 | 利用者の書いた内容。調査には ID で足りる |
| クエリ文字列（ユーザ検索の語など） | 検索語は個人の関心を表す。アクセスログの `path` にも含めない |
| S3 の署名付き URL | 有効期限内は誰でも画像を見られてしまう |
| DB の接続情報・JWT の秘密鍵などの設定値 | 秘密情報（NFR-08） |

- ユーザの識別には `userId`、データの識別には投稿 ID・S3 のキーなどの ID を使う。
- 自動テストで、ログイン失敗時にパスワードとメールアドレスがログに出ないことを確かめる。

## 8. 環境ごとの設定

| 環境 | 形式 | レベル | 設定ファイル |
|---|---|---|---|
| local | JSON（ECS） | アプリ（`com.example.raisetimeline`）は DEBUG、それ以外は INFO | `application-local.yml` |
| 本番（プロファイルなし） | JSON（ECS） | INFO | `application.yml` |
| テスト | JSON（ECS） | 既定（INFO）。ログの内容を確かめるテストは `OutputCaptureExtension` で出力を取り込む | `application.yml` |

- SQL のログ（`org.hibernate.SQL`）は普段は出さない。N+1 を調べるときだけ local で一時的に DEBUG にする（[開発計画](08_dev_plan.md) 1章）。

## 9. 将来の拡張（今はやらない）

| 内容 | やること |
|---|---|
| アラーム | CloudWatch Logs のメトリクスフィルタで ERROR の件数・`auth.login.failure` の件数を数え、急に増えたらアラームを出す |
| フロントのエラー収集 | 画面で起きた例外をサーバ（またはエラー収集サービス）に送る |
| エラーレスポンスへの requestId | エラーの JSON にも `requestId` を入れ、画面に表示できるようにする（今はレスポンスヘッダだけ） |
| ALB・CloudFront のアクセスログ | S3 に保存する（アプリに届く前に弾かれたリクエストも追える） |
