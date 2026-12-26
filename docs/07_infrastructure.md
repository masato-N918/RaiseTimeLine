# インフラ構成

| 項目 | 状況 |
|---|---|
| 画像の保存先 | **Amazon S3（確定）** |
| サーバ | AWS で動かすかは**未定**。動かす場合は **ALB / EC2 / RDS** を使う前提で設計する |
| 進め方 | まずローカル（Docker Compose）で完成させ、その後 AWS へデプロイする |

---

## 1. AWS 構成図（本番想定）

```mermaid
flowchart TB
  User([利用者のブラウザ])

  subgraph Global[グローバル]
    R53[Route 53<br/>DNS]
    CF[CloudFront<br/>example.com<br/>フロント・API]
    CFImg[CloudFront<br/>cdn.example.com<br/>画像配信]
    ACM[ACM<br/>SSL証明書]
  end

  subgraph Region[AWS リージョン：ap-northeast-1 東京]
    S3Front[(S3<br/>フロントエンド<br/>静的ファイル)]
    S3Img[(S3<br/>画像バケット<br/>非公開)]
    SSM[Systems Manager<br/>Parameter Store<br/>DB パスワード・JWT 秘密鍵]
    CW[CloudWatch<br/>Logs / メトリクス / アラーム]

    subgraph VPC[VPC 10.0.0.0/16]
      IGW[Internet Gateway]

      subgraph AZa[AZ: ap-northeast-1a]
        PubA[Public Subnet<br/>10.0.1.0/24]
        PriAppA[Private Subnet App<br/>10.0.11.0/24]
        PriDbA[Private Subnet DB<br/>10.0.21.0/24]
      end
      subgraph AZc[AZ: ap-northeast-1c]
        PubC[Public Subnet<br/>10.0.2.0/24]
        PriAppC[Private Subnet App<br/>10.0.12.0/24]
        PriDbC[Private Subnet DB<br/>10.0.22.0/24]
      end

      ALB[ALB<br/>HTTPS:443 / HTTP→HTTPS リダイレクト<br/>Public Subnet a・c]
      EC2[EC2<br/>Amazon Linux 2023<br/>Docker: Spring Boot<br/>Private Subnet App]
      RDS[(RDS for PostgreSQL 18<br/>Private Subnet DB<br/>Multi-AZ は任意)]
      VPCE[VPC エンドポイント<br/>S3 Gateway型]
    end
  end

  User -->|DNS| R53
  User -->|"https://example.com/*"| CF
  CF -->|"/ , /assets/*"| S3Front
  CF -->|"/api/*"| ALB
  User -->|"https://cdn.example.com/posts/* , /avatars/*"| CFImg
  CFImg -->|OAC| S3Img
  ACM -.証明書.-> CF
  ACM -.証明書.-> CFImg
  ACM -.証明書.-> ALB
  IGW --- ALB
  ALB -->|HTTP:8080| EC2
  EC2 -->|5432| RDS
  EC2 -->|PutObject / DeleteObject| VPCE --> S3Img
  EC2 -.設定取得.-> SSM
  EC2 -.ログ.-> CW
  ALB -.メトリクス.-> CW
  RDS -.メトリクス.-> CW
```

### 1.1 リクエストの流れ

| 種類 | 流れ |
|---|---|
| 画面（HTML/JS/CSS） | ブラウザ → CloudFront → S3（フロント） |
| API | ブラウザ → CloudFront（`/api/*`）→ ALB → EC2（Spring Boot）→ RDS |
| 画像のアップロード | ブラウザ → CloudFront → ALB → EC2 → S3（VPC エンドポイント経由） |
| 画像の表示 | ブラウザ → 画像用 CloudFront（`cdn.example.com`）→ S3（OAC で CloudFront からのみ読める） |

- 画面と API を同じドメイン（CloudFront）から配信するので、CORS の設定が不要になる。
- 画像は別ドメイン（`cdn.example.com`）の CloudFront から配信する。S3 キー（`posts/...`, `avatars/...`）がそのまま URL のパスになり、画面の URL（`/posts/{postId}`）とぶつからない。画像は `<img>` で読むだけなので CORS は不要。
- CloudFront を使わない簡易構成：ALB → EC2 だけにし、Spring Boot からフロントの静的ファイルも配信する。画像は S3 の署名付きURLで表示する。

### 1.2 各サービスの役割と設定

| サービス | 役割 | 主な設定 |
|---|---|---|
| Route 53 | 独自ドメインの DNS | `example.com`・`cdn.example.com` を各 CloudFront へ向けるエイリアスレコード（ドメインを取らない場合は省略し、CloudFront / ALB の URL を使う） |
| ACM | SSL/TLS 証明書（無料） | CloudFront 用は **us-east-1**、ALB 用は ap-northeast-1 で発行 |
| CloudFront（example.com） | フロント・API の入口 | オリジン2つ（S3 フロント、ALB）。`/api/*` はキャッシュせず、Authorization ヘッダを転送。SPA のため 403/404 は `index.html` を返す |
| CloudFront（cdn.example.com） | 画像配信・キャッシュ | オリジンは S3 画像バケット（OAC）。画像はキーに UUID を含み内容が変わらないので長くキャッシュできる |
| ALB | 負荷分散・HTTPS 終端（NFR-06） | リスナー 443（HTTPS）、80 は 443 へリダイレクト。ターゲットグループ：EC2:8080、ヘルスチェック `/actuator/health` |
| EC2 | Spring Boot の実行 | t3.small 程度、Amazon Linux 2023、Docker で起動。Private Subnet に置き、接続は Session Manager（SSH 鍵・踏み台不要） |
| RDS | DB | db.t4g.micro、PostgreSQL 18、ストレージ 20GB（gp3）、自動バックアップ 7日（NFR-23）、暗号化有効、パブリックアクセス無効 |
| S3（画像） | 投稿画像・アイコン | パブリックアクセスブロック有効、暗号化（SSE-S3）、バケットポリシーで CloudFront（OAC）と EC2 ロールだけ許可 |
| S3（フロント） | ビルドしたフロントのファイル | 同上（CloudFront からのみ読める） |
| IAM | 権限 | EC2 にインスタンスロールを付与（S3 画像バケットへの Put/Get/Delete、Parameter Store の読み取り、CloudWatch Logs への書き込み）。**アクセスキーは発行しない** |
| Systems Manager | 秘密情報の管理・EC2 への接続 | Parameter Store（SecureString）に DB パスワード・JWT 秘密鍵（NFR-08）。Session Manager で EC2 に接続 |
| CloudWatch | 監視 | アプリのログ（NFR-22。ロググループ `/raisetimeline/backend`、保持30日。[ログ設計](09_logging.md)）、アラーム：ALB の 5xx 増加、EC2 の CPU、RDS の空き容量 |
| VPC エンドポイント（S3） | EC2 から S3 へインターネットを通らずに接続 | Gateway 型（無料） |

### 1.3 セキュリティグループ

| セキュリティグループ | インバウンド（受け付ける通信） | 送信元 |
|---|---|---|
| sg-alb | 443, 80 | CloudFront のマネージドプレフィックスリスト（または 0.0.0.0/0） |
| sg-app（EC2） | 8080 | **sg-alb のみ** |
| sg-db（RDS） | 5432 | **sg-app のみ** |

インターネットから直接 EC2・RDS には届かず、「ALB → EC2 → RDS」の順にしか通れない構成にします。

### 1.4 EC2 からインターネットへの通信（Docker イメージの取得など）
Private Subnet の EC2 がインターネットへ出るには次のどれかが必要です。

| 方法 | 費用の目安 | 備考 |
|---|---|---|
| NAT Gateway | 月 数千円〜（時間料金＋通信量） | 標準的。費用が高め |
| VPC エンドポイント（ECR、SSM、CloudWatch Logs など） | エンドポイントごとに時間料金 | インターネットに出ずに済む |
| EC2 を Public Subnet に置く（学習用の簡易構成） | 追加費用なし（パブリックIPv4 の料金のみ） | sg-app で ALB からの通信だけ許可すれば外から直接は届かない |

学習用でコストを抑える場合は、**EC2 を Public Subnet に置き、セキュリティグループで ALB からの通信だけ許可する**構成から始め、余裕があれば Private Subnet＋NAT Gateway に移す。

### 1.5 デプロイの流れ（案）

```mermaid
flowchart LR
  Dev[開発者] -->|git push| GH[GitHub]
  GH --> GA[GitHub Actions<br/>ビルド・テスト]
  GA -->|Docker イメージ| ECR[(ECR)]
  GA -->|フロントのビルド結果| S3F[(S3 フロント)]
  GA -->|キャッシュ削除| CF[CloudFront]
  GA -->|SSM Run Command<br/>docker pull & 再起動| EC2[EC2]
  EC2 -->|起動時に Flyway でマイグレーション| RDS[(RDS)]
```
- 最初は手作業（EC2 上で `docker compose pull && docker compose up -d`）でよい。
- GitHub Actions から AWS への認証は OIDC を使い、アクセスキーを GitHub に保存しない。

### 1.6 コストの考え方（東京リージョン・目安）
| サービス | 構成 | 備考 |
|---|---|---|
| EC2 | t3.small × 1 | 停止中はかからない（EBS 分のみ） |
| RDS | db.t4g.micro シングルAZ | **最も費用がかかりやすい**。使わない期間は停止（最大7日で自動起動するので注意）またはスナップショットを取って削除 |
| ALB | 1台 | 時間料金がかかる |
| NAT Gateway | 使う場合 | 時間料金がかかる。学習用では省略を検討 |
| S3 / CloudFront / Route 53 | 少量 | 小規模ならわずか |

- AWS Budgets で月の予算アラートを設定する。
- 新規アカウントの無料利用枠・クレジットの条件は変わるため、利用開始時に AWS の料金ページで確認する。
- 具体的な金額は [AWS Pricing Calculator](https://calculator.aws/) で見積もる。

---

## 2. ローカル開発構成

```mermaid
flowchart LR
  subgraph PC[開発PC]
    Browser([ブラウザ])
    Vite[Vite 開発サーバ<br/>localhost:5173<br/>React]
    subgraph Compose[Docker Compose]
      App[backend<br/>Spring Boot<br/>localhost:8080]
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
- バックエンドは IDE から直接起動してもよい（DB だけ Docker で起動）。
- 画像はローカル開発でも本物の S3（開発用バケット）に保存する。バケットは非公開のままにし、API が返す署名付き URL で表示する（本番は CloudFront）。AWS の料金が発生するので、使わなくなったらバケットを削除する（README 参照）。
- `docker-compose.yml` の構成：

| サービス | イメージ | ポート | 備考 |
|---|---|---|---|
| postgres | `postgres:18` | 5432 | データはボリュームに保存 |
| backend（未作成） | ローカルでビルド | 8080 | `SPRING_PROFILES_ACTIVE=local`。今は IDE か `./gradlew bootRun` で起動する |
| postgres-perf | `postgres:18` | 5433 | 性能テスト用（[性能テスト設計](10_performance_test.md)）。`--profile perf` を付けたときだけ起動する |
| k6 | `grafana/k6:2.4.0` | — | 性能テストの負荷をかけるツール。計測のときだけ `run --rm` で動かす |

---

## 3. 本番とローカルの対応表

| 役割 | ローカル | AWS |
|---|---|---|
| フロント配信 | Vite 開発サーバ | S3 + CloudFront |
| 入口・HTTPS | なし（HTTP） | CloudFront + ALB（ACM 証明書） |
| アプリ | Docker / IDE | EC2 上の Docker |
| DB | postgres:18 コンテナ | RDS for PostgreSQL 18 |
| 画像 | S3（開発用バケット）＋署名付き URL | S3 + CloudFront |
| 秘密情報 | `.env` | Parameter Store |
| ログ | コンソール | CloudWatch Logs |

## 4. 未定事項
| No | 内容 | 決める時期 |
|---|---|---|
| U-01 | AWS で実際に動かすか（費用・期間） | ローカルで MVP が完成した時点 |
| U-02 | 独自ドメインを取るか | U-01 と同時 |
| U-03 | EC2 を Private Subnet＋NAT にするか、Public Subnet の簡易構成にするか | AWS 構築前 |
| U-04 | RDS を Multi-AZ にするか（費用が約2倍） | AWS 構築前（学習用ならシングルAZ） |
| U-05 | IaC（CDK / Terraform）を使うか | 手作業で一度構築した後 |
