-- F04: 投稿画像（docs/04_database.md）。画像の本体は S3 に置き、ここにはキー（保存場所）だけを持つ
CREATE TABLE post_images (
  id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  post_id    bigint       NOT NULL REFERENCES posts(id) ON DELETE CASCADE,
  s3_key     varchar(255) NOT NULL,
  sort_order smallint     NOT NULL CHECK (sort_order BETWEEN 0 AND 3),
  width      int          NOT NULL,
  height     int          NOT NULL,
  created_at timestamptz  NOT NULL DEFAULT now(),
  -- 投稿の画像をまとめて読むインデックスも兼ねる
  UNIQUE (post_id, sort_order)
);
