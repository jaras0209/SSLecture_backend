package com.sslecture.audit;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface AuditRepository extends JpaRepository<AuditEntry, Long> {

  /** 新的在前；{@code action}、{@code username}（執行者或受影響的帳號）為 null 時不篩選 */
  @Query(
      """
      select e from AuditEntry e
      where (:action is null or e.action = :action)
        and (:username is null or e.actor = :username or e.target = :username)
      order by e.createdAt desc, e.id desc
      """)
  Page<AuditEntry> search(AuditAction action, String username, Pageable pageable);
}
