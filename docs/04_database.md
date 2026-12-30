# DB設計

- DBMS：PostgreSQL 18（本番は Amazon RDS for PostgreSQL、ローカルは Docker）
- マイグレーション：Flyway（`src/main/resources/db/migration/V1__init.sql` のように管理）
- 命名：テーブル名は複数形のスネークケース、カラム名はスネークケース
- 日時：すべて `timestamptz`（UTC で保存）
- ID：`bigint GENERATED ALWAYS AS IDENTITY`

## 1. ER図

```mermaid
erDiagram
  users ||--o{ posts : "投稿する"
  users ||--o{ comments : "コメントする"
  users ||--o{ likes : "いいねする"
  users ||--o{ follows : "フォローする(follower)"
  users ||--o{ follows : "フォローされる(followee)"
  users ||--o{ refresh_tokens : "ログインする"
  posts ||--o{ post_images : "画像を持つ"
  posts ||--o{ comments : "コメントされる"
  posts ||--o{ likes : "いいねされる"

  users {
    bigint id PK
    varchar username UK
    varchar display_name
    varchar email UK
    varchar password_hash
    varchar bio
    varchar avatar_key
    timestamptz created_at
    timestamptz updated_at
  }
  posts {
    bigint id PK
    bigint user_id FK
    varchar content
    timestamptz created_at
    timestamptz updated_at
    timestamptz edited_at
    timestamptz deleted_at
  }
  post_images {
    bigint id PK
    bigint post_id FK
    varchar s3_key
    smallint sort_order
    int width
    int height
    timestamptz created_at
  }
  likes {
    bigint user_id PK,FK
    bigint post_id PK,FK
    timestamptz created_at
  }
  comments {
    bigint id PK
    bigint post_id FK
    bigint user_id FK
    varchar content
    timestamptz created_at
    timestamptz deleted_at
  }
  follows {
    bigint follower_id PK,FK
    bigint followee_id PK,FK
    timestamptz created_at
  }
  refresh_tokens {
    bigint id PK
    bigint user_id FK
    varchar token_hash UK
    uuid family_id
    timestamptz expires_at
    timestamptz revoked_at
    timestamptz created_at
  }
```

## 2. テーブル定義

### users（ユーザ）
| カラム | 型 | NULL | 既定値 | 説明 |
|---|---|---|---|---|
| id | bigint | × | IDENTITY | 主キー |
| username | varchar(15) | × | | ユーザID。小文字で保存。変更不可 |
| display_name | varchar(50) | × | | 表示名 |
| email | varchar(255) | × | | 小文字で保存 |
| password_hash | varchar(100) | × | | BCrypt ハッシュ |
| bio | varchar(160) | × | `''` | 自己紹介 |
| avatar_key | varchar(255) | ○ | | S3 キー。NULL は既定アイコン |
| created_at | timestamptz | × | `now()` | |
| updated_at | timestamptz | × | `now()` | |

制約：`UNIQUE (username)`、`UNIQUE (email)`、`CHECK (username ~ '^[a-z0-9_]{3,15}$')`

### posts（投稿）
| カラム | 型 | NULL | 既定値 | 説明 |
|---|---|---|---|---|
| id | bigint | × | IDENTITY | 主キー。カーソルにも使う |
| user_id | bigint | × | | 投稿者（users.id） |
| content | varchar(1200) | × | `''` | 本文。280「文字」はアプリで判定（絵文字などは複数の文字コード単位になるため、DB の上限は余裕を持たせる） |
| created_at | timestamptz | × | `now()` | |
| updated_at | timestamptz | × | `now()` | |
| edited_at | timestamptz | ○ | | 本文を編集した日時。NULL は未編集 |
| deleted_at | timestamptz | ○ | | 論理削除日時。NULL は有効 |

### post_images（投稿画像）
| カラム | 型 | NULL | 既定値 | 説明 |
|---|---|---|---|---|
| id | bigint | × | IDENTITY | 主キー |
| post_id | bigint | × | | posts.id（`ON DELETE CASCADE`） |
| s3_key | varchar(255) | × | | `posts/{postId}/{uuid}.{拡張子}` |
| sort_order | smallint | × | | 0〜3 |
| width | int | × | | 画像の幅（px）。表示時のレイアウトずれ防止 |
| height | int | × | | 画像の高さ（px） |
| created_at | timestamptz | × | `now()` | |

制約：`UNIQUE (post_id, sort_order)`、`CHECK (sort_order BETWEEN 0 AND 3)`

### likes（いいね）
| カラム | 型 | NULL | 既定値 | 説明 |
|---|---|---|---|---|
| user_id | bigint | × | | いいねした人（users.id） |
| post_id | bigint | × | | 投稿（posts.id、`ON DELETE CASCADE`） |
| created_at | timestamptz | × | `now()` | |

制約：`PRIMARY KEY (user_id, post_id)` … **二重いいねを DB で防ぐ**

### comments（コメント）
| カラム | 型 | NULL | 既定値 | 説明 |
|---|---|---|---|---|
| id | bigint | × | IDENTITY | 主キー |
| post_id | bigint | × | | 投稿（posts.id、`ON DELETE CASCADE`） |
| user_id | bigint | × | | コメントした人（users.id） |
| content | varchar(1200) | × | | 本文（280文字はアプリで判定） |
| created_at | timestamptz | × | `now()` | |
| deleted_at | timestamptz | ○ | | 論理削除日時 |

### follows（フォロー）
| カラム | 型 | NULL | 既定値 | 説明 |
|---|---|---|---|---|
| follower_id | bigint | × | | フォローする人（users.id） |
| followee_id | bigint | × | | フォローされる人（users.id） |
| created_at | timestamptz | × | `now()` | |

制約：`PRIMARY KEY (follower_id, followee_id)`、`CHECK (follower_id <> followee_id)` … **自分自身のフォローを DB で防ぐ**

### refresh_tokens（リフレッシュトークン、[F02](02_features/F02_auth.md)）
| カラム | 型 | NULL | 既定値 | 説明 |
|---|---|---|---|---|
| id | bigint | × | IDENTITY | 主キー |
| user_id | bigint | × | | 持ち主（users.id） |
| token_hash | varchar(64) | × | | トークンの SHA-256（16進64文字）。トークンそのものは保存しない |
| family_id | uuid | × | | ログイン1回ごとに採番。ローテーションで発行したトークンにも引き継ぐ（再利用検知でまとめて失効する単位） |
| expires_at | timestamptz | × | | 有効期限（発行から14日） |
| revoked_at | timestamptz | ○ | | 失効日時。NULL は有効（ローテーション・ログアウト・再利用検知で設定） |
| created_at | timestamptz | × | `now()` | |

制約：`UNIQUE (token_hash)`、`user_id` は `ON DELETE CASCADE`（ユーザを消したらトークンも消す）

## 3. インデックス

| テーブル | インデックス | 用途 |
|---|---|---|
| posts | `(id DESC) WHERE deleted_at IS NULL` | 「すべて」タイムライン |
| posts | `(user_id, id DESC) WHERE deleted_at IS NULL` | 「フォロー中」タイムライン、プロフィールの投稿一覧、投稿数 |
| post_images | `(post_id, sort_order)`（UNIQUE で兼用） | 投稿の画像取得 |
| likes | `(post_id, created_at DESC)` | いいね数の集計、いいねしたユーザ一覧 |
| comments | `(post_id, id) WHERE deleted_at IS NULL` | コメント一覧、コメント数 |
| follows | `(followee_id, created_at DESC)` | フォロワー一覧、フォロワー数 |
| follows | `(follower_id, created_at DESC)` | フォロー中一覧（フォローした日時の新しい順に並べるため。主キーでも follower_id で絞れるが、並べ替えが要る） |
| users | `lower(username) gin_trgm_ops`（GIN） | ユーザ検索の部分一致（F12） |
| users | `lower(display_name) gin_trgm_ops`（GIN） | ユーザ検索の部分一致（F12） |
| refresh_tokens | `(token_hash)`（UNIQUE で兼用） | 送られたトークンの検索 |
| refresh_tokens | `(family_id)` | 再利用検知時の family 単位の失効 |
| refresh_tokens | `(user_id)` | ユーザ削除時のカスケード |

※ 部分インデックス（`WHERE deleted_at IS NULL`）は PostgreSQL の機能。削除済みを含まないので小さく速い。

※ `LIKE '%hana%'` のような前後に `%` が付く検索は、通常の B-tree インデックスが使えない。PostgreSQL の `pg_trgm` 拡張（文字列を3文字ずつに区切って索引にする）と GIN インデックスを使うと速くできる。

## 4. DDL

Flyway のマイグレーション（`backend/src/main/resources/db/migration/`）の内容をまとめたもの。

| ファイル | 内容 |
|---|---|
| `V1__init.sql` | users |
| `V2__refresh_tokens.sql` | refresh_tokens |
| `V3__posts.sql` | posts |
| `V4__likes_comments.sql` | likes, comments |
| `V5__follows.sql` | follows |
| `V6__post_images.sql` | post_images |
| `V7__users_search.sql` | ユーザ検索用の拡張（pg_trgm）とインデックス |

```sql
CREATE TABLE users (
  id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  username      varchar(15)  NOT NULL UNIQUE CHECK (username ~ '^[a-z0-9_]{3,15}$'),
  display_name  varchar(50)  NOT NULL,
  email         varchar(255) NOT NULL UNIQUE,
  password_hash varchar(100) NOT NULL,
  bio           varchar(160) NOT NULL DEFAULT '',
  avatar_key    varchar(255),
  created_at    timestamptz  NOT NULL DEFAULT now(),
  updated_at    timestamptz  NOT NULL DEFAULT now()
);

CREATE TABLE posts (
  id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  user_id    bigint        NOT NULL REFERENCES users(id),
  content    varchar(1200) NOT NULL DEFAULT '',
  created_at timestamptz   NOT NULL DEFAULT now(),
  updated_at timestamptz   NOT NULL DEFAULT now(),
  edited_at  timestamptz,
  deleted_at timestamptz
);
CREATE INDEX idx_posts_active      ON posts (id DESC)          WHERE deleted_at IS NULL;
CREATE INDEX idx_posts_user_active ON posts (user_id, id DESC) WHERE deleted_at IS NULL;

CREATE TABLE post_images (
  id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  post_id    bigint       NOT NULL REFERENCES posts(id) ON DELETE CASCADE,
  s3_key     varchar(255) NOT NULL,
  sort_order smallint     NOT NULL CHECK (sort_order BETWEEN 0 AND 3),
  width      int          NOT NULL,
  height     int          NOT NULL,
  created_at timestamptz  NOT NULL DEFAULT now(),
  UNIQUE (post_id, sort_order)
);

CREATE TABLE likes (
  user_id    bigint      NOT NULL REFERENCES users(id),
  post_id    bigint      NOT NULL REFERENCES posts(id) ON DELETE CASCADE,
  created_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (user_id, post_id)
);
CREATE INDEX idx_likes_post ON likes (post_id, created_at DESC);

CREATE TABLE comments (
  id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  post_id    bigint        NOT NULL REFERENCES posts(id) ON DELETE CASCADE,
  user_id    bigint        NOT NULL REFERENCES users(id),
  content    varchar(1200) NOT NULL,
  created_at timestamptz   NOT NULL DEFAULT now(),
  deleted_at timestamptz
);
CREATE INDEX idx_comments_post_active ON comments (post_id, id) WHERE deleted_at IS NULL;

CREATE TABLE follows (
  follower_id bigint      NOT NULL REFERENCES users(id),
  followee_id bigint      NOT NULL REFERENCES users(id),
  created_at  timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (follower_id, followee_id),
  CHECK (follower_id <> followee_id)
);
CREATE INDEX idx_follows_followee ON follows (followee_id, created_at DESC);
CREATE INDEX idx_follows_follower ON follows (follower_id, created_at DESC);

-- V7: ユーザ検索（F12）。部分一致を速くする
CREATE EXTENSION IF NOT EXISTS pg_trgm;
CREATE INDEX idx_users_username_trgm     ON users USING gin (lower(username) gin_trgm_ops);
CREATE INDEX idx_users_display_name_trgm ON users USING gin (lower(display_name) gin_trgm_ops);

-- V2: リフレッシュトークン（F02）
CREATE TABLE refresh_tokens (
  id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  user_id     bigint      NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  token_hash  varchar(64) NOT NULL UNIQUE,
  family_id   uuid        NOT NULL,
  expires_at  timestamptz NOT NULL,
  revoked_at  timestamptz,
  created_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX refresh_tokens_family_id_idx ON refresh_tokens (family_id);
CREATE INDEX refresh_tokens_user_id_idx   ON refresh_tokens (user_id);
```

## 5. 件数の集計方法

いいね数・コメント数は、**表示のたびに COUNT で集計する方式（方式A）** を基本とします。

### 方式A：都度集計（採用）
タイムライン20件分を、投稿ID のリストでまとめて集計します（N+1 を避ける／NFR-12）。

```sql
-- ① 投稿を取得（「フォロー中」タイムラインの例。:me = ログイン中のユーザID）
SELECT p.*, u.username, u.display_name, u.avatar_key
FROM posts p
JOIN users u ON u.id = p.user_id
WHERE p.deleted_at IS NULL
  AND (p.user_id = :me
       OR p.user_id IN (SELECT followee_id FROM follows WHERE follower_id = :me))
  AND (:cursor IS NULL OR p.id < :cursor)
ORDER BY p.id DESC
LIMIT 21;  -- 20件 + 続きがあるかの確認用に1件

-- ② いいね数・コメント数・いいね済みかをまとめて取得（:ids = ①の投稿ID）
SELECT p.id,
       (SELECT count(*) FROM likes l    WHERE l.post_id = p.id)                         AS like_count,
       (SELECT count(*) FROM comments c WHERE c.post_id = p.id AND c.deleted_at IS NULL) AS comment_count,
       EXISTS (SELECT 1 FROM likes l WHERE l.post_id = p.id AND l.user_id = :me)        AS liked_by_me
FROM posts p
WHERE p.id IN (:ids);

-- ③ 画像をまとめて取得
SELECT * FROM post_images WHERE post_id IN (:ids) ORDER BY post_id, sort_order;
```
- 実装：① は JPQL（`JOIN FETCH`）。`:cursor IS NULL OR ...` と書くと PostgreSQL がパラメータの型を決められないことがあるため、先頭ページ用と続き用の 2 つのメソッドに分けている。
- 実装：② は `PostRepository#findStats`（ネイティブクエリ＋インターフェース射影 `PostStats`）で、`PostResponseAssembler` が投稿の一覧につき 1 回だけ呼ぶ。`Post` エンティティには `likes`・`comments` のコレクションを持たせない（`post.getLikes().size()` のような 1 件ごとの読み込みを作らないため）。③ は `PostImageRepository#findByPostIds` で、同じく 1 回だけ呼ぶ。タイムライン 20 件で SQL が 3 本（①〜③）であることを `TimelineControllerTest` で確かめている。

### 方式B：カウンタを持つ（比較用・発展課題）
`posts` に `like_count` / `comment_count` カラムを追加し、いいね・コメントのたびに `UPDATE posts SET like_count = like_count + 1` で増減する。

| | 方式A（都度集計） | 方式B（カウンタ） |
|---|---|---|
| 読み込みの速さ | 件数が多いと遅くなる | 速い（カラムを読むだけ） |
| 正確さ | 常に正しい | 更新漏れでずれる可能性。定期的な補正が必要 |
| 書き込み | 1行 INSERT | INSERT＋UPDATE。人気投稿で行ロックが競合しやすい |
| 作りやすさ | 簡単 | トランザクション設計が必要 |

想定規模（〜100ユーザ）では方式Aで十分です。2026-12-26 の計測でも、いいね約100万件・コメント約30万件で、20件分の集計は平均 0.33ms でした（[性能テスト設計](10_performance_test.md#72-遅い-sql-と考察) 7章）。性能を測って遅くなってから方式Bを検討します（学習ポイント：**正規化と非正規化のトレードオフ**）。

## 6. 削除の扱い

| 対象 | 方式 | 理由 |
|---|---|---|
| 投稿 | 論理削除（`deleted_at`） | 誤操作の調査ができる。関連するいいね・コメントを残しておける |
| コメント | 論理削除（`deleted_at`） | 同上 |
| いいね | 物理削除（DELETE） | 取り消しは頻繁で、履歴を残す必要がない |
| フォロー | 物理削除（DELETE） | 同上 |
| リフレッシュトークン | 失効は `revoked_at`、行の削除は将来のバッチ | 再利用検知のため、使用済みのトークンもしばらく残す必要がある |
| 画像 | 投稿の論理削除時は残す。アイコン変更時は S3 から削除 | |
