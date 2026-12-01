package com.sslecture.booking;

import com.sslecture.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.DynamicUpdate;

/** 一位學員在一場預約的出席與回饋（database_schema.md 2.18），以（場次, 學員）識別。 */
@Entity
@Table(name = "booking_attendees")
@Getter
@Setter
@DynamicUpdate
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BookingAttendee {

  @EmbeddedId private Key id;

  @Setter(AccessLevel.NONE)
  @MapsId("studentId")
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "student_id")
  private User student;

  /** invited、attended、absent */
  @Column(name = "attendance_status", nullable = false, length = 20)
  private String attendanceStatus = "invited";

  @Column(name = "student_feedback", length = 1000)
  private String studentFeedback;

  @Column(name = "teacher_feedback", length = 1000)
  private String teacherFeedback;

  @Column(name = "feedback_at")
  private OffsetDateTime feedbackAt;

  @Column(name = "linked_listen_session_id")
  private UUID linkedListenSessionId;

  @Setter(AccessLevel.NONE)
  @Column(name = "created_at", nullable = false, updatable = false)
  private OffsetDateTime createdAt;

  @Column(name = "updated_at", nullable = false)
  private OffsetDateTime updatedAt;

  public BookingAttendee(UUID sessionId, User student, OffsetDateTime now) {
    this.id = new Key(sessionId, student.getId());
    this.student = student;
    this.createdAt = now;
    this.updatedAt = now;
  }

  @Embeddable
  @Getter
  @NoArgsConstructor(access = AccessLevel.PROTECTED)
  public static class Key implements Serializable {
    @Column(name = "session_id")
    private UUID sessionId;

    @Column(name = "student_id")
    private UUID studentId;

    public Key(UUID sessionId, UUID studentId) {
      this.sessionId = sessionId;
      this.studentId = studentId;
    }

    @Override
    public boolean equals(Object o) {
      return o instanceof Key k
          && Objects.equals(sessionId, k.sessionId)
          && Objects.equals(studentId, k.studentId);
    }

    @Override
    public int hashCode() {
      return Objects.hash(sessionId, studentId);
    }
  }
}
