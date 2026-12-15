package com.example.raisetimeline.follow;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * フォローの登録・解除・一覧・件数。
 *
 * <p>一覧は相手のユーザを JOIN FETCH で同じ SQL で取る（N+1 を避ける／NFR-12）。カーソルの有無で 2 つのメソッドに分けている（PostRepository
 * と同じ理由）。
 */
public interface FollowRepository extends JpaRepository<Follow, FollowId> {

  /**
   * フォローする。すでにフォローしていれば何もしない（冪等）。同時に 2 回来ても、主キーの一意制約により行は 1 行だけになる。
   *
   * @return 登録した行数（0 ならフォロー済みだった）
   */
  @Modifying
  @Query(
      value =
          "INSERT INTO follows (follower_id, followee_id) VALUES (:followerId, :followeeId)"
              + " ON CONFLICT (follower_id, followee_id) DO NOTHING",
      nativeQuery = true)
  int insertIfAbsent(@Param("followerId") long followerId, @Param("followeeId") long followeeId);

  /** フォローを解除する。フォローしていなければ何もしない（冪等）。 */
  @Modifying
  @Query(
      "delete from Follow f where f.id.followerId = :followerId and f.id.followeeId = :followeeId")
  int deleteByIds(@Param("followerId") long followerId, @Param("followeeId") long followeeId);

  @Query("select count(f) from Follow f where f.id.followeeId = :userId")
  long countFollowers(@Param("userId") long userId);

  @Query(
      "select count(f) > 0 from Follow f"
          + " where f.id.followerId = :followerId and f.id.followeeId = :followeeId")
  boolean existsByIds(@Param("followerId") long followerId, @Param("followeeId") long followeeId);

  /** フォロワー一覧の先頭ページ（フォローされた日時の新しい順。同じ日時ならユーザ id の大きい順）。 */
  @Query(
      "select f from Follow f join fetch f.follower where f.id.followeeId = :userId"
          + " order by f.createdAt desc, f.id.followerId desc")
  List<Follow> findLatestFollowers(@Param("userId") long userId, Limit limit);

  /** フォロワー一覧の続き（カーソル (createdAt, followerId) より後ろ）。 */
  @Query(
      "select f from Follow f join fetch f.follower where f.id.followeeId = :userId"
          + " and (f.createdAt < :createdAt"
          + "      or (f.createdAt = :createdAt and f.id.followerId < :id))"
          + " order by f.createdAt desc, f.id.followerId desc")
  List<Follow> findOlderFollowers(
      @Param("userId") long userId,
      @Param("createdAt") Instant createdAt,
      @Param("id") long id,
      Limit limit);

  /** フォロー中一覧の先頭ページ（フォローした日時の新しい順。同じ日時ならユーザ id の大きい順）。 */
  @Query(
      "select f from Follow f join fetch f.followee where f.id.followerId = :userId"
          + " order by f.createdAt desc, f.id.followeeId desc")
  List<Follow> findLatestFollowing(@Param("userId") long userId, Limit limit);

  /** フォロー中一覧の続き（カーソル (createdAt, followeeId) より後ろ）。 */
  @Query(
      "select f from Follow f join fetch f.followee where f.id.followerId = :userId"
          + " and (f.createdAt < :createdAt"
          + "      or (f.createdAt = :createdAt and f.id.followeeId < :id))"
          + " order by f.createdAt desc, f.id.followeeId desc")
  List<Follow> findOlderFollowing(
      @Param("userId") long userId,
      @Param("createdAt") Instant createdAt,
      @Param("id") long id,
      Limit limit);

  /** viewerId がフォローしているユーザの id（「フォロー中」タイムラインの新着件数で使う）。 */
  @Query("select f.id.followeeId from Follow f where f.id.followerId = :viewerId")
  List<Long> findFolloweeIds(@Param("viewerId") long viewerId);

  /** ユーザ id のリストについて、viewerId から見たフォロー関係を 1 本の SQL でまとめて取得する（ユーザ一覧で 1 人ずつ調べると N+1 になる）。 */
  @Query(
      value =
          """
          SELECT u.id AS "userId",
                 EXISTS (SELECT 1 FROM follows f
                          WHERE f.follower_id = :viewerId AND f.followee_id = u.id) AS "following",
                 EXISTS (SELECT 1 FROM follows f
                          WHERE f.follower_id = u.id AND f.followee_id = :viewerId) AS "followedBy"
          FROM users u
          WHERE u.id IN (:ids)
          """,
      nativeQuery = true)
  List<FollowRelation> findRelations(
      @Param("ids") Collection<Long> ids, @Param("viewerId") long viewerId);

  /** プロフィール用：userId のフォロー数・フォロワー数と、viewerId との関係を 1 本の SQL で取得する。 */
  @Query(
      value =
          """
          SELECT (SELECT count(*) FROM follows WHERE follower_id = :userId) AS "followingCount",
                 (SELECT count(*) FROM follows WHERE followee_id = :userId) AS "followerCount",
                 EXISTS (SELECT 1 FROM follows
                          WHERE follower_id = :viewerId AND followee_id = :userId) AS "following",
                 EXISTS (SELECT 1 FROM follows
                          WHERE follower_id = :userId AND followee_id = :viewerId) AS "followedBy"
          """,
      nativeQuery = true)
  ProfileFollowStats findProfileStats(
      @Param("userId") long userId, @Param("viewerId") long viewerId);
}
