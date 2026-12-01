package com.sslecture.progress;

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
import org.hibernate.annotations.DynamicUpdate;

/**
 * 一次聽課（database_schema.md 2.6）。每聽一次就新增一筆，不覆蓋；有任何一筆，該課程就算完成。
 *
 * <p>{@code created_at}、{@code updated_at} 由程式以同一個時鐘寫入：資料庫的 {@code CHECK listened_not_in_future}
 * 拿聽課時間與它們比較（5.17）。
 */
@Entity
@Table(name = "listen_sessions")
@Getter
@Setter
@DynamicUpdate
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ListenSession {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Setter(AccessLevel.NONE)
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "student_id", nullable = false, updatable = false)
  private User student;

  @Setter(AccessLevel.NONE)
  @Column(name = "course_id", nullable = false, updatable = false, length = 20)
  private String courseId;

  @Column(name = "lecturer_name", nullable = false, length = 50)
  private String lecturerName;

  /** 牆上時間（台灣時間）換成的時刻，見 5.14 */
  @Column(name = "listened_at", nullable = false)
  private OffsetDateTime listenedAt;

  @Column(length = 2000)
  private String notes;

  @Setter(AccessLevel.NONE)
  @Column(name = "created_at", nullable = false, updatable = false)
  private OffsetDateTime createdAt;

  @Column(name = "updated_at")
  private OffsetDateTime updatedAt;

  public ListenSession(User student, String courseId, OffsetDateTime now) {
    this.student = student;
    this.courseId = courseId;
    this.createdAt = now;
  }
}
