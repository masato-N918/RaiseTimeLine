-- F01/F02: ユーザ（docs/04_database.md）
-- username・email はアプリ側で小文字にそろえて保存する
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
