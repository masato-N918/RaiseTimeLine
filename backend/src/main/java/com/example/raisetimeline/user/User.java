package com.example.raisetimeline.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/** ユーザ（users テーブル）。username・email は小文字で保存する。 */
@Entity
@Table(name = "users")
public class User {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, updatable = false, length = 15)
  private String username;

  @Column(name = "display_name", nullable = false, length = 50)
  private String displayName;

  @Column(nullable = false, length = 255)
  private String email;

  @Column(name = "password_hash", nullable = false, length = 100)
  private String passwordHash;

  @Column(nullable = false, length = 160)
  private String bio = "";

  @Column(name = "avatar_key")
  private String avatarKey;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected User() {}

  public User(String username, String displayName, String email, String passwordHash) {
    this.username = username;
    this.displayName = displayName;
    this.email = email;
    this.passwordHash = passwordHash;
  }

  /** 表示名・自己紹介を変える（F09）。値のチェックは呼び出し元（リクエストの入力チェック）で済ませておく。 */
  public void updateProfile(String displayName, String bio) {
    this.displayName = displayName;
    this.bio = bio;
  }

  /** アイコンを変える（F09）。key は保存済みの画像の S3 キー、null なら既定のアイコンに戻す。 */
  public void changeAvatar(String avatarKey) {
    this.avatarKey = avatarKey;
  }

  public Long getId() {
    return id;
  }

  public String getUsername() {
    return username;
  }

  public String getDisplayName() {
    return displayName;
  }

  public String getEmail() {
    return email;
  }

  public String getPasswordHash() {
    return passwordHash;
  }

  public String getBio() {
    return bio;
  }

  public String getAvatarKey() {
    return avatarKey;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }
}
