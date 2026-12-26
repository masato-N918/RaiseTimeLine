# 性能テスト設計

バックエンドの API が、想定規模のデータと利用者数で性能要件（NFR-11・NFR-13）を満たすかを確かめるための設計です。負荷をかけるツールは [k6](https://grafana.com/docs/k6/latest/) を使います。

> 進捗：計測環境とシードデータ（Issue #43）、k6 のシナリオ（Issue #45）まで作成済み。最初の計測（7章）はこれから。

## 1. 目的と範囲

| 目的 | 内容 |
|---|---|
| 合否の判定 | NFR-11（タイムライン）・NFR-13（ユーザ検索）を満たすか |
| 遅い箇所の発見 | どの API・SQL が遅いか。件数の都度集計（[DB設計](04_database.md) 5章の方式A）を続けてよいか |
| 変更前後の比較 | 改善や機能追加で遅くなっていないか |

対象外：画面の表示速度、CI での実行、AWS 上での計測、画像のアップロード（S3 の料金と回線の速さに左右されるため）。

**結果を読むときの注意**：k6・アプリ・DB が同じ PC で動くので、数値は本番の性能を保証しない。明らかに遅い箇所を見つけることと、同じ PC での変更前後の比較に使う。本番相当の計測は、M7（AWS デプロイ）を実施する場合に改めて検討する。

## 2. 環境

```mermaid
flowchart LR
  subgraph PC[開発PC]
    K6[k6<br/>Docker] --> App[Spring Boot<br/>localhost:8080<br/>bootRunPerf]
    App --> PG[(postgres-perf<br/>localhost:5433)]
    Dev[(postgres<br/>localhost:5432<br/>開発用・使わない)]
  end
```

| 項目 | 内容 | 理由 |
|---|---|---|
| DB | `docker-compose.yml` の `postgres-perf`（DB 名 `raisetimeline_perf`） | 開発用のデータを壊さない。`--profile perf` を付けたときだけ起動する |
| DB の資源 | 2 CPU・メモリ 1GB | 予定の RDS（db.t4g.micro）に近づける。CPU の性能そのものは違う |
| 遅い SQL の調査 | `pg_stat_statements` | SQL ごとの実行回数・合計時間を集計できる |
| アプリ | `./gradlew bootRunPerf`（ヒープ 1GB 固定） | `bootRun` は起動の速さを優先して JIT の最適化を抑えるので、計測には使えない |
| 設定 | `perf/application-perf.yml` | 本番の jar に入れない。ログのレベルは本番と同じ INFO |
| 画像 | ダミーの接続先。URL は固定の文字列をつなぐ | AWS につながない。URL の作り方は本番（CloudFront）と同じになる |

DB のユーザ名・パスワードと JWT の秘密鍵は、開発用と同じ `.env` の値を使う。

## 3. データ

`perf/seed.sql` が、想定規模（[要件定義書](01_requirements.md) 3章）のデータを入れる。乱数の種を固定しているので、何度流しても同じ件数になる。

| データ | 件数 | 特徴 |
|---|---|---|
| ユーザ | 100 | `perf_001`〜`perf_100`。メールアドレスは `<username>@example.com`、パスワードは全員 `perf-password-1` |
| 投稿 | 100,000 | 5分おきに約1年分。約5%（4,907件）は論理削除済み |
| 投稿画像 | 50,000 | 投稿の2割に1〜4枚。DB の行だけで、画像の実物はない |
| いいね | 1,022,562 | 新しい投稿ほど多い。最大で1投稿 100 |
| コメント | 306,741 | 新しい投稿ほど多い。約3%は論理削除済み |
| フォロー | 2,974 | 1人あたり 30 人（`perf_100` だけ 4 人） |

### 最悪ケースのユーザ
`perf_100` は、いちばん古い1,000件の中にしか投稿がない休眠ユーザ（`perf_096`〜`perf_099`）だけをフォローし、自分は投稿しない。「フォロー中」タイムラインを新しい順に探すと、20件見つかるまでに大量の投稿を読み飛ばす可能性があり、いちばん遅くなると予想している。**シナリオの中でも `perf_100` では投稿しない**（新しい投稿がすぐ見つかり、最悪ケースでなくなるため）。

## 4. シナリオ

| シナリオ | 負荷 | 目的 |
|---|---|---|
| smoke | 1ユーザ・30秒 | スクリプトと環境の動作確認 |
| load | 100ユーザ・1分で増やし5分維持。操作の間に2〜5秒待つ | **性能要件の合否判定** |
| stress | 1秒あたりのリクエスト数を 25 → 400 まで30秒ずつ段階的に増やす（タイムライン85%、投稿の詳細10%、検索5%） | 限界を知る（合否は付けない） |

load の操作の割合（SNS なので読み取りが中心）：

| 操作 | 割合 |
|---|---|
| タイムライン「すべて」（先頭＋続き） | 35% |
| タイムライン「フォロー中」（先頭＋続き） | 25% |
| 投稿の詳細＋コメント一覧 | 15% |
| プロフィール＋投稿一覧 | 8% |
| いいね・取り消し | 8% |
| ユーザ検索（2文字以下と3文字以上） | 5% |
| テキストの投稿・コメント | 4% |

- 上とは別に、実際の画面と同じく新着件数（`GET /timeline/new-count`）を1ユーザ約30秒ごとに呼ぶ。
- 最悪ケースのユーザは別に集計し、平均に埋もれないようにする。
- アクセストークンは15分で切れるので、1回の実行は12分以内にする（リフレッシュの処理は入れない）。
- BCrypt は意図的に重いので、ログインは計測に含めない。

- `load` は人数を固定する（実際の利用に近い）。`stress` は応答が遅くなっても同じ間隔で送り続ける（人数固定だと、遅くなったときに負荷も下がり、限界が見えない）。

シナリオのファイル（`perf/k6/`）：

| ファイル | 役割 |
|---|---|
| `smoke.js` / `load.js` / `stress.js` | シナリオ（負荷のかけ方と合格基準） |
| `lib/auth.js` | 計測の前に全ユーザでログインする |
| `lib/api.js` | API の呼び出しと、レスポンスの確認 |
| `lib/actions.js` | 操作の割合と、1回の操作の流れ |
| `lib/summary.js` | 結果の表と JSON の出力 |

## 5. 合格基準（load）

| 対象 | 基準 |
|---|---|
| タイムライン（すべて・フォロー中・続き） | それぞれ p95 < 500ms（NFR-11） |
| ユーザ検索 | p95 < 500ms（NFR-13） |
| 全体 | 失敗率 < 1%、レスポンスの確認（checks）の成功率 > 99% |

ほかの API は基準を設けず、値だけ記録する。平均ではなく p95 を見るのは、一部のリクエストだけが遅い状態を平均では見落とすため。

## 6. 手順

Git Bash で、リポジトリ直下から実行する（PowerShell では `<` が使えない）。`localhost:8080` を使うので、開発用のバックエンドは止めておく。

### 6.1 準備

```bash
# 1. 計測用 DB を起動する
docker compose --profile perf up -d --wait postgres-perf

# 2. アプリを起動する（別のターミナル。初回は Flyway がテーブルを作る）
cd backend && ./gradlew bootRunPerf

# 3. データを入れる（約30秒）
docker compose exec -T postgres-perf sh -c 'psql -U $POSTGRES_USER -d $POSTGRES_DB' < perf/seed.sql
```

`perf/seed.sql` は全テーブルを空にしてから入れ直す。接続先の DB 名が `raisetimeline_perf` でなければ、何も変えずに中断する。

### 6.2 計測

```bash
docker compose --profile perf run --rm k6 run --quiet smoke.js   # 動作確認（30秒）
docker compose --profile perf run --rm k6 run --quiet -e RAMP=10s -e HOLD=50s load.js   # ウォームアップ（結果は使わない）
docker compose --profile perf run --rm k6 run --quiet load.js    # 合否判定（6分）
docker compose --profile perf run --rm k6 run --quiet stress.js  # 限界の確認（約5分）
```

- 結果は表で表示され、全部の値が `perf/results/`（Git 管理外）に JSON で残る。
- 基準を超えると判定が `NG` になり、終了コードが 0 以外（99）になる。
- 記録に残すときは load を3回行い、p95 の中央値を使う。

遅い SQL は、計測の直後（データを入れ直す前）に調べる：

```bash
docker compose exec -T postgres-perf sh -c 'psql -U $POSTGRES_USER -d $POSTGRES_DB' <<'SQL'
SELECT calls, round(total_exec_time::numeric) AS total_ms, round(mean_exec_time::numeric, 2) AS mean_ms, query
FROM pg_stat_statements ORDER BY total_exec_time DESC LIMIT 10;
SQL
```

### 6.3 計測と計測の間

計測すると投稿・コメント・いいね・リフレッシュトークンが増え、次の計測と条件が変わる。**毎回、計測の直前に手順3をやり直して**同じ件数に戻す（`pg_stat_statements` の集計も消える）。新着件数のキャッシュ（5秒）が切れるように、10秒ほど待ってから始める。

k6 の teardown では消さない。計測を途中で止めると実行されず、消し残しが出るため。

### 6.4 後片付け

| 対象 | 方法 |
|---|---|
| アプリ | `bootRunPerf` のターミナルで Ctrl+C |
| 計測用 DB（コンテナとデータ） | `docker compose --profile perf rm -sfv postgres-perf` |
| k6 のコンテナ | `run --rm` で実行するので自動で消える |
| 実行結果 | 不要になったら `perf/results/` の中を手で消す |

> **`docker compose down -v` は使わない。** 開発用 DB のデータ（`postgres-data` ボリューム）まで消えてしまう。

S3 にはつながないので、AWS 側の後片付けはない。

## 7. 計測結果

まだ計測していない。計測したら、日付・コミット・PC の仕様・API ごとの p50 / p95 / p99・限界・遅い SQL と考察をここに記録する。基準を超えた箇所や余裕の少ない箇所は、改善用の Issue を立てる。
