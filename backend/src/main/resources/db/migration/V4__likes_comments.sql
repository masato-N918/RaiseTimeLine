-- F07/F08: いいね・コメント（docs/04_database.md）
-- いいね数・コメント数は posts にカウンタを持たず、表示のたびに投稿 ID のリストでまとめて数える（方式A）

-- いいね。主キー (user_id, post_id) で二重いいねを DB で防ぐ。取り消しは物理削除
CREATE TABLE likes (
  user_id    bigint      NOT NULL REFERENCES users(id),
  post_id    bigint      NOT NULL REFERENCES posts(id) ON DELETE CASCADE,
  created_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (user_id, post_id)
);
-- いいね数の集計、いいねしたユーザ一覧（新しい順）
CREATE INDEX idx_likes_post ON likes (post_id, created_at DESC);

-- コメント。削除は論理削除（deleted_at）
CREATE TABLE comments (
  id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  post_id    bigint        NOT NULL REFERENCES posts(id) ON DELETE CASCADE,
  user_id    bigint        NOT NULL REFERENCES users(id),
  content    varchar(1200) NOT NULL,
  created_at timestamptz   NOT NULL DEFAULT now(),
  deleted_at timestamptz
);
-- コメント一覧（古い順）、コメント数
CREATE INDEX idx_comments_post_active ON comments (post_id, id) WHERE deleted_at IS NULL;
