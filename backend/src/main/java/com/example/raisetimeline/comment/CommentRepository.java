package com.example.raisetimeline.comment;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * コメントの取得。削除済み（deleted_at あり）は返さず、数えない。
 *
 * <p>一覧はコメントした人を JOIN FETCH で同じ SQL で取る（N+1 を避ける／NFR-12）。カーソルの有無で 2 つのメソッドに分けている （PostRepository
 * と同じ理由）。
 */
public interface CommentRepository extends JpaRepository<Comment, Long> {

  /** 有効なコメント。親の投稿が削除済みなら返さない。本人チェックに使う投稿者も同じ SQL で取る。 */
  @Query(
      "select c from Comment c join fetch c.author join c.post p"
          + " where c.id = :id and c.deletedAt is null and p.deletedAt is null")
  Optional<Comment> findActiveById(@Param("id") long id);

  /** コメント一覧の先頭ページ（古い順）。 */
  @Query(
      "select c from Comment c join fetch c.author"
          + " where c.post.id = :postId and c.deletedAt is null order by c.id asc")
  List<Comment> findOldestByPostId(@Param("postId") long postId, Limit limit);

  /** コメント一覧の続き（カーソルより新しいコメント）。 */
  @Query(
      "select c from Comment c join fetch c.author"
          + " where c.post.id = :postId and c.deletedAt is null and c.id > :cursor"
          + " order by c.id asc")
  List<Comment> findNewerByPostId(
      @Param("postId") long postId, @Param("cursor") long cursor, Limit limit);

  @Query("select count(c) from Comment c where c.post.id = :postId and c.deletedAt is null")
  long countActiveByPostId(@Param("postId") long postId);
}
