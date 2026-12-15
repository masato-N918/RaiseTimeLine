package com.example.raisetimeline.follow;

/** 表示するユーザ 1 人と、見ている人との関係（{@link FollowRepository#findRelations} の結果）。 */
public interface FollowRelation {

  long getUserId();

  /** 見ている人がこのユーザをフォローしている。 */
  boolean getFollowing();

  /** このユーザが見ている人をフォローしている。 */
  boolean getFollowedBy();
}
