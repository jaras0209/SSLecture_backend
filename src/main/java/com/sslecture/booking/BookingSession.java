package com.sslecture.booking;

import com.sslecture.church.Church;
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
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * 預約場次（database_schema.md 2.17）：教師為學員安排的一堂課。時間為牆上時間換成的時刻（5.14）； {@code created_at}、{@code
 * updated_at} 由程式以同一個時鐘寫入，資料庫的 CHECK 拿時間與它們比較（5.17）。
 */
@Entity
@Table(name = "booking_sessions")
@Getter
@Setter
@DynamicUpdate
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BookingSession {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Setter(AccessLevel.NONE)
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "teacher_id", nullable = false, updatable = false)
  private User teacher;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "church_id")
  private Church church;

  @Column(name = "course_id", length = 20)
  private String courseId;

  @Column(name = "course_title", nullable = false, length = 200)
  private String courseTitle;

  @Column(name = "lecturer_id")
  private UUID lecturerId;

  @Column(name = "lecturer_name", nullable = false, length = 50)
  private String lecturerName;

  @Column(name = "lecturer_title", nullable = false, length = 30)
  private String lecturerTitle = "";

  @Column(name = "proposed_at", nullable = false)
  private OffsetDateTime proposedAt;

  @Column(name = "confirmed_at")
  private OffsetDateTime confirmedAt;

  @Column(name = "duration_minutes")
  private Short durationMinutes;

  /** pending、confirmed、completed、cancelled */
  @Column(nullable = false, length = 20)
  private String status = "pending";

  @Column(name = "cancel_reason", length = 500)
  private String cancelReason;

  @Column(name = "teacher_session_notes", length = 2000)
  private String teacherSessionNotes;

  @Column(name = "is_group_session", nullable = false)
  private boolean groupSession;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "prep_scriptures", nullable = false)
  private List<String> prepScriptures = new ArrayList<>();

  @Column(name = "prep_reading_notes", length = 2000)
  private String prepReadingNotes;

  @Column(name = "prep_materials", length = 500)
  private String prepMaterials;

  @Setter(AccessLevel.NONE)
  @Column(name = "created_at", nullable = false, updatable = false)
  private OffsetDateTime createdAt;

  @Column(name = "updated_at", nullable = false)
  private OffsetDateTime updatedAt;

  public BookingSession(User teacher, OffsetDateTime now) {
    this.teacher = teacher;
    this.createdAt = now;
    this.updatedAt = now;
  }
}
