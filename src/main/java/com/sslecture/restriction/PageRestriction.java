package com.sslecture.restriction;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 管理員對某個帳號關閉的頁面（database_schema.md 2.12） */
@Entity
@Table(name = "page_restrictions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PageRestriction {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "user_id", nullable = false, updatable = false)
  private UUID userId;

  @Column(name = "page_path", nullable = false, updatable = false, length = 100)
  private String pagePath;

  public PageRestriction(UUID userId, String pagePath) {
    this.userId = userId;
    this.pagePath = pagePath;
  }
}
