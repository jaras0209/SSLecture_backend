package com.sslecture.feedback;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 學員已讀到某課程的哪一則回覆（database_schema.md 2.21）：記的是那則回覆的 {@code created_at}，不是讀的時間，
 * 伺服器與瀏覽器的時鐘不一致也不會漏掉或重複提醒。
 */
@Entity
@Table(name = "course_feedback_reads")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FeedbackRead {

  @EmbeddedId private Key id;

  @Setter
  @Column(name = "seen_up_to", nullable = false)
  private OffsetDateTime seenUpTo;

  public FeedbackRead(UUID studentId, String courseId, OffsetDateTime seenUpTo) {
    this.id = new Key(studentId, courseId);
    this.seenUpTo = seenUpTo;
  }

  @Embeddable
  @Getter
  @NoArgsConstructor(access = AccessLevel.PROTECTED)
  public static class Key implements Serializable {
    @Column(name = "student_id")
    private UUID studentId;

    @Column(name = "course_id", length = 20)
    private String courseId;

    public Key(UUID studentId, String courseId) {
      this.studentId = studentId;
      this.courseId = courseId;
    }

    @Override
    public boolean equals(Object o) {
      return o instanceof Key k
          && java.util.Objects.equals(studentId, k.studentId)
          && java.util.Objects.equals(courseId, k.courseId);
    }

    @Override
    public int hashCode() {
      return java.util.Objects.hash(studentId, courseId);
    }
  }
}
