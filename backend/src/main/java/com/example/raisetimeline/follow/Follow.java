package com.example.raisetimeline.follow;

import com.example.raisetimeline.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * フォロー（follows テーブル）。follower（フォローする人）が followee（フォローされる人）をフォローしている。
 *
 * <p>登録は {@link FollowRepository#insertIfAbsent} の INSERT ... ON CONFLICT DO NOTHING
 * で行う（冪等）。このエンティティはフォロー中一覧・フォロワー一覧の読み取りに使う。
 */
@Entity
@Table(name = "follows")
public class Follow {

  @EmbeddedId private FollowId id;

  @MapsId("followerId")
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "follower_id")
  private User follower;

  @MapsId("followeeId")
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "followee_id")
  private User followee;

  @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
  private Instant createdAt;

  protected Follow() {}

  public FollowId getId() {
    return id;
  }

  public User getFollower() {
    return follower;
  }

  public User getFollowee() {
    return followee;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
