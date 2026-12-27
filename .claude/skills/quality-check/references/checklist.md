# レビュー観点チェックリスト

SKILL.md の手順 3（コードレビュー）で使う、観点ごとの確認項目。
上から機械的に埋めるためのものではない。読んでいて気になった箇所について「この観点で見落としがないか」を確かめるために使う。
実際のチェックで見つかったパターンは、ここに追記していく（同じ形の問題が別の場所にないかも見るとよい）。

## 目次
1. 認証・認可（Spring Security / JWT）
2. バックエンド（Spring Boot / JPA）
3. データベース（PostgreSQL / Flyway）
4. 画像アップロード（S3）
5. フロントエンド（React / TypeScript / TanStack Query）
6. API の設計（フロントとバックの境界）
7. テスト・CI・開発環境
8. インフラ・デプロイ（AWS：CloudFront / ALB / ECS Fargate / RDS / S3）

---

## 1. 認証・認可（Spring Security / JWT）

**認証**
- `/auth/register`・`/auth/login`・`/actuator/health` 以外がすべて認証必須になっているか（`SecurityFilterChain` の `permitAll` が広すぎないか）
- パスワードを `PasswordEncoder`（BCrypt）でハッシュ化しているか。ログ・例外メッセージ・レスポンスにパスワードやハッシュが出ていないか
- ログイン失敗時に「メールが無い」と「パスワードが違う」を区別したメッセージを返していないか
- JWT の秘密鍵が直書きされていないか、十分な長さか（HS256 なら 256bit 以上）。有効期限を検証しているか
- 401 / 403 のレスポンスが、他のエラーと同じ形式（`docs/05_api.md` のエラー形式）になっているか（Spring Security の既定のレスポンスのままになりやすい）

**認可（複数ユーザ前提で最重要）**
- 更新・削除の処理で「ログイン中のユーザ ＝ データの持ち主」を **Service 層で** 確認しているか（Controller やフロントだけで判定していないか）
- リクエストボディやパスで受け取った `userId` を信用していないか。自分を表す ID は認証情報（`@AuthenticationPrincipal`）から取る
- 削除済み（`deleted_at` あり）のデータを、更新・いいね・コメントの対象にできてしまわないか
- `isMine` / `isMe` のようなフラグを、フロントの表示切り替えだけでなく API 側でも同じ条件で判定しているか

## 2. バックエンド（Spring Boot / JPA）

**トランザクション**
- Service クラスに `@Transactional(readOnly = true)` を付け、更新系メソッドだけ `@Transactional` で上書きしているか
- 「読んでから書く」処理（存在チェック → INSERT など）がトランザクション内にあるか。同時実行で重複しうる処理は、アプリのチェックではなく DB の一意制約で防いでいるか

**JPA**
- 一覧取得で N+1 が起きていないか（`@ManyToOne` の遅延読み込みをループ内で触っている、件数を投稿ごとに COUNT している）。`JOIN FETCH`・`@EntityGraph`・`IN` 句でのまとめ取得・DTO 射影で解決しているか
- `@ManyToOne` / `@OneToOne` の既定は EAGER。`fetch = FetchType.LAZY` を明示しているか
- エンティティをそのまま Controller のレスポンスにしていないか（DTO / record に詰め替えるのが一般的。遅延読み込みの例外や、パスワードハッシュの漏洩を防ぐ）
- `spring.jpa.open-in-view` を `false` にしているか（既定の true だと、画面描画中まで DB 接続を握り、N+1 にも気付きにくい）
- `spring.jpa.hibernate.ddl-auto` が `validate` か `none` になっているか（スキーマは Flyway で管理する）
- いいね・フォローの「すでにあれば何もしない」を、例外を握りつぶす形ではなく `ON CONFLICT DO NOTHING` や存在確認＋一意制約で実装しているか

**入力検証**
- リクエスト DTO の `@NotBlank` / `@Size` / `@Pattern` が、機能定義書の入力項目表と DB の制約に対応しているか
- 文字数（280文字など）をコードポイントで数えているか（`String.length()` は UTF-16 の単位なので、絵文字が2文字になる。`codePointCount` を使う）
- 前後の空白の扱い（trim）が、登録と更新で揃っているか
- `username` / `email` の小文字化に `Locale.ROOT` を指定しているか

**例外とエラーレスポンス**
- `@RestControllerAdvice` で扱っていない例外がないか：
  - `MethodArgumentNotValidException`（入力チェック）
  - `HttpMessageNotReadableException`（JSON の形式不正）
  - `MethodArgumentTypeMismatchException`（パス変数の型が不正）
  - `MaxUploadSizeExceededException`（ファイルサイズ超過 → 413）
  - `DataIntegrityViolationException`（一意制約違反 → 409 など）
  - 想定外の例外（500。スタックトレースをレスポンスに含めない）
- エラーコード（`POST_NOT_FOUND` など）が `docs/05_api.md` の一覧と一致しているか

**構成**
- 機能別パッケージ（`post/`・`like/`・`follow/`・`common/` など）になっているか。Controller に業務ロジックが入っていないか
- 動作確認用に一時的に作ったクラスやエンドポイントが残っていないか

## 3. データベース（PostgreSQL / Flyway）

- `docs/04_database.md` の制約（`PRIMARY KEY (user_id, post_id)`、`CHECK (follower_id <> followee_id)`、一意制約）がマイグレーションに入っているか
- タイムライン・一覧で使う列にインデックスがあるか（`docs/04_database.md` の 3 章）。部分インデックス（`WHERE deleted_at IS NULL`）の条件とクエリの条件が一致しているか（一致しないと使われない）
- カーソルページングの `ORDER BY` が一意に決まるか（日時だけで並べると同時刻の行の順序が揺れ、重複・抜けが起きる。ID を併用する）
- 件数の集計で、削除済みのコメント・投稿を除外しているか
- 適用済みのマイグレーションファイルを書き換えていないか（変更は新しいバージョン `V<n>__...sql` で行う）
- 動作確認用のサンプルデータが、本番用のマイグレーションに混ざっていないか（`local` プロファイル専用の場所に分ける）
- 外部キーにインデックスがあるか、`ON DELETE` の挙動が設計どおりか

## 4. 画像アップロード（S3）

- 形式を拡張子・Content-Type だけでなく、ファイルの先頭バイトで確認しているか
- 枚数・サイズの上限が、フロント・Spring（`spring.servlet.multipart.*`）・ALB / CloudFront で矛盾していないか
- S3 のキーに元のファイル名を使っていないか（推測されにくい UUID を使う）
- S3 と DB の片方だけ失敗したとき、参照されないオブジェクトや、画像の無い `post_images` 行が残らないか
- バケットのパブリックアクセスブロックが有効か。画像 URL が CloudFront / 署名付きURL 経由になっているか
- ローカル（S3 互換ストレージ）と本番（S3）の切り替えが設定だけで済むか（接続先 URL・パス形式アクセスの設定）。アクセスキーを本番で使っていないか（ECS のタスクロールを使う）
- JPEG の EXIF（位置情報）を削除しているか

## 5. フロントエンド（React / TypeScript / TanStack Query）

**状態の組み合わせ**（不具合が最も出やすい）
- いいね・フォローの楽観的更新で、失敗時に元の値へ戻しているか。連打したときに件数がずれないか（処理中は無効化する、または最終状態だけ送る）
- 同じ投稿が複数のキャッシュ（タイムライン「すべて」「フォロー中」、プロフィール、投稿詳細）にあるとき、いいね・編集・削除がすべてに反映されるか（`invalidateQueries` / `setQueriesData` の範囲）
- タブ切り替え・画面遷移の前後で、無限スクロールの読み込み済みデータとスクロール位置が意図どおりか
- 投稿・コメントの送信中に、ボタンの連打やフォームの再送信ができないか
- 401 を受けたときにログイン画面へ移り、保存したトークンを消しているか

**表示・セキュリティ**
- 本文を `dangerouslySetInnerHTML` で描画していないか（XSS）。URL のリンク化で `javascript:` を通していないか、`rel="noopener noreferrer"` があるか
- 文字数カウントがコードポイント単位で、バックエンドと一致しているか（`[...text].length`）
- 日時を JST で表示しているか（`docs/03_screens.md` の表示ルール）

**構成・可読性**
- `UserLink`・`PostCard`・`FollowButton` などの共通部品を使い回しているか（同じ表示を画面ごとにコピーしていないか）
- API 呼び出しが共通のクライアントにまとまっているか（JWT ヘッダの付与・エラー処理のコピーがないか）
- テンプレート由来で使っていないファイルが残っていないか

**アクセシビリティ**
- クリックできる要素が `<button>` / `<a>` になっているか（`div` に `onClick` を付けていないか）
- アイコンだけのボタン（いいね・コメント・メニュー）に `aria-label` があるか。画像に `alt` があるか
- モーダルにフォーカストラップがあるか（ネイティブの `<dialog>` 要素を使うと標準でそろう）
- `index.html` の `lang="ja"` と `<title>` がアプリに合っているか

**TypeScript**
- API のレスポンスの型が `docs/05_api.md` の共通オブジェクトと一致しているか。`as` で実データと違う型を押し付けていないか
- `any` が残っていないか

## 6. API の設計（フロントとバックの境界）

- 同じリソースなのに、エンドポイントによってレスポンスの形が違わないか（投稿オブジェクトがタイムラインと投稿詳細で違う、など）
- いいね・フォローの API が冪等になっているか（`PUT` / `DELETE`）
- HTTP メソッドとステータスコードの使い方（作成 201、削除 204、部分更新は PATCH、他人のデータ 403、存在しない 404、重複 409）
- 一覧 API のページング形式（`items` / `nextCursor`）が統一されているか
- URL でユーザを内部 ID ではなく `username` で指定しているか

## 7. テスト・CI・開発環境

- バックエンド：
  - Controller のテスト（MockMvc）で 401 / 403 / 400 / 404 を確認しているか
  - Service の単体テストで業務ルール（本人チェック、文字数、冪等性、自分をフォローできない）を確認しているか
  - Repository の結合テスト（Testcontainers の PostgreSQL）で、集計クエリ・カーソルページング・制約を確認しているか（H2 などの別の DB だと、部分インデックスや `ON CONFLICT` の挙動が違う）
- フロントエンド：Vitest + Testing Library があるか。文字数カウント・日時表示のような純粋関数と、`LikeButton` / `FollowButton` の状態切り替えは最初にテストを書く対象として向いている
- Spotless / ESLint / Prettier が設定され、CI で実行されているか
- CI（GitHub Actions）で、PR ごとに lint・ビルド・テストが自動で走るか
- `.editorconfig` があるか
- `.env` がコミットされていないか、`.env.example` が最新か

## 8. インフラ・デプロイ（AWS：CloudFront / ALB / ECS Fargate / RDS / S3）

`infra/`（Terraform）を `docs/07_infrastructure.md` の設計と照らし合わせる。

**ネットワークとアクセス制御**
- セキュリティグループが「CloudFront → 内部 ALB → Fargate → RDS」の順にしか通れない構成か（Fargate の 8080 は sg-alb から、RDS の 5432 は sg-app からのみ）
- RDS が `publicly_accessible = false` か
- ALB が internal のままで、CloudFront の VPC オリジンからだけ受け付けるか
- IAM ロールが最小権限か（S3 は画像バケットだけ、`Resource = "*"` になっていないか）。アクセスキーを発行・保存していないか
- RDS・S3 が暗号化されているか

**HTTPS・配信**
- CloudFront が HTTP を HTTPS にリダイレクト（API は https のみ）しているか。独自ドメインを使う場合、証明書が us-east-1 にあるか
- CloudFront の `/api/*` がキャッシュされず、`Authorization` ヘッダが転送されているか
- SPA のルート（`/users/hanako` など）を直接開いたときに `index.html` が返り、API の 404 は JSON のまま返るか
- ALB のヘルスチェックが `/actuator/health` を見ているか。Actuator の他のエンドポイントが外部に公開されていないか

**秘密情報**
- DB パスワード・JWT 秘密鍵が Parameter Store（SecureString）にあり、コード・設定ファイル・user_data に平文で書かれていないか
- Terraform を使う場合、state にパスワードが平文で残ることを踏まえ、state を Git に入れていないか

**デプロイ・運用**
- Flyway のマイグレーションが起動時に自動で走る場合、失敗したときに古いバージョンのまま動き続けられるか
- アプリのログが CloudWatch Logs に出ているか
- 費用の目安と、使い終わったら削除・停止する手順が書かれているか（RDS は停止しても7日で自動起動する）
- シェルスクリプトの改行コードが LF か。PowerShell スクリプトが UTF-8 BOM 付きか（Windows PowerShell 5.1 は BOM なしの UTF-8 を Shift_JIS として読む）
