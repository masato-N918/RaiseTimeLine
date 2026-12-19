-- F12: ユーザ検索（docs/04_database.md）
-- '%hana%' のような前後に % が付く部分一致は B-tree インデックスが使えないので、
-- pg_trgm（文字列を3文字ずつに区切って索引にする拡張）の GIN インデックスを使う。
-- 検索は lower(...) LIKE で行うので、式インデックスも lower(...) にそろえる
CREATE EXTENSION IF NOT EXISTS pg_trgm;
CREATE INDEX idx_users_username_trgm     ON users USING gin (lower(username) gin_trgm_ops);
CREATE INDEX idx_users_display_name_trgm ON users USING gin (lower(display_name) gin_trgm_ops);
