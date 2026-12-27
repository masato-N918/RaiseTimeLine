---
name: quality-check
description: RaiseTimeLine（X風のテキスト主体SNS：Spring Boot + JPA + React、画像は S3、AWS は CloudFront / ALB / ECS Fargate / RDS）の品質チェックを行う。lint・型チェック・ビルド・テスト・依存の脆弱性チェックを実行し、要件定義書・機能定義書などの docs/ と実装の食い違い、バグ（特に認可・件数の整合性・N+1）、デファクトスタンダードやベストプラクティスからのずれを洗い出して、優先度つきで報告する。「品質チェックして」「レビューして」「lint かけて」「よくない点を指摘して」「ベストプラクティスから外れていないか見て」「ドキュメントと実装がずれていないか確認して」など、コードの品質・正しさ・規約への適合を確かめたい依頼では、対象範囲や言い方が違っても必ずこのスキルを使うこと。
---

# 品質チェック（RaiseTimeLine）

このプロジェクトの品質を、**機械的なチェック**と**人の目でのレビュー**の両方から確認し、直すべき点を優先度つきで報告するためのスキル。

このプロジェクトはスクールの学習課題で、`docs/08_dev_plan.md` のマイルストーン順に1ステップずつ作っている。指摘は「次に何を直せばよいか」が分かる形にし、学習者が理解できるように**なぜ問題なのか**を添える。まだ着手していないマイルストーンの機能が無いことは指摘しない。

## 基本方針

- **修正はしない。報告までを行う。** 直すかどうか・どの順で直すかはユーザーが決める。直す場合は CLAUDE.md の運用（Issue → ブランチ → PR）に従い、別の作業として進める。
  - plan モードで呼ばれた場合は、報告内容を計画ファイルに書く。
- **推測で指摘しない。** バグとして挙げるものは、コードの流れを実際に追い、「どういう操作をすると何が起きるか」を具体的に書けるものだけにする。確信が持てないものは「要確認」と明記する。
- **lint の出力をそのまま並べない。** 誤検知や実害の小さい警告は除外し、意味のあるものだけを要約する。
- ユーザーに見せる文章とコマンドの説明はすべて日本語で書く。

## 手順

### 0. 対象範囲の確認

依頼で範囲が指定されていればそれに従う（例：「フロントだけ」「今のブランチの変更だけ」「F07 だけ」）。指定がなければリポジトリ全体を対象にする。

- ブランチの差分だけを見る場合：`git diff main...HEAD --stat` と `git diff main...HEAD`
- 既存の Issue と同じ指摘を重ねて出さないよう、`gh issue list --state open` で未対応の Issue を確認しておく。既に Issue がある指摘は「Issue #番号 で対応予定」と添える。
- `frontend/`・`backend/` などがまだ無い場合は、そのチェックを「未作成のため対象外」として報告する。

### 1. 機械的なチェック

以下を実行し、結果を記録する。1つが失敗しても残りは続ける。`package.json` / `build.gradle.kts` に該当するスクリプトやタスクが無ければ「未導入」と報告する。

**フロントエンド**（`frontend/` で実行）

| チェック | コマンド | 備考 |
|---|---|---|
| lint | `npm run lint` | ESLint（flat config）。0 件であることを確認 |
| 整形 | `npx prettier --check .` | 差分のあるファイル数を報告 |
| 型チェック＋ビルド | `npm run build` | `tsc -b` を含む |
| テスト | `npx vitest run` | |
| 依存の脆弱性 | `npm audit` | high / critical を中心に報告 |

ESLint の警告は、ルールごとに件数を数え、代表的な箇所と「何が問題か」を添える。`react-hooks/exhaustive-deps`、`jsx-a11y/*`、`@typescript-eslint/no-explicit-any`、`no-floating-promises` 系は特に意味があるので省略しない。

**バックエンド**（`backend/` で実行）

| チェック | コマンド | 備考 |
|---|---|---|
| コンパイル | `./gradlew compileJava compileTestJava` | DB がなくても実行できる |
| 整形 | `./gradlew spotlessCheck` | Spotless が未導入なら「未導入」 |
| テスト | `./gradlew test` | Testcontainers のテストは Docker が必要。`docker info` が失敗する場合は「Docker 未起動のため未実行」と報告する（Docker を勝手に起動しない） |
| バグ検出 | `./gradlew spotbugsMain` | SpotBugs。除外は `backend/config/spotbugs/exclude.xml`（理由つき） |

**ローカル環境・インフラ**

| チェック | コマンド | 備考 |
|---|---|---|
| Docker Compose の構文 | `docker compose config -q` | `docker-compose.yml` がある場合 |
| Terraform（`infra/`） | `terraform -chdir=<dir> fmt -check -recursive` と `terraform -chdir=<dir> validate` | 未初期化なら先に `init -backend=false`（AWS には接続しない） |
| 改行コード | `git ls-files --eol` | `*.sh` / `*.tftpl` / `gradlew` が `i/lf` であること |
| 秘密情報の混入 | `git ls-files` に `.env`・`*.tfstate`・`*.tfvars`（`.example` 以外）が含まれていないか。差分に AWS アカウント ID・アクセスキー（`AKIA`）・JWT 秘密鍵・パスワードの直書きが無いか | `application-local.yml` のローカル専用のダミー値は問題ない |

**AWS に接続する操作（`terraform plan` / `apply`、`aws` CLI での変更）は実行しない。** 必要なら報告の中で「plan での確認を推奨」と書くにとどめる。

**リポジトリ全体**

- CI（`.github/workflows/`）があるか、`.editorconfig` があるか
- VS Code の診断（`mcp__claude-vscode__getDiagnostics`）が使えれば補助的に見る。ただし開いていないファイルは解析されないことがあるので、空でも「問題なし」とは言い切らない

### 2. ドキュメントと実装の整合性

`docs/` は要件・設計の正となる文書。次の対応を確認する：

| ドキュメント | 実装側で照らし合わせる場所 |
|---|---|
| `docs/02_features/Fxx_*.md` の業務ルール・入力チェック・エラーケース・受け入れ条件 | Service の処理、DTO のアノテーション、例外ハンドラ、フロントの入力チェック。**受け入れ条件を1つずつ満たしているか**を確認する |
| `docs/02_features/00_feature_list.md` のトレーサビリティ表・件数フィールド表 | 画面・API・テーブルの対応。`likeCount` / `commentCount` / `likedByMe` / `isFollowing` / `isFollowedBy` の名前と意味がフロント・API・SQL で一致しているか |
| `docs/05_api.md` のエンドポイント一覧・エラーコード・ページング形式・共通オブジェクト | Controller の `@*Mapping`、レスポンス DTO、`@RestControllerAdvice`、フロントの API 型定義 |
| `docs/04_database.md` のテーブル定義・制約・インデックス | `backend/src/main/resources/db/migration/` の SQL、エンティティ |
| `docs/03_screens.md` の画面一覧・遷移図・表示ルール | `frontend/src/pages/`・`components/`、ルーティング定義 |
| `docs/01_requirements.md` の非機能要件（NFR-xx） | 認証・認可、パスワードのハッシュ化、XSS 対策、ページング件数、ログ |
| `docs/06_tech_stack.md` のバージョン | `build.gradle.kts`・`gradle/libs.versions.toml`・`package.json`・`.nvmrc`・Docker イメージのタグ |
| `docs/07_infrastructure.md` の構成図・セキュリティグループ・環境ごとの設定 | `docker-compose.yml`、`application-*.yml`、（あれば）Terraform・デプロイスクリプト |
| `README.md` の起動手順・ドキュメント一覧 | 実際の起動方法、`docs/` のファイル |

食い違いを見つけたら、「どちらが正しいか」も判断して書く（多くは実装が進んでドキュメントが古いだけ。逆に、ドキュメントの仕様どおりに実装されていない場合はバグとして扱う）。

### 3. コードレビュー（バグ・ベストプラクティス）

対象範囲のソースを通して読む。観点ごとの具体的な確認項目は [references/checklist.md](references/checklist.md) にある。必要に応じて読むこと。特に次の観点を優先する：

- **認可（複数ユーザ前提）**：他人の投稿・コメント・プロフィールを変更・削除できないか。ID を URL で差し替えたときに 403 / 404 になるか。フロントでボタンを隠しているだけになっていないか
- **件数と状態の整合性**：いいね・フォローを2回送ったとき、同時に送ったときに件数がずれないか（DB の一意制約・冪等な API）。削除済みの投稿・コメントが件数や一覧に混ざらないか
- **性能（N+1）**：タイムライン・一覧の取得で、件数分の SQL が発行されていないか（Hibernate の SQL ログで確認できるなら確認する）
- **状態が組み合わさったときの不具合**：楽観的更新 × 失敗時の巻き戻し、無限スクロール × タブ切り替え、投稿の削除 × 一覧のキャッシュ、処理中 × 連打
- **フロントとバックの前提のずれ**：文字数の数え方（コードポイント）、カーソルの扱い、日時のタイムゾーン、リクエストとレスポンスの型
- **画像アップロード**：形式・サイズの検証、S3 と DB の片方だけ失敗したときに中途半端な状態が残らないか、バケットが公開されていないか
- **デファクトスタンダードからのずれ**：Spring Boot / Spring Security / JPA / React / TypeScript / PostgreSQL で一般的なやり方と比べてどうか。ずれていても、ドキュメントに学習目的の方針として明記してあるもの（例：JWT を localStorage に保存）は指摘しない（「将来の改善候補」として触れるのはよい）
- **テスト・CI・静的解析の有無**

## 報告の形式

次の構成で報告する。指摘には必ず `ファイル:行` へのリンク（`[PostService.java:42](backend/src/main/java/.../PostService.java#L42)` の形）を付ける。

```markdown
## 実行したチェックの結果
| チェック | 結果 |
|---|---|
（コマンドごとに 1 行。0 件なら「0 件」と書く。実行できなかったものは理由を書く）

## A. バグ（優先度：高）
1. **（何が起きるかを一言で）** — [ファイル:行](リンク)
   （どういう操作で起きるか → なぜ起きるか → 対策の方向性。関係する機能ID・受け入れ条件があれば添える）

## B. ドキュメントと実装のずれ
- （どのドキュメントのどこが、実装とどう違うか。どちらに合わせるべきか）

## C. ベストプラクティスとのずれ（優先度：中〜低）
（バックエンド／フロントエンド／インフラ・環境／リポジトリ全体に分けて、なぜそれが一般的なのかを 1 文で添える）

## 修正の進め方（提案）
（1 Issue ＝ 1 PR の単位で、おすすめの順番に並べる。ブランチの種別（fix/ docs/ chore/ refactor/）も添える）
```

報告の最後に、**最初に何から手をつけるとよいか**を理由つきで1つだけ勧める。
