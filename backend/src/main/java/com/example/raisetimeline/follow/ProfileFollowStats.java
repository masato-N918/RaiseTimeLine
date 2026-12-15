package com.example.raisetimeline.follow;

/** プロフィールに出すフォロー数・フォロワー数と、見ている人との関係（{@link FollowRepository#findProfileStats} の結果）。 */
public interface ProfileFollowStats {

  long getFollowingCount();

  long getFollowerCount();

  boolean getFollowing();

  boolean getFollowedBy();
}
