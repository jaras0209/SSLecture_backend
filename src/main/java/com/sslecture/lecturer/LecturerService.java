package com.sslecture.lecturer;

import com.sslecture.church.Church;
import com.sslecture.church.ChurchRepository;
import com.sslecture.common.api.BusinessException;
import com.sslecture.common.api.ErrorCode;
import com.sslecture.course.CourseRepository;
import com.sslecture.lecturer.dto.LecturerRequest;
import com.sslecture.lecturer.dto.LecturerView;
import com.sslecture.user.AccountRules;
import com.sslecture.user.Role;
import com.sslecture.user.User;
import com.sslecture.user.UserRepository;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 講師（backend_api_spec.md 第 5 節）。所有登入的人都可讀取（學員登記聽課時選講師）；新增、修改、刪除由該教會的 教師、牧者，或管理員（及沒有所屬教會的 SS
 * 中央牧者）進行。
 */
@Service
public class LecturerService {

  static final int NAME_MAX = 50;

  private final LecturerRepository lecturers;
  private final UserRepository users;
  private final ChurchRepository churches;
  private final CourseRepository courses;

  LecturerService(
      LecturerRepository lecturers,
      UserRepository users,
      ChurchRepository churches,
      CourseRepository courses) {
    this.lecturers = lecturers;
    this.users = users;
    this.churches = churches;
    this.courses = courses;
  }

  /** 啟用中的講師；可依教會（含沒有教會的）、授課課程篩選 */
  @Transactional(readOnly = true)
  public List<LecturerView> list(String church, String courseId) {
    String churchName = church == null || church.isBlank() ? null : church.strip();
    return lecturers.findAllActive().stream()
        .filter(l ->
            churchName == null
                || l.getChurch() == null
                || l.getChurch().getName().equals(churchName))
        .filter(l -> courseId == null || courseId.isBlank() || l.getCourseIds().contains(courseId))
        .map(LecturerView::of)
        .toList();
  }

  @Transactional
  public LecturerView create(UUID viewerId, LecturerRequest request) {
    User viewer = viewer(viewerId);
    Church church = church(request.church());
    requireManager(viewer, church);
    Lecturer lecturer = new Lecturer(name(request.name()), title(request.title()), church);
    lecturer.setCourseIds(courseIds(request.courseIds()));
    lecturer.setLinkedUser(linkedUser(request.linkedUsername()));
    checkUnique(lecturer, null);
    return LecturerView.of(lecturers.saveAndFlush(lecturer));
  }

  @Transactional
  public LecturerView update(UUID viewerId, UUID id, LecturerRequest request) {
    User viewer = viewer(viewerId);
    Lecturer lecturer = find(id);
    requireManager(viewer, lecturer.getChurch());
    Church church = request.church() == null ? lecturer.getChurch() : church(request.church());
    requireManager(viewer, church);
    lecturer.setName(name(request.name()));
    lecturer.setTitle(title(request.title()));
    lecturer.setChurch(church);
    lecturer.getCourseIds().clear();
    lecturer.getCourseIds().addAll(courseIds(request.courseIds()));
    if (request.linkedUsername() != null) {
      lecturer.setLinkedUser(linkedUser(request.linkedUsername()));
    }
    checkUnique(lecturer, lecturer.getId());
    return LecturerView.of(lecturers.saveAndFlush(lecturer));
  }

  /** 停用；學員的聽課紀錄只存名稱，不受影響 */
  @Transactional
  public void delete(UUID viewerId, UUID id) {
    User viewer = viewer(viewerId);
    Lecturer lecturer = find(id);
    requireManager(viewer, lecturer.getChurch());
    lecturer.setActive(false);
  }

  // ── rules ─────────────────────────────────────────────────────────────────

  /** 該教會的教師、牧者；管理員與沒有所屬教會的牧者不限 */
  private static void requireManager(User viewer, Church church) {
    boolean allowed =
        switch (viewer.getRole()) {
          case ADMIN -> true;
          case PASTOR -> viewer.getChurch() == null || sameChurch(viewer, church);
          case TEACHER -> sameChurch(viewer, church);
          default -> false;
        };
    if (!allowed) {
      throw new BusinessException(ErrorCode.FORBIDDEN);
    }
  }

  private static boolean sameChurch(User viewer, Church church) {
    return viewer.getChurch() != null
        && church != null
        && Objects.equals(viewer.getChurch().getId(), church.getId());
  }

  /** 同教會不重複列同名同稱謂的講師；一個帳號只連結一筆（資料庫的唯一索引也擋同時建立的） */
  private void checkUnique(Lecturer lecturer, UUID except) {
    if (lecturer.getChurch() != null
        && lecturers.existsInChurch(
            lecturer.getName(), lecturer.getTitle(), lecturer.getChurch().getId(), except)) {
      throw new BusinessException(ErrorCode.LECTURER_EXISTS);
    }
    if (lecturer.getLinkedUser() != null
        && lecturers.findLinkedTo(lecturer.getLinkedUser().getId(), except).isPresent()) {
      throw new BusinessException(ErrorCode.LECTURER_ACCOUNT_LINKED);
    }
  }

  private static String name(String raw) {
    String name = raw == null ? "" : raw.strip();
    if (name.isEmpty()) {
      throw AccountRules.invalid("name", "必填");
    }
    AccountRules.checkLength("name", name, NAME_MAX);
    return name;
  }

  private static String title(String raw) {
    if (raw == null || raw.isBlank()) {
      throw AccountRules.invalid("title", "必填");
    }
    String title = LecturerTitles.normalize(raw);
    AccountRules.checkLength("title", title, 30);
    return title;
  }

  private Church church(String name) {
    if (name == null || name.isBlank()) {
      throw new BusinessException(ErrorCode.CHURCH_REQUIRED);
    }
    return churches
        .findByName(name.strip())
        .filter(Church::isActive)
        .orElseThrow(() -> AccountRules.invalid("church", "找不到此教會"));
  }

  private Set<String> courseIds(List<String> ids) {
    Set<String> result = new LinkedHashSet<>(ids == null ? List.of() : ids);
    if (!result.isEmpty() && courses.findAllById(result).size() != result.size()) {
      throw AccountRules.invalid("courseIds", "有不存在的課程");
    }
    return result;
  }

  /** 空白表示不連結；只能連結啟用中的教師或牧者帳號 */
  private User linkedUser(String username) {
    if (username == null || username.isBlank()) {
      return null;
    }
    User user =
        users
            .findByUsername(AccountRules.normalize(username))
            .filter(User::isActive)
            .orElseThrow(() -> AccountRules.invalid("linkedUsername", "找不到此帳號"));
    if (user.getRole() != Role.TEACHER && user.getRole() != Role.PASTOR) {
      throw AccountRules.invalid("linkedUsername", "只能連結教師或牧者帳號");
    }
    return user;
  }

  private Lecturer find(UUID id) {
    return lecturers
        .findActive(id)
        .orElseThrow(() -> new BusinessException(ErrorCode.LECTURER_NOT_FOUND));
  }

  private User viewer(UUID id) {
    return users
        .findWithChurchById(id)
        .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
  }
}
