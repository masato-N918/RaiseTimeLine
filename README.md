# RaiseTimeLine

X（旧Twitter）のようなテキスト主体のSNSを、**学習目的**で作るプロジェクトです。
利用者は受講生個人ですが、**複数ユーザが使う前提**で設計します（第三者によるいいね・コメントを想定し、件数を表示します）。

## 主な機能

ユーザ登録 / ログイン / タイムライン / 投稿（テキスト・画像） / 投稿の編集・削除 / いいね / コメント / プロフィール / フォロー・フォロワー / ユーザ探索（投稿 → プロフィール → フォロー） / ユーザ検索

## 技術構成（概要）

| 区分 | 技術 |
|---|---|
| フロントエンド | React 19 + TypeScript + Vite |
| バックエンド | Java 25 + Spring Boot 4.1（REST API） |
| DB | PostgreSQL 18 |
| 画像ストレージ | Amazon S3（ローカル開発も開発用バケットを使う。画像は署名付き URL で表示） |
| インフラ | AWS：CloudFront / ALB / ECS（Fargate）/ RDS / S3（Terraform で管理） |

詳細は [技術スタック](docs/06_tech_stack.md) を参照。

## ローカルでの起動

### バックエンド

前提：Docker Desktop が起動していること。JDK 25 は手元に無くても、初回ビルド時に Gradle が自動でダウンロードします。
画像は Amazon S3 に保存するので、AWS CLI で認証できること（`aws sts get-caller-identity` が通る）と、開発用バケットが必要です。

```bash
# 0. 開発用の S3 バケットを作る（初回だけ。名前は全世界で一意にする。非公開・暗号化あり）
#    ※ AWS の料金が発生します。使い終わったら下の「開発用バケットの削除」で消してください
BUCKET=raisetimeline-images-dev-$(openssl rand -hex 4)
aws s3api create-bucket --bucket $BUCKET --region ap-northeast-1 \
  --create-bucket-configuration LocationConstraint=ap-northeast-1
aws s3api put-public-access-block --bucket $BUCKET --public-access-block-configuration \
  BlockPublicAcls=true,IgnorePublicAcls=true,BlockPublicPolicy=true,RestrictPublicBuckets=true
aws s3api put-bucket-encryption --bucket $BUCKET --server-side-encryption-configuration \
  '{"Rules":[{"ApplyServerSideEncryptionByDefault":{"SSEAlgorithm":"AES256"}}]}'

# 1. 環境変数ファイルを作る（.env は Git 管理外）
cp .env.example .env
#    POSTGRES_PASSWORD と JWT_SECRET（32バイト以上。例：openssl rand -base64 48）、S3_BUCKET（上で作ったバケット名）を設定する

# 2. PostgreSQL を起動する
docker compose up -d

# 3. バックエンドを起動する（http://localhost:8080、起動時に Flyway がテーブルを作る）
cd backend
./gradlew bootRun --args='--spring.profiles.active=local'
```

- API の確認：Swagger UI（http://localhost:8080/swagger-ui.html、local プロファイルのみ）。仕様書は [`docs/api/openapi.yaml`](docs/api/openapi.yaml)
- API 仕様書の更新：`./gradlew updateOpenApi`（API を変えたら実行してコミットする。ずれていると `./gradlew test` が失敗する）
- ヘルスチェック：http://localhost:8080/actuator/health
- テスト：`./gradlew test`（Testcontainers が PostgreSQL 18 と S3 互換の SeaweedFS を Docker で起動します。AWS にはつながりません）
- 保存された画像：`aws s3 ls s3://$S3_BUCKET --recursive`
- 開発用バケットの削除（中の画像ごと消える）：`aws s3 rb s3://$S3_BUCKET --force`
- 整形：`./gradlew spotlessApply`（チェックだけなら `spotlessCheck`）
- 静的解析：`./gradlew spotbugsMain`（SpotBugs。レポートは `build/reports/spotbugs/main.html`）
- 性能テスト：手順と後片付けは [性能テスト設計](docs/10_performance_test.md) の6章
- E2E テスト（Playwright）：手順と後片付けは [E2E テスト設計](docs/11_e2e_test.md) の5章

### フロントエンド

前提：Node.js 24（LTS。22.12 以上なら動きます）。バックエンドを起動しておきます。

```bash
cd frontend
npm install
npm run dev   # http://localhost:5173 を開く。/api は Vite が localhost:8080 へ転送する
```

- テスト：`npm test`（Vitest + React Testing Library）
- 静的解析：`npm run lint`（ESLint）、整形：`npm run format`（チェックだけなら `format:check`）
- ビルド：`npm run build`（型チェックも行う）

## ドキュメント

| # | ドキュメント | 内容 |
|---|---|---|
| 1 | [要件定義書](docs/01_requirements.md) | 目的・スコープ・非機能要件・制約 |
| 2 | [機能一覧](docs/02_features/00_feature_list.md) | 全機能の一覧と各機能定義書へのリンク |
| 3 | [画面設計](docs/03_screens.md) | 画面一覧・画面遷移図・ワイヤーフレーム |
| 4 | [DB設計](docs/04_database.md) | ER図・テーブル定義 |
| 5 | [API設計](docs/05_api.md) | 共通仕様・エンドポイント一覧 |
| 6 | [技術スタック](docs/06_tech_stack.md) | 使用技術とバージョン |
| 7 | [インフラ構成](docs/07_infrastructure.md) | AWS構成図・デプロイ手順・費用・削除手順・ローカル構成図 |
| 8 | [開発計画](docs/08_dev_plan.md) | マイルストーン・テスト方針 |
| 9 | [ログ設計](docs/09_logging.md) | ログの形式・出すもの／出さないもの |
| 10 | [性能テスト設計](docs/10_performance_test.md) | 性能テストの環境・データ・シナリオ・合格基準・手順 |
| 11 | [E2E テスト・ブラウザ性能テスト設計](docs/11_e2e_test.md) | E2E テストの環境・シナリオ・手順、画面の表示と操作の時間計測 |
| 12 | [CI 設計](docs/12_ci.md) | PR ごとの自動チェックの内容・失敗時の調べ方・マージの条件 |

### 読む順番・更新の流れ

1. 要件定義書で「何を作るか / 作らないか」を確認する
2. 機能一覧 → 各機能定義書で「機能ごとの詳細仕様」を確認する
3. 画面・DB・API設計で「どう作るか」を確認する
4. 機能を追加するときは [機能定義書テンプレート](docs/02_features/_template.md) を複製し、機能一覧に追記する

> 図はすべて Mermaid で書いています。VSCode では Markdown プレビュー（Mermaid 対応拡張機能）か GitHub 上で表示できます。
