package com.example.raisetimeline.auth;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

  /** 同じトークンでの refresh が同時に来ても二重にローテーションしないよう、行ロックをかけて取得する。 */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT t FROM RefreshToken t JOIN FETCH t.user WHERE t.tokenHash = :tokenHash")
  Optional<RefreshToken> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

  /** 同じ family（同じログインから続くトークン）をまとめて失効する。 */
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      "UPDATE RefreshToken t SET t.revokedAt = :now"
          + " WHERE t.familyId = :familyId AND t.revokedAt IS NULL")
  int revokeFamily(@Param("familyId") UUID familyId, @Param("now") Instant now);
}
