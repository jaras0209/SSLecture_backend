package com.sslecture.lecturer;

import com.sslecture.church.Church;
import com.sslecture.user.User;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * 講師（database_schema.md 2.4），授課的課程在 {@code lecturer_courses}（2.5）。刪除是停用（{@code is_active}），
 * 學員的聽課紀錄只存講師名稱，不受影響。
 */
@Entity
@Table(name = "lecturers")
@Getter
@Setter
@DynamicUpdate
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Lecturer {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(nullable = false, length = 50)
  private String name;

  /** 稱謂代碼（lecturer、pastor…），早期資料可能是中文，見 {@link LecturerTitles} */
  @Column(nullable = false, length = 30)
  private String title;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "church_id")
  private Church church;

  /** 連結的教師或牧者帳號；null 是外來或自訂的講師 */
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "linked_user_id")
  private User linkedUser;

  @Column(name = "is_active", nullable = false)
  private boolean active = true;

  @ElementCollection(fetch = FetchType.EAGER)
  @CollectionTable(name = "lecturer_courses", joinColumns = @JoinColumn(name = "lecturer_id"))
  @Column(name = "course_id", length = 20)
  @OrderBy
  private Set<String> courseIds = new LinkedHashSet<>();

  @Column(name = "created_at", nullable = false, updatable = false, insertable = false)
  private OffsetDateTime createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at", nullable = false)
  private OffsetDateTime updatedAt;

  public Lecturer(String name, String title, Church church) {
    this.name = name;
    this.title = title;
    this.church = church;
  }
}
