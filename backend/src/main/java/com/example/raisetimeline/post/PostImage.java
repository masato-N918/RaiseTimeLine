package com.example.raisetimeline.post;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.CreationTimestamp;

/** 投稿の画像（post_images テーブル、F04）。画像の本体は S3 にあり、ここにはキーと表示用の幅・高さだけを持つ。 */
@Entity
@Table(name = "post_images")
public class PostImage {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "post_id", nullable = false, updatable = false)
  private Post post;

  @Column(name = "s3_key", nullable = false, updatable = false)
  private String s3Key;

  @Column(name = "sort_order", nullable = false, updatable = false)
  private short sortOrder;

  @Column(nullable = false, updatable = false)
  private int width;

  @Column(nullable = false, updatable = false)
  private int height;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  protected PostImage() {}

  public PostImage(Post post, String s3Key, int sortOrder, int width, int height) {
    this.post = post;
    this.s3Key = s3Key;
    this.sortOrder = (short) sortOrder;
    this.width = width;
    this.height = height;
  }

  /** 投稿の id。投稿本体は読み込まない（外部キーの値だけを使う）。 */
  public Long getPostId() {
    return post.getId();
  }

  public String getS3Key() {
    return s3Key;
  }

  public int getSortOrder() {
    return sortOrder;
  }

  public int getWidth() {
    return width;
  }

  public int getHeight() {
    return height;
  }
}
