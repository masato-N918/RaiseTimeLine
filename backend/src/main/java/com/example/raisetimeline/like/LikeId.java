package com.example.raisetimeline.like;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;

/** likes テーブルの複合主キー (user_id, post_id)。 */
@Embeddable
public record LikeId(
    @Column(name = "user_id", nullable = false) Long userId,
    @Column(name = "post_id", nullable = false) Long postId)
    implements Serializable {}
