-- F10: フォロー（docs/04_database.md）
-- 主キー (follower_id, followee_id) で二重フォローを、CHECK 制約で自分自身のフォローを DB で防ぐ。解除は物理削除
CREATE TABLE follows (
  follower_id bigint      NOT NULL REFERENCES users(id),
  followee_id bigint      NOT NULL REFERENCES users(id),
  created_at  timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (follower_id, followee_id),
  CHECK (follower_id <> followee_id)
);
-- フォロワー一覧（フォローされた日時の新しい順）・フォロワー数
CREATE INDEX idx_follows_followee ON follows (followee_id, created_at DESC);
-- フォロー中一覧（フォローした日時の新しい順）。主キーでも follower_id で絞れるが、日時順に並べるために作る
CREATE INDEX idx_follows_follower ON follows (follower_id, created_at DESC);
