package com.example.raisetimeline.post;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * 投稿の取得。削除済み（deleted_at あり）は返さない。投稿者は JOIN FETCH で同じ SQL で取る（N+1 を避ける／NFR-12）。
 *
 * <p>カーソルの有無で 2 つのメソッドに分けている（{@code :cursor IS NULL OR ...} と書くと、PostgreSQL がパラメータの型を
 * 決められずエラーになることがあるため）。
 */
public interface PostRepository extends JpaRepository<Post, Long> {

  @Query("select p from Post p join fetch p.author where p.id = :id and p.deletedAt is null")
  Optional<Post> findActiveById(@Param("id") long id);

  /** 有効な（削除されていない）投稿があるか。いいね・コメントの前の存在確認に使う（投稿者は読まない）。 */
  @Query("select count(p) > 0 from Post p where p.id = :id and p.deletedAt is null")
  boolean existsActiveById(@Param("id") long id);

  /** 「すべて」タイムラインの先頭ページ（新しい順）。 */
  @Query("select p from Post p join fetch p.author where p.deletedAt is null order by p.id desc")
  List<Post> findLatest(Limit limit);

  /** 「すべて」タイムラインの続き（カーソルより古い投稿）。 */
  @Query(
      "select p from Post p join fetch p.author"
          + " where p.deletedAt is null and p.id < :cursor order by p.id desc")
  List<Post> findOlderThan(@Param("cursor") long cursor, Limit limit);

  /** 「フォロー中」タイムライン（F06）の先頭ページ。自分の投稿とフォロー中ユーザの投稿（新しい順）。 */
  @Query(
      "select p from Post p join fetch p.author where p.deletedAt is null"
          + " and (p.author.id = :viewerId or p.author.id in"
          + "      (select f.id.followeeId from Follow f where f.id.followerId = :viewerId))"
          + " order by p.id desc")
  List<Post> findFollowingLatest(@Param("viewerId") long viewerId, Limit limit);

  /** 「フォロー中」タイムラインの続き（カーソルより古い投稿）。 */
  @Query(
      "select p from Post p join fetch p.author where p.deletedAt is null and p.id < :cursor"
          + " and (p.author.id = :viewerId or p.author.id in"
          + "      (select f.id.followeeId from Follow f where f.id.followerId = :viewerId))"
          + " order by p.id desc")
  List<Post> findFollowingOlderThan(
      @Param("viewerId") long viewerId, @Param("cursor") long cursor, Limit limit);

  /** ユーザの投稿一覧（F09）の先頭ページ（新しい順）。idx_posts_user_active を使う。 */
  @Query(
      "select p from Post p join fetch p.author"
          + " where p.author.id = :authorId and p.deletedAt is null order by p.id desc")
  List<Post> findLatestByAuthor(@Param("authorId") long authorId, Limit limit);

  /** ユーザの投稿一覧（F09）の続き（カーソルより古い投稿）。 */
  @Query(
      "select p from Post p join fetch p.author"
          + " where p.author.id = :authorId and p.deletedAt is null and p.id < :cursor"
          + " order by p.id desc")
  List<Post> findOlderByAuthor(
      @Param("authorId") long authorId, @Param("cursor") long cursor, Limit limit);

  /** プロフィールの投稿数（F09）。削除済みは数えない。 */
  @Query("select count(p) from Post p where p.author.id = :authorId and p.deletedAt is null")
  long countActiveByAuthor(@Param("authorId") long authorId);

  /** 新着件数用。最新の有効な投稿の id と投稿者 id（新しい順）。users との JOIN はしない。 */
  @Query(
      "select new com.example.raisetimeline.post.LatestPost(p.id, p.author.id)"
          + " from Post p where p.deletedAt is null order by p.id desc")
  List<LatestPost> findLatestActive(Limit limit);

  /**
   * 投稿 ID のリストについて、いいね数・コメント数・viewerId がいいね済みかを 1 本の SQL でまとめて取得する。
   *
   * <p>投稿 1 件ごとに件数を数えると、タイムライン 20 件で 20 本以上の SQL が発行される（N+1 問題）。投稿 ID の IN 句でまとめることで、件数の取得は何件でも 1
   * 本になる（NFR-12、docs/04_database.md 5章 ②）。削除済みのコメントは数えない。
   */
  @Query(
      value =
          """
          SELECT p.id AS "postId",
                 (SELECT count(*) FROM likes l WHERE l.post_id = p.id) AS "likeCount",
                 (SELECT count(*) FROM comments c
                   WHERE c.post_id = p.id AND c.deleted_at IS NULL) AS "commentCount",
                 EXISTS (SELECT 1 FROM likes l
                          WHERE l.post_id = p.id AND l.user_id = :viewerId) AS "likedByMe"
          FROM posts p
          WHERE p.id IN (:ids)
          """,
      nativeQuery = true)
  List<PostStats> findStats(@Param("ids") Collection<Long> ids, @Param("viewerId") long viewerId);
}
