# インフラ構成

| 項目 | 状況 |
|---|---|
| 稼働状況 | 2026-12-27 に構築して動作を確認し、費用を抑えるため削除した。必要なときに 1.5 の手順で作り直す |
| サーバ | AWS の **ECS（Fargate）**。EC2 は使わない |
| 入口 | CloudFront（既定のドメイン `https://xxxx.cloudfront.net`。独自ドメインは使わない） |
| DB・画像 | RDS for PostgreSQL、Amazon S3 |
| 構築方法 | Terraform（[`infra/`](../infra)） |
| デプロイ | 手元で [`infra/deploy.sh`](../infra/deploy.sh) を実行する（GitHub Actions からの自動デプロイは今後） |

---

## 1. AWS 構成図（本番）

```mermaid
flowchart TB
  User([利用者のブラウザ])

  subgraph Global[グローバル]
    CF[CloudFront<br/>アプリ用<br/>フロント・API]
    CFImg[CloudFront<br/>画像用]
  end

  subgraph Region[AWS リージョン：ap-northeast-1 東京]
    S3Front[(S3<br/>フロントエンド<br/>静的ファイル)]
    S3Img[(S3<br/>画像バケット<br/>非公開)]
    ECR[(ECR<br/>Docker イメージ)]
    SSM[Parameter Store<br/>DB パスワード・JWT 秘密鍵]
    CW[CloudWatch<br/>Logs]

    subgraph VPC["VPC 10.0.0.0/16（AZ：1a・1c）"]
      subgraph Pub[Public Subnet<br/>10.0.1.0/24・10.0.2.0/24]
        ECS[ECS Fargate<br/>Spring Boot]
      end
      subgraph PriApp[Private Subnet App<br/>10.0.11.0/24・10.0.12.0/24]
        ALB[内部 ALB<br/>HTTP:80]
      end
      subgraph PriDb[Private Subnet DB<br/>10.0.21.0/24・10.0.22.0/24]
        RDS[(RDS for PostgreSQL 18<br/>シングル AZ)]
      end
      VPCE[VPC エンドポイント<br/>S3 Gateway 型]
    end
  end

  User -->|"HTTPS /*"| CF
  CF -->|"/api/* 以外（OAC）"| S3Front
  CF -->|"/api/*（VPC オリジン）"| ALB
  User -->|"HTTPS 画像"| CFImg
  CFImg -->|OAC| S3Img
  ALB -->|HTTP:8080| ECS
  ECS -->|5432（TLS）| RDS
  ECS -->|PutObject / DeleteObject| VPCE --> S3Img
  ECR -.起動時にイメージ取得.-> ECS
  SSM -.起動時に環境変数へ.-> ECS
  ECS -.ログ.-> CW
```

### 1.1 リクエストの流れ

| 種類 | 流れ |
|---|---|
| 画面（HTML/JS/CSS） | ブラウザ → CloudFront → S3（フロント） |
| API | ブラウザ → CloudFront（`/api/*`）→ 内部 ALB → Fargate（Spring Boot）→ RDS |
| 画像のアップロード | ブラウザ → CloudFront → 内部 ALB → Fargate → S3（VPC エンドポイント経由） |
| 画像の表示 | ブラウザ → 画像用 CloudFront → S3（OAC で CloudFront からのみ読める） |

- 画面と API は同じドメインから配信する。ただし ALB から先は http なので、アプリからはブラウザの `Origin`（https）が別オリジンに見える。CloudFront の URL を `APP_CORS_ALLOWED_ORIGINS_0` で許可しないと、登録・ログインなどが 403 になる。
- 画像は別の CloudFront から配信する。S3 キー（`posts/...`, `avatars/...`）がそのまま URL のパスになり、画面の URL（`/posts/{postId}`）とぶつからない。
- 画面の URL を直接開いたとき（`/users/hanako` など）は、CloudFront Functions（`infra/functions/spa-rewrite.js`）が `index.html` に書き換える。403/404 を `index.html` に置き換える設定は、API のエラー（JSON）まで HTML にしてしまうので使わない。

### 1.2 各サービスの役割と設定

| サービス | 役割 | 主な設定 |
|---|---|---|
| CloudFront（アプリ用） | フロント・API の入口、HTTPS の終端（NFR-06） | `/api/*` はキャッシュせず、Authorization・Cookie・クエリをオリジンへ渡す。http は https へリダイレクト（API は https のみ） |
| CloudFront（画像用） | 画像配信・キャッシュ | キーに UUID を含み内容が変わらないので長くキャッシュできる |
| ALB | 負荷分散・ヘルスチェック | **内部**（インターネットに公開しない）。CloudFront の VPC オリジンからだけ受け付ける。ヘルスチェックは `/actuator/health` |
| ECS（Fargate） | Spring Boot の実行 | ARM64、0.5 vCPU・2GB、1 タスク。新しいタスクが正常になってから古いタスクを止める。起動に失敗したら（Flyway の失敗を含む）前の版のまま動き続け、自動で戻る |
| ECR | Docker イメージの保存 | タグは git の SHA（上書き禁止）。直近 5 個を残す。push 時に脆弱性スキャン |
| RDS | DB | db.t4g.micro、PostgreSQL 18、gp3 20GB、自動バックアップ 7日（NFR-23）、暗号化、パブリックアクセス無効、削除保護 |
| S3（画像・フロント） | ファイルの保存 | パブリックアクセスブロック、暗号化（SSE-S3）。読めるのは対応する CloudFront だけ |
| IAM | 権限 | 実行ロール：イメージ取得・ログ書き込み・下の2つのパラメータの読み取り。タスクロール：画像バケットへの Put / Delete だけ。**アクセスキーは発行しない** |
| Parameter Store | 秘密情報（NFR-08） | `/raisetimeline/db-password`・`/raisetimeline/jwt-secret`（SecureString）。Terraform が生成し、state には残さない |
| CloudWatch | ログ | アプリのログ（NFR-22。`/raisetimeline/backend`、保持30日。[ログ設計](09_logging.md)） |

### 1.3 セキュリティグループ

| セキュリティグループ | インバウンド（受け付ける通信） | 送信元 |
|---|---|---|
| raisetimeline-alb | 80 | CloudFront のマネージドプレフィックスリスト |
| raisetimeline-app（Fargate） | 8080 | **raisetimeline-alb のみ** |
| raisetimeline-db（RDS） | 5432 | **raisetimeline-app のみ** |

「CloudFront → ALB → Fargate → RDS」の順にしか通れません。

### 1.4 Fargate のインターネットへの通信

タスクは、イメージの取得・ログの送信・秘密情報の読み取りのために外へ出る必要がある。

| 方法 | 費用の目安 | 採用 |
|---|---|---|
| Public Subnet に置き、パブリック IP を付ける | 月 約 $4 | **○** 外からの通信は、セキュリティグループで ALB からだけに絞る |
| Private Subnet ＋ NAT Gateway | 月 約 $45〜＋通信量 | 実務で標準的。学習用には高い |
| Private Subnet ＋ VPC エンドポイント | 月 約 $40〜（1 AZ） | 同上 |

### 1.5 構築とデプロイ

前提：AWS CLI の認証、Terraform 1.17、Docker Desktop の起動。Windows では Git Bash を使う。

```bash
# 初回だけ
# 1. state 用の S3 バケットを作る（非公開・暗号化・バージョニングあり。README の開発用バケットと同じ手順＋下の1行）
aws s3api put-bucket-versioning --bucket <バケット名> --versioning-configuration Status=Enabled
# 2. 設定ファイルを作り、バケット名を書く（Git 管理外）
cp infra/backend.hcl.example infra/backend.hcl
terraform -chdir=infra init -backend-config=backend.hcl

# デプロイ（初回も2回目以降も同じ。変更内容を確認して yes を入力する）
infra/deploy.sh
```

`deploy.sh` は、ビルド → ECR へ push → `terraform apply`（新しいタスクが正常になるまで待つ）→ フロントを S3 に配置 → CloudFront のキャッシュ削除、の順に行う。Flyway のマイグレーションはタスクの起動時に走る。新旧のタスクが同時に動く時間があるので、**マイグレーションは古い版のアプリでも動く形にする**（列の削除は、使わなくなった次のデプロイで行うなど）。

初回は 17 分ほどかかった（RDS と CloudFront の作成を待つ時間が大半）。タスクの起動は約 50 秒。

- 前の版に戻す：戻したいコミットをチェックアウトして `infra/deploy.sh` を実行する。DB のマイグレーションは戻らない。
- 秘密情報を作り直す：`secrets_version` の既定値を1つ上げてデプロイする。DB パスワードと JWT 秘密鍵の両方が変わる。新しいタスクが動き出すまで、古いタスクは DB に新しく接続できない。
- ログを見る：`MSYS_NO_PATHCONV=1 aws logs tail /raisetimeline/backend --since 10m --follow`

### 1.6 費用（東京リージョン、2026年12月の料金）

| サービス | 計算 | 月額（730時間） |
|---|---|---|
| Fargate | 0.5 vCPU × $0.04045 ＋ 2GB × $0.00442（1時間あたり） | $21.2 |
| RDS | $0.025/時 ＋ 20GB × $0.138 | $21.0 |
| ALB | $0.0243/時（＋使った量） | $17.7 |
| パブリック IPv4 | $0.005/時 × 1 | $3.7 |
| S3・CloudFront・ECR・CloudWatch・Parameter Store | 少量 | わずか |
| **合計** | | **約 $64（1日 約 $2.1）** |

税・為替と、無料利用枠・クレジットは含まない。

### 1.7 停止と削除

**一時的に止める**（ALB の約 $18/月と RDS のストレージ代は残る）

```bash
aws ecs update-service --cluster raisetimeline --service backend --desired-count 0 --region ap-northeast-1
aws rds stop-db-instance --db-instance-identifier raisetimeline --region ap-northeast-1   # 7日で自動的に起動する
```

再開は、RDS を `start-db-instance` で起動し、利用可能になってから `--desired-count 1` にする。

**すべて削除する**（**DB のデータと画像も消え、元に戻せない**）

```bash
export TF_VAR_image_tag=unused
# 画像バケットは中身があると削除できない。消してよいことを確かめてから空にする
aws s3 rm "s3://$(terraform -chdir=infra output -raw images_bucket)" --recursive
# RDS の削除保護を外してから、まとめて削除する
aws rds modify-db-instance --db-instance-identifier raisetimeline --no-deletion-protection --apply-immediately --region ap-northeast-1
terraform -chdir=infra destroy -var db_deletion_protection=false
```

state 用のバケットは Terraform の管理外なので、不要なら別に削除する。

### 1.8 動作確認の結果（2026-12-27）

| 確認したこと | 結果 |
|---|---|
| 公開 URL に対する E2E（全ブラウザ 51 件。登録・画像投稿・いいね・フォローなど） | すべて成功 |
| 画面の URL を直接開く／存在しない投稿の API | 画面が出る／404 の JSON が返る |
| 画像・フロントの S3 に直接アクセス | 403 |
| ALB・タスクのパブリック IP に外から直接アクセス | つながらない |
| `/actuator/health` を CloudFront から開く | バックエンドには届かない（画面の HTML が返る） |
| DB パスワード・JWT 秘密鍵が Terraform の state とログに含まれるか | 含まれない |
| 構築後の `terraform plan` | 変更なし |

---

## 2. ローカル開発構成

```mermaid
flowchart LR
  subgraph PC[開発PC]
    Browser([ブラウザ])
    Vite[Vite 開発サーバ<br/>localhost:5173<br/>React]
    App[Spring Boot<br/>localhost:8080<br/>Gradle か IDE で起動]
    subgraph Compose[Docker Compose]
      PG[(postgres:18<br/>localhost:5432)]
    end
  end
  subgraph AWS[AWS ap-northeast-1]
    S3D[(S3 開発用バケット<br/>非公開)]
  end
  Browser --> Vite
  Vite -->|"/api/* をプロキシ"| App
  App --> PG
  App -->|AWS SDK（AWS CLI の認証情報）| S3D
  Browser -->|"画像表示（署名付き URL）"| S3D
```

- Vite の `server.proxy` で `/api` を `localhost:8080` へ転送し、本番と同じく同一オリジンで動かす。
- Docker で動かすのは DB だけ。バックエンドは `./gradlew bootRun`（`local` プロファイル）か IDE で起動する。
- 画像はローカル開発でも本物の S3（開発用バケット）に保存する。バケットは非公開のままにし、API が返す署名付き URL で表示する（本番は CloudFront）。AWS の料金が発生するので、使わなくなったらバケットを削除する（README 参照）。
- `docker-compose.yml` の構成：

| サービス | イメージ | ポート | 備考 |
|---|---|---|---|
| postgres | `postgres:18` | 5432 | データはボリュームに保存 |
| postgres-perf | `postgres:18` | 5433 | 性能テスト用（[性能テスト設計](10_performance_test.md)）。`--profile perf` を付けたときだけ起動する |
| k6 | `grafana/k6:2.4.0` | — | 性能テストの負荷をかけるツール。計測のときだけ `run --rm` で動かす |
| postgres-e2e | `postgres:18` | 5434 | E2E テスト用（[E2E テスト設計](11_e2e_test.md)）。`--profile e2e` を付けたときだけ起動する |
| storage-e2e | `chrislusf/seaweedfs:4.58` | 8333 | E2E テスト用の S3 互換ストレージ。同上 |

---

## 3. 本番とローカルの対応表

| 役割 | ローカル | AWS |
|---|---|---|
| フロント配信 | Vite 開発サーバ | S3 + CloudFront |
| 入口・HTTPS | なし（HTTP） | CloudFront（HTTPS）+ 内部 ALB |
| アプリ | Gradle（`bootRun`）/ IDE | ECS Fargate |
| DB | postgres:18 コンテナ | RDS for PostgreSQL 18 |
| 画像 | S3（開発用バケット）＋署名付き URL | S3 + CloudFront |
| 秘密情報 | `.env` | Parameter Store |
| ログ | コンソール | CloudWatch Logs |

## 4. 今後の候補
| 内容 | 備考 |
|---|---|
| GitHub Actions からの自動デプロイ | AWS への認証は OIDC を使い、アクセスキーを GitHub に保存しない |
| 独自ドメイン | Route 53・ACM（CloudFront 用の証明書は us-east-1）。ALB にも証明書を付ければ CloudFront〜ALB 間も HTTPS にできる |
| Fargate を Private Subnet へ移す | 1.4。NAT Gateway か VPC エンドポイントの費用がかかる |
| アラーム・予算の通知 | CloudWatch アラーム（5xx・CPU・RDS の空き容量）と AWS Budgets。短期間の動作確認では使わないので作っていない |
| RDS の Multi-AZ | 費用は約2倍 |
