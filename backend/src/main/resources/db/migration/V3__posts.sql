-- F03/F05/F06: 投稿（docs/04_database.md）
-- 本文の 280「文字」（コードポイント）はアプリで判定する。DB の上限は余裕を持たせる
-- 削除は論理削除（deleted_at）。一覧・件数は部分インデックス（deleted_at IS NULL）で読む
CREATE TABLE posts (
  id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  user_id    bigint        NOT NULL REFERENCES users(id),
  content    varchar(1200) NOT NULL DEFAULT '',
  created_at timestamptz   NOT NULL DEFAULT now(),
  updated_at timestamptz   NOT NULL DEFAULT now(),
  edited_at  timestamptz,
  deleted_at timestamptz
);

-- 「すべて」タイムライン・新着件数
CREATE INDEX idx_posts_active ON posts (id DESC) WHERE deleted_at IS NULL;
-- 「フォロー中」タイムライン、プロフィールの投稿一覧・投稿数
CREATE INDEX idx_posts_user_active ON posts (user_id, id DESC) WHERE deleted_at IS NULL;
