package com.sslecture.booking;

import com.sslecture.booking.dto.AttendeeList;
import com.sslecture.booking.dto.AttendeeUpdate;
import com.sslecture.booking.dto.AttendeeView;
import com.sslecture.booking.dto.CompleteRequest;
import com.sslecture.booking.dto.CreateSessionRequest;
import com.sslecture.booking.dto.PrepView;
import com.sslecture.booking.dto.SessionView;
import com.sslecture.booking.dto.StatusRequest;
import com.sslecture.care.Visibility;
import com.sslecture.church.Church;
import com.sslecture.church.ChurchRepository;
import com.sslecture.common.api.BusinessException;
import com.sslecture.common.api.ErrorCode;
import com.sslecture.common.time.WallClockTime;
import com.sslecture.course.CourseRepository;
import com.sslecture.lecturer.LecturerRepository;
import com.sslecture.lecturer.LecturerTitles;
import com.sslecture.progress.ListenSessionRepository;
import com.sslecture.user.AccountRules;
import com.sslecture.user.ParentChildRepository;
import com.sslecture.user.Role;
import com.sslecture.user.User;
import com.sslecture.user.UserRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 聽課預約（backend_api_spec.md 第 10 節）。
 *
 * <ul>
 *   <li>安排預約的教師（或管理員）管理預約；能邀請的學員只限該教師看得到的學員
 *   <li>講師（連結到教師或牧者帳號）看得到自己授課的預約與其中全部學員，只能記錄出席
 *   <li>負責這間教會的牧者看得到教會的所有預約（唯讀）；管理員看得到全部
 *   <li>學員看得到自己被邀請的預約、只能寫自己的心得；家長看得到孩子的預約（唯讀）
 * </ul>
 *
 * 預約與確認的時間須晚於現在；完成與記錄出席要等時間已確認、課已開始（5.17）。
 */
@Service
public class BookingService {

  private static final Set<String> ATTENDANCE = Set.of("invited", "attended", "absent");
  private static final Pattern WALL_TIME =
      Pattern.compile("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}(:\\d{2})?");

  private final BookingSessionRepository sessions;
  private final BookingAttendeeRepository attendees;
  private final UserRepository users;
  private final LecturerRepository lecturers;
  private final CourseRepository courses;
  private final ChurchRepository churches;
  private final ParentChildRepository parentChildren;
  private final ListenSessionRepository listens;
  private final Visibility visibility;
  private final Clock clock;

  BookingService(
      BookingSessionRepository sessions,
      BookingAttendeeRepository attendees,
      UserRepository users,
      LecturerRepository lecturers,
      CourseRepository courses,
      ChurchRepository churches,
      ParentChildRepository parentChildren,
      ListenSessionRepository listens,
      Visibility visibility,
      Clock clock) {
    this.sessions = sessions;
    this.attendees = attendees;
    this.users = users;
    this.lecturers = lecturers;
    this.courses = courses;
    this.churches = churches;
    this.parentChildren = parentChildren;
    this.listens = listens;
    this.visibility = visibility;
    this.clock = clock;
  }

  /** 查詢條件（都可省略：檢視者看得到的全部） */
  public record Filter(
      String teacherUsername,
      String lecturerUsername,
      String church,
      String studentUsername,
      String status,
      boolean includeAttendees) {}

  // ── reading ───────────────────────────────────────────────────────────────

  @Transactional(readOnly = true)
  public List<SessionView> list(UUID viewerId, Filter filter) {
    Viewer v = viewer(viewerId);
    List<BookingSession> all = sessions.findAllNewestFirst();
    Map<UUID, List<BookingAttendee>> bySession =
        all.isEmpty()
            ? Map.of()
            : attendees.findBySessions(all.stream().map(BookingSession::getId).toList()).stream()
                .collect(Collectors.groupingBy(a -> a.getId().getSessionId()));

    Set<UUID> lecturing = null;
    if (filter.lecturerUsername() != null && !filter.lecturerUsername().isBlank()) {
      User lecturer = activeUser(filter.lecturerUsername());
      if (v.user.getRole() != Role.ADMIN && !lecturer.getId().equals(v.user.getId())) {
        throw new BusinessException(ErrorCode.FORBIDDEN);
      }
      lecturing = new HashSet<>(lecturers.findIdsLinkedTo(lecturer.getId()));
    }
    String church = blankToNull(filter.church());
    if (church != null
        && v.user.getRole() == Role.PASTOR
        && v.user.getChurch() != null
        && !v.user.getChurch().getName().equals(church)) {
      throw new BusinessException(ErrorCode.FORBIDDEN);
    }
    User student = null;
    if (filter.studentUsername() != null && !filter.studentUsername().isBlank()) {
      student = student(filter.studentUsername());
      if (!visibility.canView(v.user, student)) {
        throw new BusinessException(ErrorCode.STUDENT_NOT_VISIBLE);
      }
    }

    List<SessionView> result = new ArrayList<>();
    for (BookingSession s : all) {
      List<BookingAttendee> list = bySession.getOrDefault(s.getId(), List.of());
      if (!canSee(v, s, list)) {
        continue;
      }
      if (filter.teacherUsername() != null
          && !filter.teacherUsername().isBlank()
          && !s.getTeacher()
              .getUsername()
              .equals(AccountRules.normalize(filter.teacherUsername()))) {
        continue;
      }
      if (lecturing != null
          && (!lecturing.contains(s.getLecturerId()) || "cancelled".equals(s.getStatus()))) {
        continue;
      }
      if (church != null && (s.getChurch() == null || !s.getChurch().getName().equals(church))) {
        continue;
      }
      User only = student;
      if (only != null
          && list.stream().noneMatch(a -> a.getStudent().getId().equals(only.getId()))) {
        continue;
      }
      if (filter.status() != null
          && !filter.status().isBlank()
          && !s.getStatus().equals(filter.status())) {
        continue;
      }
      if (!filter.includeAttendees()) {
        result.add(SessionView.of(s, null, null));
        continue;
      }
      List<BookingAttendee> shown =
          list.stream()
              .filter(a -> only == null || a.getStudent().getId().equals(only.getId()))
              .filter(a -> canSeeAttendee(v, s, a.getStudent()))
              .toList();
      int hidden =
          (int)
                  list.stream()
                      .filter(a -> only == null || a.getStudent().getId().equals(only.getId()))
                      .count()
              - shown.size();
      result.add(SessionView.of(s, shown.stream().map(AttendeeView::of).toList(), hidden));
    }
    return result;
  }

  @Transactional(readOnly = true)
  public AttendeeList attendeesOf(UUID viewerId, String sessionId) {
    Viewer v = viewer(viewerId);
    BookingSession s = session(sessionId);
    List<BookingAttendee> list = attendees.findBySessions(List.of(s.getId()));
    if (!canSee(v, s, list)) {
      throw new BusinessException(ErrorCode.FORBIDDEN);
    }
    List<AttendeeView> shown =
        list.stream()
            .filter(a -> canSeeAttendee(v, s, a.getStudent()))
            .map(AttendeeView::of)
            .toList();
    return new AttendeeList(shown, list.size() - shown.size());
  }

  // ── writing ───────────────────────────────────────────────────────────────

  /** 教師（或管理員）預約；學員須是這位教師看得到的，時間須晚於現在 */
  @Transactional
  public SessionView create(UUID viewerId, CreateSessionRequest r) {
    Viewer v = viewer(viewerId);
    if (v.user.getRole() != Role.TEACHER && v.user.getRole() != Role.ADMIN) {
      throw new BusinessException(ErrorCode.FORBIDDEN);
    }
    OffsetDateTime now = now();
    List<String> names = r.studentUsernames() == null ? List.of() : r.studentUsernames();
    if (names.isEmpty()) {
      throw AccountRules.invalid("studentUsernames", "至少一位學員");
    }
    Set<User> students = new LinkedHashSet<>();
    for (String name : names) {
      User student = student(name);
      if (v.user.getRole() != Role.ADMIN && !visibility.canView(v.user, student)) {
        throw new BusinessException(ErrorCode.STUDENT_NOT_VISIBLE);
      }
      students.add(student);
    }

    BookingSession s = new BookingSession(v.user, now);
    s.setCourseTitle(required("courseTitle", r.courseTitle(), 200));
    if (blankToNull(r.courseId()) != null) {
      if (courses.findById(r.courseId()).isEmpty()) {
        throw new BusinessException(ErrorCode.COURSE_NOT_FOUND);
      }
      s.setCourseId(r.courseId());
    }
    s.setLecturerName(required("lecturerName", r.lecturerName(), 50));
    String title = r.lecturerTitle() == null ? "" : LecturerTitles.normalize(r.lecturerTitle());
    AccountRules.checkLength("lecturerTitle", title, 30);
    s.setLecturerTitle(title);
    if (blankToNull(r.lecturerId()) != null) {
      UUID lecturerId = uuidOrNull(r.lecturerId());
      if (lecturerId == null || !lecturers.existsById(lecturerId)) {
        throw new BusinessException(ErrorCode.LECTURER_NOT_FOUND);
      }
      s.setLecturerId(lecturerId);
    }
    s.setProposedAt(future("proposedAt", r.proposedAt(), now));
    int minutes = r.durationMinutes() == null ? 0 : r.durationMinutes();
    if (minutes < 1 || minutes > 1440) {
      throw AccountRules.invalid("durationMinutes", "須為 1–1440 分鐘");
    }
    s.setDurationMinutes((short) minutes);
    s.setChurch(church(blankToNull(r.church()), v.user));
    applyPrep(s, r.prep() == null ? new PrepView(List.of(), "", "") : r.prep());
    s.setGroupSession(students.size() > 1);
    BookingSession saved = sessions.saveAndFlush(s);
    List<BookingAttendee> list = new ArrayList<>();
    for (User student : students) {
      list.add(attendees.save(new BookingAttendee(saved.getId(), student, now)));
    }
    attendees.flush();
    return SessionView.of(saved, list.stream().map(AttendeeView::of).toList(), 0);
  }

  /** 確認時間（pending → confirmed；課已經上過也可以補確認，但不能早於建立預約的時間）或取消（尚未完成的場次） */
  @Transactional
  public SessionView updateStatus(UUID viewerId, String sessionId, StatusRequest r) {
    Viewer v = viewer(viewerId);
    BookingSession s = session(sessionId);
    requireOwner(v, s);
    OffsetDateTime now = now();
    String status = r.status() == null ? "" : r.status();
    switch (status) {
      case "confirmed" -> {
        if (!"pending".equals(s.getStatus())) {
          throw new BusinessException(ErrorCode.BOOKING_NOT_PENDING);
        }
        OffsetDateTime at = wallTime("confirmedAt", r.confirmedAt());
        // 上過的課可以補確認，才能記錄出席；填的時間只到分鐘，建立時間也以分鐘比較
        if (at.toInstant().isBefore(s.getCreatedAt().toInstant().truncatedTo(ChronoUnit.MINUTES))) {
          throw AccountRules.invalid("confirmedAt", "不可早於建立預約的時間");
        }
        s.setConfirmedAt(WallClockTime.toUtc(at));
      }
      case "cancelled" -> {
        if (!"pending".equals(s.getStatus()) && !"confirmed".equals(s.getStatus())) {
          throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION);
        }
        String reason = r.cancelReason() == null ? "" : r.cancelReason().strip();
        AccountRules.checkLength("cancelReason", reason, 500);
        s.setCancelReason(reason.isEmpty() ? null : reason);
      }
      default -> throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION);
    }
    s.setStatus(status);
    s.setUpdatedAt(now);
    return view(v, sessions.saveAndFlush(s));
  }

  @Transactional
  public SessionView updatePrep(UUID viewerId, String sessionId, PrepView prep) {
    Viewer v = viewer(viewerId);
    BookingSession s = session(sessionId);
    requireOwner(v, s);
    applyPrep(s, prep);
    s.setUpdatedAt(now());
    return view(v, sessions.saveAndFlush(s));
  }

  /** 完成：時間已確認、課已開始；可一併記錄每位學員的出席與回饋（同一個交易） */
  @Transactional
  public SessionView complete(UUID viewerId, String sessionId, CompleteRequest r) {
    Viewer v = viewer(viewerId);
    BookingSession s = session(sessionId);
    requireOwner(v, s);
    OffsetDateTime now = now();
    if (!"confirmed".equals(s.getStatus())) {
      throw new BusinessException(ErrorCode.BOOKING_NOT_CONFIRMED);
    }
    requireStarted(s, now);
    if (r.attendees() != null) {
      List<BookingAttendee> list = attendees.findBySessions(List.of(s.getId()));
      for (Map.Entry<String, AttendeeUpdate> e : r.attendees().entrySet()) {
        BookingAttendee a = attendeeIn(list, e.getKey());
        if (v.user.getRole() != Role.ADMIN && !visibility.canView(v.user, a.getStudent())) {
          throw new BusinessException(ErrorCode.STUDENT_NOT_VISIBLE);
        }
        apply(a, e.getValue(), now);
      }
    }
    String notes = r.teacherSessionNotes() == null ? "" : r.teacherSessionNotes();
    AccountRules.checkLength("teacherSessionNotes", notes, 2000);
    s.setTeacherSessionNotes(notes);
    s.setStatus("completed");
    s.setUpdatedAt(now);
    return view(v, sessions.saveAndFlush(s));
  }

  @Transactional
  public void delete(UUID viewerId, String sessionId) {
    Viewer v = viewer(viewerId);
    BookingSession s = session(sessionId);
    requireOwner(v, s);
    attendees.deleteBySession(s.getId());
    sessions.delete(s);
  }

  @Transactional
  public AttendeeView addAttendee(UUID viewerId, String sessionId, String username) {
    Viewer v = viewer(viewerId);
    BookingSession s = session(sessionId);
    requireOwner(v, s);
    // 已取消或已完成的場次不再加人
    if (!"pending".equals(s.getStatus()) && !"confirmed".equals(s.getStatus())) {
      throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION);
    }
    User student = student(username);
    if (v.user.getRole() != Role.ADMIN && !visibility.canView(v.user, student)) {
      throw new BusinessException(ErrorCode.STUDENT_NOT_VISIBLE);
    }
    if (attendees.existsById(new BookingAttendee.Key(s.getId(), student.getId()))) {
      throw new BusinessException(ErrorCode.ATTENDEE_ALREADY_EXISTS);
    }
    OffsetDateTime now = now();
    BookingAttendee saved = attendees.saveAndFlush(new BookingAttendee(s.getId(), student, now));
    s.setGroupSession(attendees.findBySessions(List.of(s.getId())).size() > 1);
    s.setUpdatedAt(now);
    return AttendeeView.of(saved);
  }

  /** 安排的教師（或管理員）：看得到的學員的所有欄位；講師：只有出席（任何學員）；學員本人：只有自己的心得。 記錄出席要等時間已確認、課已開始 */
  @Transactional
  public AttendeeView updateAttendee(
      UUID viewerId, String sessionId, String username, AttendeeUpdate u) {
    Viewer v = viewer(viewerId);
    BookingSession s = session(sessionId);
    BookingAttendee a = attendeeIn(attendees.findBySessions(List.of(s.getId())), username);
    boolean owner = isOwner(v, s);
    boolean lecturer = lectures(v, s);
    boolean self = a.getStudent().getId().equals(v.user.getId());
    boolean teacherFields = u.teacherFeedback() != null || u.linkedListenSessionId() != null;
    if (owner) {
      if (v.user.getRole() != Role.ADMIN && !visibility.canView(v.user, a.getStudent())) {
        throw new BusinessException(ErrorCode.STUDENT_NOT_VISIBLE);
      }
    } else if (lecturer) {
      if (teacherFields || u.studentFeedback() != null) {
        throw new BusinessException(ErrorCode.FORBIDDEN);
      }
    } else if (self) {
      if (teacherFields || u.attendanceStatus() != null) {
        throw new BusinessException(ErrorCode.FORBIDDEN);
      }
    } else {
      throw new BusinessException(ErrorCode.FORBIDDEN);
    }
    OffsetDateTime now = now();
    apply(a, u, now);
    return AttendeeView.of(attendees.saveAndFlush(a));
  }

  // ── rules ─────────────────────────────────────────────────────────────────

  /** 檢視者與他連結的講師資料 */
  private record Viewer(User user, Set<UUID> lecturerIds, Set<UUID> childIds) {}

  private Viewer viewer(UUID id) {
    User user =
        users
            .findWithChurchById(id)
            .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
    Set<UUID> lecturerIds =
        user.getRole() == Role.TEACHER || user.getRole() == Role.PASTOR
            ? new HashSet<>(lecturers.findIdsLinkedTo(user.getId()))
            : Set.of();
    Set<UUID> childIds =
        user.getRole() == Role.PARENT
            ? new HashSet<>(parentChildren.findChildIds(user.getId()))
            : Set.of();
    return new Viewer(user, lecturerIds, childIds);
  }

  /** 檢視者是不是這場預約的講師；沒有指定講師的預約沒有講師（不可對不可變的 Set 查 null） */
  private static boolean lectures(Viewer v, BookingSession s) {
    return s.getLecturerId() != null && v.lecturerIds.contains(s.getLecturerId());
  }

  private static boolean isOwner(Viewer v, BookingSession s) {
    return v.user.getRole() == Role.ADMIN || s.getTeacher().getId().equals(v.user.getId());
  }

  private static void requireOwner(Viewer v, BookingSession s) {
    if (!isOwner(v, s)) {
      throw new BusinessException(ErrorCode.FORBIDDEN);
    }
  }

  private boolean pastorOf(Viewer v, BookingSession s) {
    return v.user.getRole() == Role.PASTOR
        && (v.user.getChurch() == null
            || (s.getChurch() != null
                && Objects.equals(v.user.getChurch().getId(), s.getChurch().getId())));
  }

  /** 檢視者看不看得到這場預約 */
  private boolean canSee(Viewer v, BookingSession s, List<BookingAttendee> list) {
    if (isOwner(v, s) || lectures(v, s) || pastorOf(v, s)) {
      return true;
    }
    return list.stream().anyMatch(a -> sees(v, a.getStudent()));
  }

  /** 預約中的這位學員：講師、牧者、管理員看得到全部；安排的教師依可見範圍；學員看自己、家長看孩子 */
  private boolean canSeeAttendee(Viewer v, BookingSession s, User student) {
    if (v.user.getRole() == Role.ADMIN || lectures(v, s) || pastorOf(v, s)) {
      return true;
    }
    if (s.getTeacher().getId().equals(v.user.getId())) {
      return visibility.canView(v.user, student);
    }
    return sees(v, student);
  }

  private static boolean sees(Viewer v, User student) {
    return student.getId().equals(v.user.getId()) || v.childIds.contains(student.getId());
  }

  /** 套用出席與回饋；出席要等時間已確認、課已開始 */
  private void apply(BookingAttendee a, AttendeeUpdate u, OffsetDateTime now) {
    if (u == null) {
      return;
    }
    if (u.attendanceStatus() != null) {
      if (!ATTENDANCE.contains(u.attendanceStatus())) {
        throw AccountRules.invalid("attendanceStatus", "只能是 invited、attended 或 absent");
      }
      BookingSession s = session(a.getId().getSessionId().toString());
      if (!"confirmed".equals(s.getStatus()) && !"completed".equals(s.getStatus())) {
        throw new BusinessException(ErrorCode.BOOKING_NOT_CONFIRMED);
      }
      requireStarted(s, now);
      a.setAttendanceStatus(u.attendanceStatus());
    }
    boolean feedback = false;
    if (u.studentFeedback() != null) {
      AccountRules.checkLength("studentFeedback", u.studentFeedback(), 1000);
      a.setStudentFeedback(u.studentFeedback());
      feedback = true;
    }
    if (u.teacherFeedback() != null) {
      AccountRules.checkLength("teacherFeedback", u.teacherFeedback(), 1000);
      a.setTeacherFeedback(u.teacherFeedback());
      feedback = true;
    }
    if (u.linkedListenSessionId() != null) {
      if (u.linkedListenSessionId().isBlank()) {
        a.setLinkedListenSessionId(null);
      } else {
        UUID id = uuidOrNull(u.linkedListenSessionId());
        boolean own =
            id != null
                && listens
                    .findById(id)
                    .filter(l -> l.getStudent().getId().equals(a.getStudent().getId()))
                    .isPresent();
        if (!own) {
          throw AccountRules.invalid("linkedListenSessionId", "不是這位學員的聽課紀錄");
        }
        a.setLinkedListenSessionId(id);
      }
    }
    if (feedback) {
      a.setFeedbackAt(now);
    }
    a.setUpdatedAt(now);
  }

  private void requireStarted(BookingSession s, OffsetDateTime now) {
    if (s.getConfirmedAt() == null) {
      throw new BusinessException(ErrorCode.BOOKING_NOT_CONFIRMED);
    }
    if (now.isBefore(s.getConfirmedAt())) {
      throw new BusinessException(ErrorCode.BOOKING_NOT_STARTED);
    }
  }

  private void applyPrep(BookingSession s, PrepView prep) {
    if (prep == null) {
      return;
    }
    if (prep.scriptures() != null) {
      List<String> list = new ArrayList<>();
      for (String verse : prep.scriptures()) {
        String text = verse == null ? "" : verse.strip();
        if (!text.isEmpty()) {
          AccountRules.checkLength("prep.scriptures", text, 100);
          list.add(text);
        }
      }
      s.setPrepScriptures(list);
    }
    if (prep.readingNotes() != null) {
      AccountRules.checkLength("prep.readingNotes", prep.readingNotes(), 2000);
      s.setPrepReadingNotes(prep.readingNotes());
    }
    if (prep.materials() != null) {
      AccountRules.checkLength("prep.materials", prep.materials(), 500);
      s.setPrepMaterials(prep.materials());
    }
  }

  private SessionView view(Viewer v, BookingSession s) {
    List<BookingAttendee> list = attendees.findBySessions(List.of(s.getId()));
    List<AttendeeView> shown =
        list.stream()
            .filter(a -> canSeeAttendee(v, s, a.getStudent()))
            .map(AttendeeView::of)
            .toList();
    return SessionView.of(s, shown, list.size() - shown.size());
  }

  private static BookingAttendee attendeeIn(List<BookingAttendee> list, String username) {
    String name = AccountRules.normalize(username);
    return list.stream()
        .filter(a -> a.getStudent().getUsername().equals(name))
        .findFirst()
        .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_ATTENDEE_NOT_FOUND));
  }

  private BookingSession session(String id) {
    UUID uuid = uuidOrNull(id);
    if (uuid == null) {
      throw new BusinessException(ErrorCode.BOOKING_SESSION_NOT_FOUND);
    }
    return sessions
        .findById(uuid)
        .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_SESSION_NOT_FOUND));
  }

  /** 預約的教會：教師一律是自己所屬的教會（指定別的教會時拒絕：那間教會的牧者會因此看到這些學員）； 管理員可指定啟用中的教會，不指定時為自己所屬的（通常沒有）。 */
  private Church church(String name, User creator) {
    if (name == null) {
      return creator.getChurch();
    }
    Church church =
        churches
            .findByName(name.strip())
            .filter(Church::isActive)
            .orElseThrow(() -> AccountRules.invalid("church", "找不到此教會"));
    if (creator.getRole() != Role.ADMIN
        && (creator.getChurch() == null
            || !Objects.equals(creator.getChurch().getId(), church.getId()))) {
      throw new BusinessException(ErrorCode.FORBIDDEN);
    }
    return church;
  }

  private static OffsetDateTime future(String field, String raw, OffsetDateTime now) {
    OffsetDateTime at = wallTime(field, raw);
    if (!at.isAfter(now)) {
      throw AccountRules.invalid(field, "須晚於現在");
    }
    return WallClockTime.toUtc(at);
  }

  /** 使用者選的時間（台灣時間 YYYY-MM-DDTHH:mm） */
  private static OffsetDateTime wallTime(String field, String raw) {
    if (raw == null || raw.isBlank()) {
      throw AccountRules.invalid(field, "必填");
    }
    String value = raw.strip();
    try {
      if (!WALL_TIME.matcher(value).matches()) {
        throw new IllegalArgumentException();
      }
      return WallClockTime.parse(value.substring(0, 16));
    } catch (RuntimeException ex) {
      throw AccountRules.invalid(field, "格式須為 YYYY-MM-DDTHH:mm");
    }
  }

  private static String required(String field, String raw, int max) {
    String value = raw == null ? "" : raw.strip();
    if (value.isEmpty()) {
      throw AccountRules.invalid(field, "必填");
    }
    AccountRules.checkLength(field, value, max);
    return value;
  }

  private User student(String username) {
    return users
        .findByUsername(AccountRules.normalize(username))
        .filter(u -> u.isActive() && u.getRole() == Role.STUDENT)
        .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
  }

  private User activeUser(String username) {
    return users
        .findByUsername(AccountRules.normalize(username))
        .filter(User::isActive)
        .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.strip();
  }

  private static UUID uuidOrNull(String value) {
    try {
      return UUID.fromString(value);
    } catch (IllegalArgumentException | NullPointerException ex) {
      return null;
    }
  }

  private OffsetDateTime now() {
    return OffsetDateTime.now(clock)
        .withOffsetSameInstant(ZoneOffset.UTC)
        .truncatedTo(ChronoUnit.MILLIS);
  }
}
