package com.example.raisetimeline.post;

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

  /** 「すべて」タイムラインの先頭ページ（新しい順）。 */
  @Query("select p from Post p join fetch p.author where p.deletedAt is null order by p.id desc")
  List<Post> findLatest(Limit limit);

  /** 「すべて」タイムラインの続き（カーソルより古い投稿）。 */
  @Query(
      "select p from Post p join fetch p.author"
          + " where p.deletedAt is null and p.id < :cursor order by p.id desc")
  List<Post> findOlderThan(@Param("cursor") long cursor, Limit limit);

  /** 新着件数用。最新の有効な投稿の id と投稿者 id（新しい順）。users との JOIN はしない。 */
  @Query(
      "select new com.example.raisetimeline.post.LatestPost(p.id, p.author.id)"
          + " from Post p where p.deletedAt is null order by p.id desc")
  List<LatestPost> findLatestActive(Limit limit);
}
