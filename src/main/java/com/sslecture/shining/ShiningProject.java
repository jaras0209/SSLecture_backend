package com.sslecture.shining;

import com.sslecture.user.User;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.DynamicUpdate;

/** 學員的閃耀計畫（database_schema.md 2.8–2.10）：基本資料、信仰清單、專題講座。一位學員一筆。 */
@Entity
@Table(name = "shining_projects")
@Getter
@Setter
@DynamicUpdate
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ShiningProject {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Setter(AccessLevel.NONE)
  @OneToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "student_id", nullable = false, updatable = false)
  private User student;

  @Column(length = 50)
  private String name;

  private LocalDate birthday;

  @Column(name = "church_name", length = 100)
  private String churchName;

  @Column(name = "school_grade", length = 50)
  private String schoolGrade;

  @Column(name = "custom_challenge", length = 200)
  private String customChallenge;

  @OneToMany(
      mappedBy = "project",
      cascade = CascadeType.ALL,
      orphanRemoval = true,
      fetch = FetchType.LAZY)
  private List<ChecklistItem> checklist = new ArrayList<>();

  @Setter(AccessLevel.NONE)
  @Column(name = "created_at", nullable = false, updatable = false)
  private OffsetDateTime createdAt;

  @Column(name = "updated_at", nullable = false)
  private OffsetDateTime updatedAt;

  public ShiningProject(User student, OffsetDateTime now) {
    this.student = student;
    this.createdAt = now;
    this.updatedAt = now;
  }
}
