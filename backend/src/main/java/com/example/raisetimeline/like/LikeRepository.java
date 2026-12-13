package com.example.raisetimeline.like;

import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * いいねの登録・取り消し・一覧。
 *
 * <p>一覧はユーザを JOIN FETCH で同じ SQL で取る（N+1 を避ける／NFR-12）。カーソルの有無で 2 つのメソッドに分けている（PostRepository と同じ理由）。
 */
public interface LikeRepository extends JpaRepository<Like, LikeId> {

  /**
   * いいねを登録する。すでにあれば何もしない（冪等）。2 つのリクエストが同時に来ても、主キーの一意制約により行は 1 行だけになる。
   *
   * @return 登録した行数（0 ならいいね済みだった）
   */
  @Modifying
  @Query(
      value =
          "INSERT INTO likes (user_id, post_id) VALUES (:userId, :postId)"
              + " ON CONFLICT (user_id, post_id) DO NOTHING",
      nativeQuery = true)
  int insertIfAbsent(@Param("userId") long userId, @Param("postId") long postId);

  /** いいねを取り消す。なければ何もしない（冪等）。 */
  @Modifying
  @Query("delete from Like l where l.id.userId = :userId and l.id.postId = :postId")
  int deleteByUserIdAndPostId(@Param("userId") long userId, @Param("postId") long postId);

  @Query("select count(l) from Like l where l.id.postId = :postId")
  long countByPostId(@Param("postId") long postId);

  /** いいねしたユーザ一覧の先頭ページ（いいねした日時の新しい順。同じ日時ならユーザ id の大きい順）。 */
  @Query(
      "select l from Like l join fetch l.user where l.id.postId = :postId"
          + " order by l.createdAt desc, l.id.userId desc")
  List<Like> findLatestByPostId(@Param("postId") long postId, Limit limit);

  /** いいねしたユーザ一覧の続き（カーソル (createdAt, userId) より後ろ）。 */
  @Query(
      "select l from Like l join fetch l.user where l.id.postId = :postId"
          + " and (l.createdAt < :createdAt"
          + "      or (l.createdAt = :createdAt and l.id.userId < :userId))"
          + " order by l.createdAt desc, l.id.userId desc")
  List<Like> findOlderByPostId(
      @Param("postId") long postId,
      @Param("createdAt") Instant createdAt,
      @Param("userId") long userId,
      Limit limit);
}
