# RaiseTimeLine 開発ガイド（Claude Code 用）

このリポジトリで作業するときの開発ルールです。Claude Code はこのファイルの内容に従って作業します。

## ブランチ運用（最重要）

- **`main` へ直接コミット・プッシュしない。** `main` はGitHubのルールセットで保護されており、直プッシュは拒否されます。
- 変更は**必ずGitHub Issueを立て、そのIssueに紐づくブランチ**を切って行います。
- `main` への反映は**PR（プルリクエスト）経由のマージのみ**です。

### ブランチ命名規則

`<種別>/issue-<番号>-<内容>`

| 種別 | 用途 |
| --- | --- |
| `feature/` | 新機能の追加 |
| `fix/` | バグ修正 |
| `docs/` | ドキュメントの変更 |
| `refactor/` | リファクタリング |
| `chore/` | 設定・ビルド・雑務 |

例:
- `feature/issue-12-add-like-api`
- `fix/issue-15-comment-count`
- `docs/issue-3-update-f10-follow`

## 作業の流れ

```bash
# 1. Issueを立てる（番号を確認）
gh issue create

# 2. mainを最新化
git switch main
git pull --ff-only

# 3. Issueに紐づくブランチを切る
git switch -c feature/issue-<番号>-<内容>

# 4. 変更してコミット（本文に "Closes #<番号>" を書くとマージ時にIssueが自動クローズ）
git add -A
git commit

# 5. ブランチをpush
git push -u origin feature/issue-<番号>-<内容>

# 6. PRを作成
gh pr create

# 7. マージ後、ブランチを削除
gh pr merge --delete-branch
```

- コミットメッセージやPR本文に `#<番号>` を書くとIssueに紐づきます。
- `Closes #<番号>` / `Fixes #<番号>` と書くと、マージ時にIssueが自動でクローズされます。
- 機能に関わるコミットは、メッセージの先頭に機能ID（例：`F07:`）を付けると追いやすくなります。
- API（Controller・リクエスト／レスポンスの DTO）を変えたら、`backend/` で `./gradlew updateOpenApi` を実行し、`docs/api/openapi.yaml` も同じ PR でコミットします（ずれていると `./gradlew test` が失敗します）。

## GitHub設定メモ

- リポジトリは **public**。
- `main` はリポジトリルールセット `protect-main` で保護済み。
  - 直プッシュ禁止（PR経由のみ）
  - ブランチ削除禁止・force-push禁止
  - CI の `ci-result` と CodeQL の成功が必須（`docs/12_ci.md`）。失敗したら原因を直し、テストやルールを緩めて通さない
  - レビュー承認数は **0**（ソロ開発のため、自分でPRをマージ可能）
  - オーナー（管理者）にも適用（バイパスなし）

## プロジェクト概要

X（旧Twitter）のようなテキスト主体のSNS。複数ユーザでの利用を前提に、いいね数・コメント数を表示する。

- フロントエンド: React 19 + TypeScript + Vite
- バックエンド: Java 25 + Spring Boot 4.1（REST API、Spring Data JPA、JWT 認証）
- データベース: PostgreSQL 18（ローカルは Docker Compose、スキーマは Flyway で管理）
- 画像: Amazon S3（ローカル開発も開発用バケットを使い、署名付き URL で表示。テストは AWS につながない）
- 本番環境: AWS（CloudFront + 内部 ALB + ECS Fargate + RDS for PostgreSQL + S3）。`infra/` の Terraform で管理し、構成とデプロイ手順は `docs/07_infrastructure.md` を参照
  - AWS のリソース作成は課金が発生するため、ユーザーの指示があるときだけ行い、使い終わったら削除する

## ドキュメント

`docs/` が要件・設計の正となる文書です。実装で仕様が変わったら、**同じPRでドキュメントも更新**します。

| 文書 | 役割 |
| --- | --- |
| `docs/01_requirements.md` | 要件定義書（目的・スコープ・非機能要件 NFR-xx） |
| `docs/02_features/00_feature_list.md` | 機能一覧とトレーサビリティ表 |
| `docs/02_features/Fxx_*.md` | 機能定義書（業務ルール・API・受け入れ条件） |
| `docs/03_screens.md` 〜 `docs/12_ci.md` | 画面・DB・API・技術スタック・インフラ・開発計画・ログ設計・性能テスト設計・E2E テスト設計・CI 設計 |

- 機能を追加するときは `docs/02_features/_template.md` を複製し、機能一覧に追記する。
- 実装に入る前に、対象機能の機能定義書を読み、受け入れ条件（10章）を満たすように作る。

## 補足

- このプロジェクトはスクールの学習課題です。一度に作り込まず、1ステップずつ段階的に進めます（順番は `docs/08_dev_plan.md` のマイルストーン）。
- ユーザーに見える確認メッセージなどは日本語で記述します。
