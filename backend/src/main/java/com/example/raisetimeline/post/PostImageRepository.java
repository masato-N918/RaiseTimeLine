package com.example.raisetimeline.post;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PostImageRepository extends JpaRepository<PostImage, Long> {

  /** 投稿の一覧の画像を 1 本の SQL でまとめて取る（N+1 を避ける、docs/04_database.md 5章 ③）。 */
  @Query("select i from PostImage i where i.post.id in :postIds order by i.post.id, i.sortOrder")
  List<PostImage> findByPostIds(@Param("postIds") Collection<Long> postIds);

  @Query("select count(i) > 0 from PostImage i where i.post.id = :postId")
  boolean existsByPostId(@Param("postId") long postId);
}
