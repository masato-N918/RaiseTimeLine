# RaiseTimeLine

X（旧Twitter）のようなテキスト主体のSNSを、**学習目的**で作るプロジェクトです。
利用者は受講生個人ですが、**複数ユーザが使う前提**で設計します（第三者によるいいね・コメントを想定し、件数を表示します）。

## 主な機能

ユーザ登録 / ログイン / タイムライン / 投稿（テキスト・画像） / 投稿の編集・削除 / いいね / コメント / プロフィール / フォロー・フォロワー / ユーザ探索（投稿 → プロフィール → フォロー）

## 技術構成（概要）

| 区分 | 技術 |
|---|---|
| フロントエンド | React 19 + TypeScript + Vite |
| バックエンド | Java 25 + Spring Boot 4.1（REST API） |
| DB | PostgreSQL 18 |
| 画像ストレージ | Amazon S3（ローカルは S3 互換の SeaweedFS） |
| インフラ（予定） | AWS：ALB / EC2 / RDS / S3 |

詳細は [技術スタック](docs/06_tech_stack.md) を参照。

## ローカルでの起動

### バックエンド

前提：Docker Desktop が起動していること。JDK 25 は手元に無くても、初回ビルド時に Gradle が自動でダウンロードします。

```bash
# 1. 環境変数ファイルを作る（.env は Git 管理外）
cp .env.example .env
#    POSTGRES_PASSWORD と JWT_SECRET（32バイト以上。例：openssl rand -base64 48）、S3_SECRET_KEY を設定する

# 2. PostgreSQL と S3 互換ストレージ（SeaweedFS、バケットも自動で作る）を起動する
docker compose up -d

# 3. バックエンドを起動する（http://localhost:8080、起動時に Flyway がテーブルを作る）
cd backend
./gradlew bootRun --args='--spring.profiles.active=local'
```

- API の確認：Swagger UI（http://localhost:8080/swagger-ui.html、local プロファイルのみ）
- ヘルスチェック：http://localhost:8080/actuator/health
- テスト：`./gradlew test`（Testcontainers が PostgreSQL 18 と SeaweedFS を Docker で起動します）
- 保存された画像：http://localhost:8888/buckets/raisetimeline-images/ （SeaweedFS のファイラの画面）
- 整形：`./gradlew spotlessApply`（チェックだけなら `spotlessCheck`）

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
| 7 | [インフラ構成](docs/07_infrastructure.md) | AWS構成図・ローカル構成図 |
| 8 | [開発計画](docs/08_dev_plan.md) | マイルストーン・テスト方針 |

### 読む順番・更新の流れ

1. 要件定義書で「何を作るか / 作らないか」を確認する
2. 機能一覧 → 各機能定義書で「機能ごとの詳細仕様」を確認する
3. 画面・DB・API設計で「どう作るか」を確認する
4. 機能を追加するときは [機能定義書テンプレート](docs/02_features/_template.md) を複製し、機能一覧に追記する

> 図はすべて Mermaid で書いています。VSCode では Markdown プレビュー（Mermaid 対応拡張機能）か GitHub 上で表示できます。
