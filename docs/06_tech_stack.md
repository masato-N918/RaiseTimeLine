# 技術スタック

- 確認日：2026-12-05
- 方針：**LTS（長期サポート版）または最新の安定版**を使う。プロジェクト作成時に、下表の「確定方法」で最新のパッチ版を確認してから固定する。
- バージョンの固定：バックエンドは Gradle の version catalog（`gradle/libs.versions.toml`）、フロントエンドは `package-lock.json`、ランタイムは `.nvmrc` / `.java-version` / Docker イメージのタグで固定する（NFR-33）。
- 「Boot 管理」と書いたライブラリは、Spring Boot が互換性を確認したバージョンを自動で使うため、個別にバージョンを書かない。

## 1. 全体像

```mermaid
flowchart LR
  subgraph Browser[ブラウザ]
    R[React 19 + TypeScript<br/>Vite でビルドした SPA]
  end
  subgraph Server[ECS Fargate]
    SB[Spring Boot 4.1<br/>Java 25]
  end
  DB[(PostgreSQL 18<br/>RDS)]
  S3[(Amazon S3<br/>画像)]
  R -- REST / JSON + JWT --> SB
  SB -- JPA / JDBC --> DB
  SB -- AWS SDK v2 --> S3
  R -- 画像表示 --> CF[CloudFront] --> S3
```

## 2. バックエンド

| 分類 | 技術 | バージョン | 用途・選定理由 | 確定方法 |
|---|---|---|---|---|
| 言語 | Java（Amazon Corretto） | **25（LTS）** | 2025年9月リリースの最新 LTS。本番のイメージは AWS 提供の `amazoncorretto:25-al2023-headless` を使う。ローカルに JDK 25 が無くても、Gradle の toolchain（foojay-resolver）が自動でダウンロードする | `java -version` |
| フレームワーク | Spring Boot | **4.1.x**（採用：4.1.3） | Spring Framework 7 系ベース。Java 25 に対応 | [spring.io/projects/spring-boot](https://spring.io/projects/spring-boot) / Spring Initializr |
| Web | Spring Web MVC | Boot 管理 | REST API | — |
| 認証・認可 | Spring Security | Boot 管理（7.x） | JWT 認証フィルタ、パスワードのハッシュ化（BCrypt） | — |
| JWT | Spring Security OAuth2 Resource Server（Nimbus JOSE + JWT） | Boot 管理 | JWT の発行・検証。Spring 公式の仕組みを使い、追加ライブラリを減らす | — |
| 入力チェック | Spring Boot Starter Validation（Hibernate Validator） | Boot 管理 | `@NotBlank`, `@Size` などのアノテーション | — |
| DBアクセス | Spring Data JPA（Hibernate） | Boot 管理（Hibernate 7.x） | エンティティと Repository | — |
| JDBC ドライバ | PostgreSQL JDBC Driver | Boot 管理 | | — |
| マイグレーション | Flyway | Boot 管理 | テーブル定義の変更履歴を SQL で管理（NFR-21） | — |
| S3 | AWS SDK for Java | **2.x**（BOM で固定） | S3 へのアップロード・削除。`software.amazon.awssdk:bom` を使う | [Maven Central](https://central.sonatype.com/artifact/software.amazon.awssdk/bom) |
| 画像処理 | metadata-extractor / ImageIO | 2.22.0（`gradle/libs.versions.toml` で固定）／JDK 標準 | 画像サイズと EXIF の向きの読み取り／向きの補正。メタデータの削除は自前の処理（`ImageMetadataStripper`） | Maven Central |
| 監視 | Spring Boot Actuator | Boot 管理 | `/actuator/health`（ALB のヘルスチェック） | — |
| API仕様書 | springdoc-openapi | Spring Boot 4 対応版（3.x 系） | Swagger UI で API を確認、`docs/api/openapi.yaml` の生成（テストで実装とのずれを検知） | [springdoc.org](https://springdoc.org/) |
| ビルド | Gradle（Kotlin DSL） | **9.x**（Wrapper で固定） | `./gradlew` でビルド | `./gradlew --version` |
| テスト | JUnit Jupiter / Mockito / AssertJ | Boot 管理 | 単体テスト | — |
| テスト | Spring Boot Test / MockMvc | Boot 管理 | API のテスト | — |
| テスト | Testcontainers | Boot 管理 | 本物の PostgreSQL と、S3 互換の SeaweedFS を Docker で起動してテスト | — |
| カバレッジ | JaCoCo（Gradle の jacoco プラグイン） | 0.8.16（`gradle/libs.versions.toml` で固定） | テストが通った行・分岐の計測（`./gradlew test` でレポートを出す） | Maven Central |
| 性能テスト | k6 | 2.4.0（Docker イメージのタグで固定） | API の負荷テスト（[性能テスト設計](10_performance_test.md)） | [Docker Hub](https://hub.docker.com/r/grafana/k6/tags) |
| 整形 | Spotless（google-java-format） | 最新安定版 | コード整形（NFR-32） | Gradle Plugin Portal |
| 静的解析 | SpotBugs | 4.10.5（`gradle/libs.versions.toml` で固定） | バグの検出（NFR-32） | [GitHub](https://github.com/spotbugs/spotbugs/releases) |

### パッケージ構成
```
backend/src/main/java/com/example/raisetimeline/
  config/        セキュリティ・CORS・API 仕様書（openapi/）の設定
  auth/          登録・ログイン・JWT
  user/          プロフィール・ユーザ検索
  post/          投稿・投稿画像・タイムライン
  like/          いいね
  comment/       コメント
  follow/        フォロー
  storage/       S3 の設定と操作・画像 URL（CloudFront か署名付き URL）の作成（インタフェースで差し替え可能にする）
  image/         画像の検証・メタデータ（EXIF）の削除
  common/        例外・エラーレスポンス・ページング・ログ（logging/）・共通の入力チェック（validation/）
```
各機能パッケージの中を `XxxController` / `XxxService` / `XxxRepository` / `dto` に分ける（NFR-30）。

## 3. フロントエンド

| 分類 | 技術 | バージョン | 用途・選定理由 | 確定方法 |
|---|---|---|---|---|
| ランタイム | Node.js | **24.x（LTS）** | 開発・ビルド用。2028年4月までサポート | `node -v`、[nodejs.org](https://nodejs.org/) |
| ライブラリ | React | **19.x** | UI | `npm view react version` |
| 言語 | TypeScript | **6.0.x**（採用：~6.0） | 型による誤り防止。7.x（Go 製の新コンパイラ）は typescript-eslint が未対応（`<6.1`）のため、対応したら上げる | `npm view typescript version` |
| ビルド | Vite | **8.x**（確認時点の最新：8.4） | 高速な開発サーバとビルド | `npm view vite version` |
| ルーティング | React Router | **7.x**（採用：7.18） | 画面遷移（SPA モード）。8.x が出ているが、まずは 7.x で作る | `npm view react-router version` |
| サーバ状態管理 | TanStack Query | **5.x** | API データの取得・キャッシュ・無限スクロール（`useInfiniteQuery`）・楽観的更新 | `npm view @tanstack/react-query version` |
| フォーム | React Hook Form + Zod | 最新安定版 | 入力フォームと入力チェック | npm |
| HTTP | fetch（標準）のラッパー | — | JWT ヘッダの付与、401 時のトークン再発行とやり直し（再発行もできなければログイン画面へ移動） | — |
| スタイル | Tailwind CSS | **4.x** | 素早く画面を作れる | npm |
| 日時 | Intl.DateTimeFormat（標準） | — | 日本時間での表示。相対時刻（「3分前」）は自前の関数（`formatTime.ts`） | — |
| テスト | Vitest + React Testing Library | 最新安定版 | コンポーネントのテスト | npm |
| カバレッジ | @vitest/coverage-v8 | Vitest と同じ版 | テストが通った行・分岐の計測（`npm run test:coverage`） | npm |
| テスト（E2E） | Playwright | **1.66.x** | ブラウザでの通しテスト（`e2e/`。選定理由は [E2E テスト設計](11_e2e_test.md) 2章） | `npm view @playwright/test version` |
| 静的解析・整形 | ESLint（flat config） + Prettier | 最新安定版 | NFR-32。Vite のテンプレートの既定は oxlint になったが、本プロジェクトは ESLint を使う | npm |

### ディレクトリ構成
```
frontend/src/
  api/          API クライアント・型定義
  components/   AppLayout, UserLink, Avatar, Dialog などの共通部品
  features/     auth, posts, comments, follows, users, search（機能ごと。
                部品 components/・キャッシュの更新 queries.ts・入力チェックや表示の関数）
  pages/        画面（S01〜S11）
  test/         テスト用の補助
```

## 4. データベース・ストレージ

| 分類 | 技術 | バージョン | 備考 |
|---|---|---|---|
| DB（本番） | Amazon RDS for PostgreSQL | **18.x** | 2025年11月から RDS で利用可能 |
| DB（ローカル） | PostgreSQL 公式 Docker イメージ | **`postgres:18`**（RDS と同じメジャー版） | |
| 画像（本番） | Amazon S3 | — | 確定。バケットは非公開 |
| 画像配信（本番） | Amazon CloudFront | — | OAC で S3 を非公開のまま配信 |
| 画像（ローカル） | Amazon S3（開発用バケット） | — | 非公開のまま、API が返す署名付き URL（12 時間有効）で表示する。認証は AWS CLI の設定（`~/.aws`）。※ 当初は S3 互換ストレージ（SeaweedFS）を Docker で動かしていたが、Issue #23 で本物の S3 に一本化した（MinIO はイメージ配布終了、LocalStack は認証トークン必須で不採用） |
| 画像（テスト） | メモリ上のストレージ／SeaweedFS | **`chrislusf/seaweedfs:4.58`**（Apache-2.0） | API テストはメモリ上の `InMemoryImageStorage`。`S3ImageStorage` は Testcontainers の SeaweedFS に対して確かめる。E2E テストは Docker Compose の SeaweedFS（`storage-e2e`）を使う。テストは AWS にはつながない |

## 5. インフラ・開発ツール

| 分類 | 技術 | バージョン | 用途 |
|---|---|---|---|
| コンテナ | Docker / Docker Compose | Docker Desktop の最新安定版（Compose v2） | ローカルの DB と、性能テスト・E2E テスト用の DB などの起動（NFR-20）、本番のイメージ作成 |
| AWS | CloudFront / ALB / ECS（Fargate）/ ECR / RDS / S3 / IAM / CloudWatch / Systems Manager | — | [インフラ構成](07_infrastructure.md) 参照 |
| IaC | Terraform | 1.17（AWS プロバイダ 6 系） | `infra/`。プロバイダの版は `.terraform.lock.hcl` で固定 |
| CI | GitHub Actions / CodeQL | — | PR ごとに静的解析・テスト・E2E を実行（[CI 設計](12_ci.md)） |
| バージョン管理 | Git / GitHub | — | |
| エディタ | VSCode | — | 拡張：Extension Pack for Java、Spring Boot Extension Pack、ESLint、Prettier、Markdown Preview Mermaid Support |

## 6. 環境ごとの設定

| 設定 | ローカル | 本番（AWS） |
|---|---|---|
| Spring プロファイル | `local` | なし（`application.yml` の既定値と環境変数） |
| DB 接続 | `jdbc:postgresql://localhost:5432/raisetimeline` | RDS のエンドポイント（`DB_URL`）。パスワードは Parameter Store から取得 |
| S3 | 開発用バケット（`.env` の `S3_BUCKET`。AWS CLI の認証情報） | Amazon S3（ECS のタスクロールで認証、アクセスキーは使わない） |
| 画像URL | 署名付き URL（`IMAGE_BASE_URL` を指定しない） | CloudFront の URL（`IMAGE_BASE_URL` を指定） |
| JWT 秘密鍵 | `.env`（Git 管理外） | Systems Manager Parameter Store（SecureString） |
| フロントの配信 | Vite 開発サーバ（`localhost:5173`） | S3 + CloudFront |
| Swagger UI | 有効 | 無効 |
