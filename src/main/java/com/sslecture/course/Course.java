package com.sslecture.course;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 課程（database_schema.md 2.3）。由 Liquibase 種子資料建立，API 只供讀取。 */
@Entity
@Table(name = "courses")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Course {

  @Id
  @Column(length = 20)
  private String id;

  @Column(nullable = false, length = 100)
  private String title;

  /** {@code bible} 或 {@code lecture} */
  @Column(nullable = false, length = 20)
  private String category;

  @Column(columnDefinition = "TEXT")
  private String description;

  @Column(name = "cover_color", length = 200)
  private String coverColor;

  @Column(name = "duration_seconds", nullable = false)
  private int durationSeconds;

  @Column(name = "sort_order", nullable = false)
  private int sortOrder;

  @Column(name = "is_active", nullable = false)
  private boolean active;
}
