-- F02: リフレッシュトークン（docs/04_database.md）
-- トークンそのものは保存せず、SHA-256 のハッシュ（16進64文字）だけを保存する
-- family_id：ログイン1回ごとに採番し、ローテーションで発行したトークンにも引き継ぐ（再利用検知でまとめて失効する単位）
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
CREATE INDEX refresh_tokens_user_id_idx ON refresh_tokens (user_id);
