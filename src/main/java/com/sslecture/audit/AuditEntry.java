package com.sslecture.audit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.Map;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** 一筆管理操作紀錄（database_schema.md 2.23）。只新增，不修改、不刪除。 */
@Entity
@Table(name = "audit_log")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AuditEntry {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  /** 執行的帳號（帳號名稱不會重複使用，停用後仍看得出是誰） */
  @Column(nullable = false, length = 30, updatable = false)
  private String actor;

  @Column(nullable = false, updatable = false)
  private AuditAction action;

  /** 受影響的帳號；邀請碼的操作為 null */
  @Column(length = 30, updatable = false)
  private String target;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(updatable = false)
  private Map<String, Object> detail;

  @Column(name = "created_at", nullable = false, updatable = false)
  private OffsetDateTime createdAt;

  AuditEntry(
      String actor,
      AuditAction action,
      String target,
      Map<String, Object> detail,
      OffsetDateTime createdAt) {
    this.actor = actor;
    this.action = action;
    this.target = target;
    this.detail = detail;
    this.createdAt = createdAt;
  }
}
