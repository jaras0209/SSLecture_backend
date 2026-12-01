package com.sslecture.feedback;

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

/** 對學員某課程心得的回覆（database_schema.md 2.20）。只新增、不修改。 */
@Entity
@Table(name = "course_feedback")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CourseFeedback {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "student_id", nullable = false, updatable = false)
  private User student;

  @Column(name = "course_id", nullable = false, updatable = false, length = 20)
  private String courseId;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "author_id", nullable = false, updatable = false)
  private User author;

  @Column(nullable = false, updatable = false, length = 1000)
  private String message;

  @Column(name = "created_at", nullable = false, updatable = false)
  private OffsetDateTime createdAt;

  public CourseFeedback(
      User student, String courseId, User author, String message, OffsetDateTime now) {
    this.student = student;
    this.courseId = courseId;
    this.author = author;
    this.message = message;
    this.createdAt = now;
  }
}
