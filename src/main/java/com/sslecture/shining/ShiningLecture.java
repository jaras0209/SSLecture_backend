package com.sslecture.shining;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 學員登記的專題講座（database_schema.md 2.10），以主題名稱存放（5.3） */
@Entity
@Table(name = "shining_lectures")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ShiningLecture {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Setter(AccessLevel.NONE)
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "shining_project_id", nullable = false, updatable = false)
  private ShiningProject project;

  /** character、coming_of_age */
  @Setter(AccessLevel.NONE)
  @Column(nullable = false, updatable = false, length = 20)
  private String type;

  @Column(name = "theme_name", nullable = false, length = 50)
  private String themeName;

  @Column(name = "speaker_name", length = 50)
  private String speakerName;

  @Column(name = "lecture_date")
  private LocalDate lectureDate;

  @Setter(AccessLevel.NONE)
  @Column(name = "created_at", nullable = false, updatable = false)
  private OffsetDateTime createdAt;

  @Column(name = "updated_at", nullable = false)
  private OffsetDateTime updatedAt;

  public ShiningLecture(ShiningProject project, String type, String themeName, OffsetDateTime now) {
    this.project = project;
    this.type = type;
    this.themeName = themeName;
    this.createdAt = now;
    this.updatedAt = now;
  }
}
