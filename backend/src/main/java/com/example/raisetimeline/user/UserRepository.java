package com.example.raisetimeline.user;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * ユーザの取得とユーザ検索（F12）。
 *
 * <p>検索は username・display_name の大文字小文字を区別しない部分一致。{@code lower(...)} に pg_trgm の GIN インデックスがある（V7）。
 * :keyword は {@link UserSearchKeyword#value()}（小文字）、:pattern は {@link
 * UserSearchKeyword#likeEscaped()}。並び順は「順位（0: username 完全一致、1: 前方一致、2: その他）→ username」で、{@link
 * UserSearchKeyword#rankOf} と同じ規則。カーソルの有無で 2 つのメソッドに分けている（PostRepository と同じ理由）。
 */
public interface UserRepository extends JpaRepository<User, Long> {

  String SEARCH_WHERE =
      " WHERE (lower(u.username) LIKE '%' || :pattern || '%' ESCAPE '\\'"
          + " OR lower(u.display_name) LIKE '%' || :pattern || '%' ESCAPE '\\')";

  String SEARCH_RANK =
      " CASE WHEN lower(u.username) = :keyword THEN 0"
          + " WHEN lower(u.username) LIKE :pattern || '%' ESCAPE '\\' THEN 1"
          + " ELSE 2 END";

  String SEARCH_ORDER = " ORDER BY" + SEARCH_RANK + ", u.username LIMIT :limit";

  Optional<User> findByEmail(String email);

  Optional<User> findByUsername(String username);

  boolean existsByUsername(String username);

  boolean existsByEmail(String email);

  /** ユーザ検索の先頭ページ。 */
  @Query(value = "SELECT u.* FROM users u" + SEARCH_WHERE + SEARCH_ORDER, nativeQuery = true)
  List<User> searchFirst(
      @Param("keyword") String keyword,
      @Param("pattern") String pattern,
      @Param("limit") int limit);

  /** ユーザ検索の続き（カーソル (順位, username) より後ろ。行値の比較で書く）。 */
  @Query(
      value =
          "SELECT u.* FROM users u"
              + SEARCH_WHERE
              + " AND ("
              + SEARCH_RANK
              + ", u.username) > (:rank, :username)"
              + SEARCH_ORDER,
      nativeQuery = true)
  List<User> searchAfter(
      @Param("keyword") String keyword,
      @Param("pattern") String pattern,
      @Param("rank") int rank,
      @Param("username") String username,
      @Param("limit") int limit);
}
