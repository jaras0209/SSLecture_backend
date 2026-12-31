package com.sslecture.auth.session;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

  @EntityGraph(attributePaths = "user")
  Optional<RefreshToken> findByTokenHash(String tokenHash);

  /** 每個請求驗證 Access Token 時使用：一次讀出工作階段與使用者。 */
  @EntityGraph(attributePaths = "user")
  Optional<RefreshToken> findWithUserById(UUID id);

  /** 換發時順延閒置期限；只更新這兩欄，且只在尚未撤銷時（回傳 0 表示已撤銷） */
  @Modifying
  @Query(
      """
      update RefreshToken t set t.lastUsedAt = :now, t.expiresAt = :expiresAt
      where t.id = :id and t.revoked = false
      """)
  int touch(UUID id, OffsetDateTime now, OffsetDateTime expiresAt);

  /** 這些帳號最後一次使用的時間：{@code [帳號 id, 時間]}，沒有工作階段的帳號不列出 */
  @Query(
      """
      select t.user.id, max(t.lastUsedAt) from RefreshToken t
      where t.user.id in :userIds and t.lastUsedAt is not null group by t.user.id
      """)
  List<Object[]> findLastUsed(Collection<UUID> userIds);

  /** 登出：撤銷一個工作階段 */
  @Modifying
  @Query("update RefreshToken t set t.revoked = true where t.id = :id")
  int revoke(UUID id);

  @Modifying
  @Query(
      """
      update RefreshToken t set t.revoked = true
      where t.user.id = :userId and t.id <> :keepId and t.revoked = false
      """)
  int revokeOthers(UUID userId, UUID keepId);

  @Modifying
  @Query(
      "update RefreshToken t set t.revoked = true where t.user.id = :userId and t.revoked = false")
  int revokeAll(UUID userId);

  @Modifying
  @Query("delete from RefreshToken t where t.expiresAt < :before")
  int deleteExpiredBefore(OffsetDateTime before);
}
