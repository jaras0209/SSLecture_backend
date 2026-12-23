package com.sslecture.progress;

import com.sslecture.care.StudentAssignmentRepository;
import com.sslecture.care.Visibility;
import com.sslecture.church.Church;
import com.sslecture.church.ChurchRepository;
import com.sslecture.common.api.BusinessException;
import com.sslecture.common.api.ErrorCode;
import com.sslecture.common.time.WallClockTime;
import com.sslecture.course.CourseRepository;
import com.sslecture.progress.dto.CourseSessions;
import com.sslecture.progress.dto.CreatedSession;
import com.sslecture.progress.dto.ManagedStudents;
import com.sslecture.progress.dto.ProgressView;
import com.sslecture.progress.dto.RecordView;
import com.sslecture.progress.dto.SessionRequest;
import com.sslecture.progress.dto.SessionView;
import com.sslecture.user.AccountRules;
import com.sslecture.user.Role;
import com.sslecture.user.User;
import com.sslecture.user.UserRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 聽課紀錄與進度（backend_api_spec.md 第 4 節）。誰看得到誰依 {@link Visibility}：學員看自己，教師、牧者、家長看
 * 看得到的學員，管理員看所有人。只有學員本人新增；本人、看得到這位學員的教師與管理員可修改；只有管理員刪除。
 */
@Service
public class ProgressService {

  static final int LECTURER_MAX = 50;
  static final int NOTES_MAX = 2000;

  /** 聽課時間可晚於現在多久（時鐘誤差、課程剛結束），見 database_schema.md 5.17 */
  static final Duration LISTEN_AHEAD = Duration.ofHours(1);

  private static final Pattern WALL_TIME =
      Pattern.compile("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}(:\\d{2})?");

  private final ListenSessionRepository sessions;
  private final UserRepository users;
  private final CourseRepository courses;
  private final StudentAssignmentRepository assignments;
  private final ChurchRepository churches;
  private final Visibility visibility;
  private final Clock clock;

  ProgressService(
      ListenSessionRepository sessions,
      UserRepository users,
      CourseRepository courses,
      StudentAssignmentRepository assignments,
      ChurchRepository churches,
      Visibility visibility,
      Clock clock) {
    this.sessions = sessions;
    this.users = users;
    this.courses = courses;
    this.assignments = assignments;
    this.churches = churches;
    this.visibility = visibility;
    this.clock = clock;
  }

  // ── reading ───────────────────────────────────────────────────────────────

  /** 一位學員的進度；{@code includeSessions} 時附上每一次聽課 */
  @Transactional(readOnly = true)
  public ProgressView progress(UUID viewerId, String username, boolean includeSessions) {
    User student = visibleStudent(viewer(viewerId), username);
    return view(
        student, sessions.findByStudent(student.getId()), includeSessions, courses.countActive());
  }

  /** 檢視者看得到的所有學員的進度，可只看一間教會；{@code includeSessions} 時附上每一次聽課（教師、牧者頁面的 名冊、講師統計與心得）。聽課紀錄一次查出 */
  @Transactional(readOnly = true)
  public List<ProgressView> overview(UUID viewerId, String churchName, boolean includeSessions) {
    User viewer = viewer(viewerId);
    Church church = churchFilter(churchName);
    List<User> students =
        visibility.visibleAccounts(viewer, church).stream()
            .filter(u -> u.getRole() == Role.STUDENT)
            .toList();
    if (!includeSessions || students.isEmpty()) {
      return summaries(students);
    }
    Map<UUID, List<ListenSession>> byStudent =
        sessions.findByStudents(students.stream().map(User::getId).toList()).stream()
            .collect(Collectors.groupingBy(s -> s.getStudent().getId()));
    long total = courses.countActive();
    return students.stream()
        .map(s -> view(s, byStudent.getOrDefault(s.getId(), List.of()), true, total))
        .toList();
  }

  /** 一位學員的進度，由他的聽課紀錄（新的在前）算出 */
  private static ProgressView view(
      User student, List<ListenSession> all, boolean includeSessions, long totalCourses) {
    Map<String, List<ListenSession>> byCourse =
        all.stream()
            .collect(
                Collectors.groupingBy(
                    ListenSession::getCourseId, LinkedHashMap::new, Collectors.toList()));
    List<RecordView> records = new ArrayList<>();
    byCourse.forEach((courseId, list) ->
        records.add(
            record(
                courseId,
                list.stream().map(ProgressService::row).toList(),
                includeSessions ? list.stream().map(SessionView::of).toList() : null)));
    records.sort(Comparator.comparing(RecordView::courseId));
    return new ProgressView(student.getUsername(), records.size(), totalCourses, records);
  }

  /** 教師輔導的學員與完成的課程數：教師本人、管理員 */
  @Transactional(readOnly = true)
  public ManagedStudents managedBy(UUID viewerId, String teacherUsername) {
    User viewer = viewer(viewerId);
    User teacher =
        users
            .findByUsername(AccountRules.normalize(teacherUsername))
            .filter(u -> u.isActive() && u.getRole() == Role.TEACHER)
            .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
    if (viewer.getRole() != Role.ADMIN && !viewer.getId().equals(teacher.getId())) {
      throw new BusinessException(ErrorCode.FORBIDDEN);
    }
    List<User> students =
        assignments.findByTeacherId(teacher.getId()).stream()
            .map(a -> a.getStudent())
            .filter(User::isActive)
            .toList();
    List<ManagedStudents.Student> rows =
        summaries(students).stream()
            .map(p -> {
              User s =
                  students.stream()
                      .filter(u -> u.getUsername().equals(p.username()))
                      .findFirst()
                      .orElseThrow();
              return new ManagedStudents.Student(
                  s.getUsername(),
                  s.getDisplayName(),
                  s.getChurch() == null ? null : s.getChurch().getName(),
                  p.completedCount(),
                  p.totalCourses());
            })
            .toList();
    return new ManagedStudents(teacher.getUsername(), rows);
  }

  @Transactional(readOnly = true)
  public CourseSessions courseSessions(UUID viewerId, String username, String courseId) {
    User student = visibleStudent(viewer(viewerId), username);
    requireCourse(courseId);
    List<SessionView> list =
        sessions.findByStudentAndCourse(student.getId(), courseId).stream()
            .map(SessionView::of)
            .toList();
    return new CourseSessions(courseId, !list.isEmpty(), list);
  }

  // ── writing ───────────────────────────────────────────────────────────────

  /** 學員本人登記一次聽課 */
  @Transactional
  public CreatedSession add(
      UUID viewerId, String username, String courseId, SessionRequest request) {
    User viewer = viewer(viewerId);
    User student = student(username);
    if (!viewer.getId().equals(student.getId())) {
      throw new BusinessException(ErrorCode.FORBIDDEN);
    }
    requireCourse(courseId);
    OffsetDateTime now = now();
    ListenSession session = new ListenSession(student, courseId, now);
    apply(session, request, true, now);
    return CreatedSession.of(SessionView.of(sessions.saveAndFlush(session)));
  }

  /** 修改：學員本人、看得到這位學員的教師、管理員。修改後須符合與新增相同的規則 */
  @Transactional
  public SessionView update(
      UUID viewerId, String username, String courseId, String sessionId, SessionRequest request) {
    User viewer = viewer(viewerId);
    User student = student(username);
    boolean allowed =
        viewer.getId().equals(student.getId())
            || viewer.getRole() == Role.ADMIN
            || (viewer.getRole() == Role.TEACHER && visibility.canView(viewer, student));
    if (!allowed) {
      throw new BusinessException(ErrorCode.FORBIDDEN);
    }
    ListenSession session = find(student, courseId, sessionId);
    OffsetDateTime now = now();
    apply(session, request, false, now);
    session.setUpdatedAt(now);
    return SessionView.of(sessions.saveAndFlush(session));
  }

  /** 學員刪除自己記錯的紀錄；其他人只有管理員能刪。刪除最後一筆後，這門課回到未完成 */
  @Transactional
  public void delete(UUID viewerId, String username, String courseId, String sessionId) {
    User viewer = viewer(viewerId);
    User student = student(username);
    if (!viewer.getId().equals(student.getId()) && viewer.getRole() != Role.ADMIN) {
      throw new BusinessException(ErrorCode.FORBIDDEN);
    }
    sessions.delete(find(student, courseId, sessionId));
  }

  // ── rules ─────────────────────────────────────────────────────────────────

  /** 套用新增或修改的欄位，再檢查整筆紀錄：講師必填、最多 50 字；聽課時間必填、不可晚於現在 1 小時以上； 心得最多 2000 字。修改時沒傳的欄位維持原樣 */
  private void apply(
      ListenSession session, SessionRequest request, boolean creating, OffsetDateTime now) {
    String lecturer = request.lecturer() != null ? request.lecturer().strip() : null;
    if (lecturer != null || creating) {
      if (lecturer == null || lecturer.isEmpty()) {
        throw AccountRules.invalid("lecturer", "必填");
      }
      AccountRules.checkLength("lecturer", lecturer, LECTURER_MAX);
      session.setLecturerName(lecturer);
    }
    if (request.listenedAt() != null || creating) {
      session.setListenedAt(listenedAt(request.listenedAt(), now));
    }
    if (request.notes() != null || creating) {
      String notes = request.notes() == null ? "" : request.notes();
      AccountRules.checkLength("notes", notes, NOTES_MAX);
      session.setNotes(notes);
    }
  }

  private static OffsetDateTime listenedAt(String raw, OffsetDateTime now) {
    if (raw == null || raw.isBlank()) {
      throw AccountRules.invalid("listenedAt", "必填");
    }
    String value = raw.strip();
    OffsetDateTime at;
    try {
      if (!WALL_TIME.matcher(value).matches()) {
        throw new IllegalArgumentException();
      }
      at = WallClockTime.parse(value.substring(0, 16));
    } catch (RuntimeException ex) {
      throw AccountRules.invalid("listenedAt", "格式須為 YYYY-MM-DDTHH:mm");
    }
    if (at.isAfter(now.plus(LISTEN_AHEAD))) {
      throw AccountRules.invalid("listenedAt", "不可晚於目前時間一小時以上");
    }
    return WallClockTime.toUtc(at);
  }

  private List<ProgressView> summaries(List<User> students) {
    long total = courses.countActive();
    if (students.isEmpty()) {
      return List.of();
    }
    Map<UUID, List<SessionRow>> byStudent =
        sessions.findRows(students.stream().map(User::getId).toList()).stream()
            .collect(Collectors.groupingBy(SessionRow::studentId));
    return students.stream()
        .map(s -> {
          Map<String, List<SessionRow>> byCourse =
              byStudent.getOrDefault(s.getId(), List.of()).stream()
                  .collect(Collectors.groupingBy(SessionRow::courseId));
          List<RecordView> records =
              byCourse.entrySet().stream()
                  .map(e -> record(e.getKey(), e.getValue(), null))
                  .sorted(Comparator.comparing(RecordView::courseId))
                  .toList();
          return new ProgressView(s.getUsername(), records.size(), total, records);
        })
        .toList();
  }

  private static RecordView record(String courseId, List<SessionRow> rows, List<SessionView> all) {
    Instant lastUpdated =
        rows.stream()
            .map(r -> (r.updatedAt() != null ? r.updatedAt() : r.createdAt()).toInstant())
            .max(Comparator.naturalOrder())
            .orElse(null);
    String latestLecturer =
        rows.stream()
            .max(Comparator.comparing(SessionRow::listenedAt))
            .map(SessionRow::lecturerName)
            .orElse(null);
    return new RecordView(courseId, !rows.isEmpty(), rows.size(), lastUpdated, latestLecturer, all);
  }

  private static SessionRow row(ListenSession s) {
    return new SessionRow(
        s.getStudent().getId(),
        s.getCourseId(),
        s.getLecturerName(),
        s.getListenedAt(),
        s.getCreatedAt(),
        s.getUpdatedAt());
  }

  private ListenSession find(User student, String courseId, String sessionId) {
    UUID id;
    try {
      id = UUID.fromString(sessionId);
    } catch (IllegalArgumentException ex) {
      throw new BusinessException(ErrorCode.SESSION_NOT_FOUND);
    }
    return sessions
        .findById(id)
        .filter(s -> s.getStudent().getId().equals(student.getId()))
        .filter(s -> s.getCourseId().equals(courseId))
        .orElseThrow(() -> new BusinessException(ErrorCode.SESSION_NOT_FOUND));
  }

  private void requireCourse(String courseId) {
    if (courseId == null || courses.findById(courseId).filter(c -> c.isActive()).isEmpty()) {
      throw new BusinessException(ErrorCode.COURSE_NOT_FOUND);
    }
  }

  private User visibleStudent(User viewer, String username) {
    User student = student(username);
    if (!visibility.canView(viewer, student)) {
      throw new BusinessException(ErrorCode.STUDENT_NOT_VISIBLE);
    }
    return student;
  }

  private User student(String username) {
    return users
        .findByUsername(AccountRules.normalize(username))
        .filter(u -> u.isActive() && u.getRole() == Role.STUDENT)
        .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
  }

  private Church churchFilter(String name) {
    if (name == null || name.isBlank()) {
      return null;
    }
    return churches
        .findByName(name.strip())
        .orElseThrow(() -> AccountRules.invalid("church", "找不到此教會"));
  }

  private User viewer(UUID id) {
    return users
        .findWithChurchById(id)
        .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
  }

  private OffsetDateTime now() {
    // 到毫秒為止：資料庫存 DATETIME(3)，回應的時間要與存下的相同
    return OffsetDateTime.now(clock)
        .withOffsetSameInstant(ZoneOffset.UTC)
        .truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
  }
}
