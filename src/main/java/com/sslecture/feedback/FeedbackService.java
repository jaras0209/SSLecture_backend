package com.sslecture.feedback;

import com.sslecture.care.Visibility;
import com.sslecture.church.Church;
import com.sslecture.church.ChurchRepository;
import com.sslecture.common.api.BusinessException;
import com.sslecture.common.api.ErrorCode;
import com.sslecture.course.CourseRepository;
import com.sslecture.feedback.dto.FeedbackView;
import com.sslecture.feedback.dto.SeenView;
import com.sslecture.feedback.dto.StudentFeedback;
import com.sslecture.user.AccountRules;
import com.sslecture.user.Role;
import com.sslecture.user.User;
import com.sslecture.user.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 心得回覆與新回覆提醒（backend_api_spec.md 第 4 節）。看得到這位學員的人（{@link Visibility}）都可讀；
 * 看得到學員的教師、負責這間教會的牧者與管理員可回覆，家長與學員不行；已讀狀態只有學員本人會改變。
 */
@Service
public class FeedbackService {

  static final int MESSAGE_MAX = 1000;

  private final CourseFeedbackRepository feedback;
  private final FeedbackReadRepository reads;
  private final UserRepository users;
  private final CourseRepository courses;
  private final ChurchRepository churches;
  private final Visibility visibility;
  private final Clock clock;

  FeedbackService(
      CourseFeedbackRepository feedback,
      FeedbackReadRepository reads,
      UserRepository users,
      CourseRepository courses,
      ChurchRepository churches,
      Visibility visibility,
      Clock clock) {
    this.feedback = feedback;
    this.reads = reads;
    this.users = users;
    this.courses = courses;
    this.churches = churches;
    this.visibility = visibility;
    this.clock = clock;
  }

  /** 一位學員所有課程的回覆與已讀到的時間 */
  @Transactional(readOnly = true)
  public StudentFeedback ofStudent(UUID viewerId, String username) {
    User student = visibleStudent(viewer(viewerId), username);
    Map<String, Instant> seen = new LinkedHashMap<>();
    for (FeedbackRead r : reads.findByStudent(student.getId())) {
      seen.put(r.getId().getCourseId(), r.getSeenUpTo().toInstant());
    }
    return new StudentFeedback(
        student.getUsername(), byCourse(feedback.findByStudents(List.of(student.getId()))), seen);
  }

  /** 檢視者看得到的所有學員的回覆（教師、牧者頁面），可只看一間教會；一次查出 */
  @Transactional(readOnly = true)
  public Map<String, Map<String, List<FeedbackView>>> overview(UUID viewerId, String churchName) {
    User viewer = viewer(viewerId);
    List<User> students =
        visibility.visibleAccounts(viewer, churchFilter(churchName)).stream()
            .filter(u -> u.getRole() == Role.STUDENT)
            .toList();
    if (students.isEmpty()) {
      return Map.of();
    }
    Map<String, List<CourseFeedback>> byStudent =
        feedback.findByStudents(students.stream().map(User::getId).toList()).stream()
            .collect(
                Collectors.groupingBy(
                    f -> f.getStudent().getUsername(), LinkedHashMap::new, Collectors.toList()));
    Map<String, Map<String, List<FeedbackView>>> result = new LinkedHashMap<>();
    byStudent.forEach((username, list) -> result.put(username, byCourse(list)));
    return result;
  }

  @Transactional(readOnly = true)
  public List<FeedbackView> ofCourse(UUID viewerId, String username, String courseId) {
    User student = visibleStudent(viewer(viewerId), username);
    requireCourse(courseId);
    return feedback.findByStudentAndCourse(student.getId(), courseId).stream()
        .map(FeedbackView::of)
        .toList();
  }

  /** 回覆：看得到學員的教師、負責這間教會的牧者、管理員 */
  @Transactional
  public FeedbackView reply(UUID viewerId, String username, String courseId, String message) {
    User viewer = viewer(viewerId);
    User student = student(username);
    boolean allowed =
        switch (viewer.getRole()) {
          case ADMIN -> true;
          case TEACHER -> visibility.canView(viewer, student);
          case PASTOR -> visibility.pastorsChurchOf(viewer, student);
          default -> false;
        };
    if (!allowed) {
      throw new BusinessException(ErrorCode.FORBIDDEN);
    }
    requireCourse(courseId);
    String text = message == null ? "" : message.strip();
    if (text.isEmpty()) {
      throw AccountRules.invalid("message", "必填");
    }
    AccountRules.checkLength("message", text, MESSAGE_MAX);
    CourseFeedback saved =
        feedback.saveAndFlush(new CourseFeedback(student, courseId, viewer, text, now()));
    return FeedbackView.of(saved);
  }

  /** 學員本人：各課程新回覆的則數（只列有新回覆的課程） */
  @Transactional(readOnly = true)
  public Map<String, Long> unread(UUID viewerId, String username) {
    User student = self(viewerId, username);
    Map<String, OffsetDateTime> seen = new LinkedHashMap<>();
    for (FeedbackRead r : reads.findByStudent(student.getId())) {
      seen.put(r.getId().getCourseId(), r.getSeenUpTo());
    }
    Map<String, Long> result = new LinkedHashMap<>();
    for (CourseFeedback f : feedback.findByStudents(List.of(student.getId()))) {
      OffsetDateTime upTo = seen.get(f.getCourseId());
      if (upTo == null || f.getCreatedAt().isAfter(upTo)) {
        result.merge(f.getCourseId(), 1L, Long::sum);
      }
    }
    return result;
  }

  /** 學員本人打開課程：已讀到這門課最新一則回覆 */
  @Transactional
  public SeenView seen(UUID viewerId, String username, String courseId) {
    User student = self(viewerId, username);
    requireCourse(courseId);
    OffsetDateTime latest = feedback.latest(student.getId(), courseId);
    if (latest == null) {
      return new SeenView(courseId, null);
    }
    FeedbackRead read =
        reads
            .findById(new FeedbackRead.Key(student.getId(), courseId))
            .orElseGet(() -> new FeedbackRead(student.getId(), courseId, latest));
    if (latest.isAfter(read.getSeenUpTo())) {
      read.setSeenUpTo(latest);
    }
    return new SeenView(courseId, reads.save(read).getSeenUpTo().toInstant());
  }

  // ── rules ─────────────────────────────────────────────────────────────────

  private static Map<String, List<FeedbackView>> byCourse(List<CourseFeedback> list) {
    Map<String, List<FeedbackView>> result = new LinkedHashMap<>();
    for (CourseFeedback f : list) {
      result
          .computeIfAbsent(f.getCourseId(), k -> new java.util.ArrayList<>())
          .add(FeedbackView.of(f));
    }
    return result;
  }

  private User self(UUID viewerId, String username) {
    User viewer = viewer(viewerId);
    User student = student(username);
    if (!viewer.getId().equals(student.getId())) {
      throw new BusinessException(ErrorCode.FORBIDDEN);
    }
    return student;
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

  private void requireCourse(String courseId) {
    if (courseId == null || courses.findById(courseId).filter(c -> c.isActive()).isEmpty()) {
      throw new BusinessException(ErrorCode.COURSE_NOT_FOUND);
    }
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
