package com.example.raisetimeline.follow;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;

/** follows テーブルの複合主キー (follower_id, followee_id)。 */
@Embeddable
public record FollowId(
    @Column(name = "follower_id", nullable = false) Long followerId,
    @Column(name = "followee_id", nullable = false) Long followeeId)
    implements Serializable {}
