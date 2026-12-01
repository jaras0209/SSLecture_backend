package com.sslecture.stats;

import com.sslecture.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 教師某年度填報的教學人次（database_schema.md 2.16）。一位教師一年一筆 */
@Entity
@Table(name = "teaching_stats")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TeachingStat {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Setter(AccessLevel.NONE)
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "teacher_id", nullable = false, updatable = false)
  private User teacher;

  @Setter(AccessLevel.NONE)
  @Column(nullable = false, updatable = false)
  private short year;

  @Column(name = "one_on_one_30", nullable = false)
  private int oneOnOne30;

  @Column(name = "one_to_many_30", nullable = false)
  private int oneToMany30;

  @Column(name = "one_on_one_shining", nullable = false)
  private int oneOnOneShining;

  @Column(name = "one_to_many_shining", nullable = false)
  private int oneToManyShining;

  @Column(name = "submitted_at")
  private OffsetDateTime submittedAt;

  @Setter(AccessLevel.NONE)
  @Column(name = "created_at", nullable = false, updatable = false)
  private OffsetDateTime createdAt;

  @Column(name = "updated_at", nullable = false)
  private OffsetDateTime updatedAt;

  public TeachingStat(User teacher, short year, OffsetDateTime now) {
    this.teacher = teacher;
    this.year = year;
    this.createdAt = now;
    this.updatedAt = now;
  }
}
