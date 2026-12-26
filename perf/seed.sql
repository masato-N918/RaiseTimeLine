-- パフォーマンステスト用のデータ（docs/10_performance_test.md 3章）
-- 想定規模（ユーザ 100・投稿 10 万）のデータを入れる。何度流しても同じ件数に戻る（計測後の後片付けも兼ねる）。
-- 前提：./gradlew bootRunPerf を 1 回起動して、Flyway がテーブルを作り終えていること
\set ON_ERROR_STOP on
\timing on

-- 全テーブルを空にするので、計測用 DB 以外では必ず中断する
DO $$
BEGIN
  IF current_database() <> 'raisetimeline_perf' THEN
    RAISE EXCEPTION '計測用 DB（raisetimeline_perf）ではないため中断しました: %', current_database();
  END IF;
END $$;

CREATE EXTENSION IF NOT EXISTS pgcrypto;
CREATE EXTENSION IF NOT EXISTS pg_stat_statements;

BEGIN;

-- 乱数の種を固定し、毎回同じデータにする
SELECT setseed(0.43);

TRUNCATE users, refresh_tokens, posts, likes, comments, follows, post_images RESTART IDENTITY;

-- ユーザ 100 人（perf_001〜perf_100、id は 1〜100）。パスワードは全員 perf-password-1
--   1〜95   普通のユーザ
--   96〜99  休眠ユーザ（いちばん古い 1,000 件の中にしか投稿がない）
--   100     最悪ケースのユーザ（休眠ユーザだけをフォローし、自分は投稿しない）
WITH h AS MATERIALIZED (
  SELECT crypt('perf-password-1', gen_salt('bf', 10)) AS hash
)
INSERT INTO users (username, display_name, email, password_hash, bio, avatar_key, created_at)
SELECT 'perf_' || lpad(i::text, 3, '0'),
       (ARRAY['佐藤花子', '鈴木一郎', '高橋さくら', '田中はなこ', 'Tanaka Ken',
              '伊藤美咲', 'Yamada Taro', '中村あおい', '小林大輔', '加藤ゆい'])[1 + i % 10] || i,
       'perf_' || lpad(i::text, 3, '0') || '@example.com',
       h.hash,
       'パフォーマンステスト用のユーザです',
       CASE WHEN i % 2 = 0 THEN 'avatars/' || i || '/' || md5('avatar' || i) || '.jpg' END,
       now() - interval '400 days'
FROM generate_series(1, 100) AS i, h
ORDER BY i;

-- フォロー 約 3,000。普通・休眠のユーザは 1 人あたり 30 人（自分の id から 3 人おき）
INSERT INTO follows (follower_id, followee_id, created_at)
SELECT u, (u - 1 + k * 3) % 100 + 1, now() - k * interval '1 day'
FROM generate_series(1, 99) AS u, generate_series(1, 30) AS k;
INSERT INTO follows (follower_id, followee_id)
SELECT 100, u FROM generate_series(96, 99) AS u;

-- 投稿 10 万件。5 分おきに約 1 年分（id が大きいほど新しい）。5% は論理削除済み
INSERT INTO posts (user_id, content, created_at, updated_at, deleted_at)
SELECT CASE WHEN i <= 1000 AND i % 10 = 0 THEN 96 + (i / 10) % 4
            ELSE 1 + floor(random() * 95)::bigint END,
       left(repeat('今日はとても良い天気だったので、近所の公園まで散歩に行きました。', 7),
            10 + floor(random() * 190)::int),
       t, t,
       CASE WHEN random() < 0.05 THEN t + interval '1 minute' END
FROM (SELECT i, now() - (100001 - i) * interval '5 minutes' AS t
      FROM generate_series(1, 100000) AS i ORDER BY i) AS p;

-- 画像の行だけを、投稿の 2 割に 1〜4 枚（S3 に実物は置かない）
INSERT INTO post_images (post_id, s3_key, sort_order, width, height, created_at)
SELECT p.id, 'posts/' || p.id || '/' || md5(p.id || '-' || n) || '.jpg', n, 1200, 800, p.created_at
FROM posts p, generate_series(0, (p.id / 5 % 4)::int) AS n
WHERE p.id % 5 = 0;

-- 投稿ごとのいいね数・コメント数。ほとんどは少なく、一部に集中する（指数分布）。
-- 平均は新しい投稿ほど多くし、最新の 1,000 件（よく読まれるページ）は特に多くする
CREATE TEMP TABLE reaction ON COMMIT DROP AS
SELECT id AS post_id, created_at,
       floor(random() * 100)::int AS first_user,
       least(100, round(-ln(1 - random()) * CASE WHEN id > 99000 THEN 40 ELSE 5 + id / 10000.0 END))::int
         AS like_count,
       round(-ln(1 - random()) * CASE WHEN id > 99000 THEN 12 ELSE 1.5 + id * 3 / 100000.0 END)::int
         AS comment_count
FROM (SELECT id, created_at FROM posts ORDER BY id) AS p;

-- いいね 約 100 万件。連続した番号のユーザに割り当て、同じ投稿への重複を避ける
INSERT INTO likes (user_id, post_id, created_at)
SELECT (r.first_user + k) % 100 + 1, r.post_id, r.created_at + k * interval '1 second'
FROM reaction r, generate_series(1, r.like_count) AS k;

-- コメント 約 30 万件。約 3% は論理削除済み
INSERT INTO comments (post_id, user_id, content, created_at, deleted_at)
SELECT r.post_id, (r.first_user + k * 7) % 100 + 1,
       left('とても参考になりました。次の投稿も楽しみにしています！', 8 + (k * 5) % 20),
       r.created_at + k * interval '1 second',
       CASE WHEN (r.post_id + k) % 33 = 0 THEN r.created_at + interval '4 minutes' END
FROM reaction r, generate_series(1, r.comment_count) AS k
ORDER BY r.post_id, k;

COMMIT;

-- 統計情報を最新にし、シード自体の SQL を遅い SQL の集計から除く
VACUUM ANALYZE;
SELECT pg_stat_statements_reset() IS NOT NULL AS stats_reset;

SELECT (SELECT count(*) FROM users)                              AS users,
       (SELECT count(*) FROM posts)                              AS posts,
       (SELECT count(*) FROM posts WHERE deleted_at IS NOT NULL) AS deleted_posts,
       (SELECT count(*) FROM post_images)                        AS post_images,
       (SELECT count(*) FROM likes)                              AS likes,
       (SELECT count(*) FROM comments)                           AS comments,
       (SELECT count(*) FROM follows)                            AS follows,
       (SELECT count(*) FROM refresh_tokens)                     AS refresh_tokens;
