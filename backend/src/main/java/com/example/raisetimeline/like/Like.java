package com.example.raisetimeline.like;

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
 * いいね（likes テーブル）。主キー (user_id, post_id) で 1 人 1 投稿 1 回を DB で保証する。
 *
 * <p>登録は {@link LikeRepository#insertIfAbsent} の INSERT ... ON CONFLICT DO NOTHING
 * で行う（冪等）。このエンティティは いいねしたユーザ一覧の読み取りに使う。投稿は ID だけ持つ（Post 側にいいねのコレクションは持たせない。件数は SQL でまとめて数える）。
 */
@Entity
@Table(name = "likes")
public class Like {

  @EmbeddedId private LikeId id;

  @MapsId("userId")
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "user_id")
  private User user;

  @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
  private Instant createdAt;

  protected Like() {}

  public LikeId getId() {
    return id;
  }

  public User getUser() {
    return user;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
