package com.sslecture.care;

import com.sslecture.auth.session.SessionService;
import com.sslecture.booking.BookingAttendeeRepository;
import com.sslecture.care.dto.AssignmentRequest;
import com.sslecture.care.dto.AssignmentView;
import com.sslecture.care.dto.ChildrenView;
import com.sslecture.care.dto.GenderResult;
import com.sslecture.care.dto.Member;
import com.sslecture.care.dto.ParentsView;
import com.sslecture.care.dto.RecentBinding;
import com.sslecture.church.Church;
import com.sslecture.church.ChurchRepository;
import com.sslecture.common.api.BusinessException;
import com.sslecture.common.api.ErrorCode;
import com.sslecture.common.jpa.CodedEnum;
import com.sslecture.user.AccountRules;
import com.sslecture.user.Gender;
import com.sslecture.user.ParentChild;
import com.sslecture.user.ParentChildRepository;
import com.sslecture.user.Role;
import com.sslecture.user.User;
import com.sslecture.user.UserRepository;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 關懷：可見範圍內的帳號、關懷配對、家長綁定、性別（backend_api_spec.md 第 6 節）。權限都經過 {@link Visibility}。 */
@Service
public class CareService {

  private final UserRepository users;
  private final StudentAssignmentRepository assignments;
  private final ParentChildRepository parentChildren;
  private final Visibility visibility;
  private final ChurchRepository churches;
  private final SessionService sessions;
  private final BookingAttendeeRepository attendees;
  private final java.time.Clock clock;
  private final com.sslecture.audit.AuditLog audit;

  CareService(
      UserRepository users,
      StudentAssignmentRepository assignments,
      ParentChildRepository parentChildren,
      Visibility visibility,
      ChurchRepository churches,
      SessionService sessions,
      BookingAttendeeRepository attendees,
      java.time.Clock clock,
      com.sslecture.audit.AuditLog audit) {
    this.users = users;
    this.assignments = assignments;
    this.parentChildren = parentChildren;
    this.visibility = visibility;
    this.churches = churches;
    this.sessions = sessions;
    this.attendees = attendees;
    this.clock = clock;
    this.audit = audit;
  }

  // ── 列表 ──────────────────────────────────────────────────────────────────

  /** 檢視者的頁面需要的帳號（自己，加上看得到的人） */
  @Transactional(readOnly = true)
  public List<Member> members(UUID viewerId) {
    return members(viewerId, null);
  }

  /** 同上，只列 {@code church} 的帳號（{@code null} 或空白表示不篩選） */
  @Transactional(readOnly = true)
  public List<Member> members(UUID viewerId, String church) {
    User viewer = viewer(viewerId);
    List<User> accounts = visibility.visibleAccounts(viewer, churchFilter(church));
    // 家長的孩子一次查出，不是每位家長查一次
    List<UUID> parents =
        accounts.stream().filter(u -> u.getRole() == Role.PARENT).map(User::getId).toList();
    Map<UUID, List<String>> children = new HashMap<>();
    if (!parents.isEmpty()) {
      for (Object[] row : parentChildren.findChildUsernamesOf(parents)) {
        children
            .computeIfAbsent((UUID) row[0], k -> new java.util.ArrayList<>())
            .add((String) row[1]);
      }
    }
    Map<UUID, OffsetDateTime> lastUsed =
        sessions.lastUsed(accounts.stream().map(User::getId).toList());
    Map<UUID, OffsetDateTime> attended = new HashMap<>();
    for (Object[] row :
        attendees.findLastAttended(
            accounts.stream().filter(u -> u.getRole() == Role.STUDENT).map(User::getId).toList())) {
      attended.put((UUID) row[0], (OffsetDateTime) row[1]);
    }
    return accounts.stream()
        .map(u ->
            toMember(
                u,
                u.getRole() == Role.PARENT ? children.getOrDefault(u.getId(), List.of()) : null,
                attended.get(u.getId()),
                lastUsed.get(u.getId())))
        .toList();
  }

  private Church churchFilter(String name) {
    if (name == null || name.isBlank()) {
      return null;
    }
    return churches
        .findByName(name.strip())
        .orElseThrow(() -> AccountRules.invalid("church", "找不到此教會"));
  }

  /** 檢視者看得到的學員的關懷配對 */
  @Transactional(readOnly = true)
  public List<AssignmentView> assignments(UUID viewerId) {
    return assignments(viewerId, null);
  }

  /** 同上，只列 {@code church} 的學員（{@code null} 或空白表示不篩選） */
  @Transactional(readOnly = true)
  public List<AssignmentView> assignments(UUID viewerId, String church) {
    User viewer = viewer(viewerId);
    List<UUID> students =
        visibility.visibleAccounts(viewer, churchFilter(church)).stream()
            .filter(u -> u.getRole() == Role.STUDENT)
            .map(User::getId)
            .toList();
    if (students.isEmpty()) {
      return List.of();
    }
    return assignments.findByStudentIds(students).stream()
        .filter(a -> !a.isEmpty())
        .map(CareService::view)
        .toList();
  }

  // ── 關懷配對 ──────────────────────────────────────────────────────────────

  @Transactional(readOnly = true)
  public AssignmentView assignment(UUID viewerId, String studentUsername) {
    User viewer = viewer(viewerId);
    User student = student(studentUsername);
    if (!visibility.canView(viewer, student)) {
      throw new BusinessException(ErrorCode.STUDENT_NOT_VISIBLE);
    }
    return assignments
        .findByStudentId(student.getId())
        .map(CareService::view)
        .orElse(AssignmentView.of(student, null, null));
  }

  /**
   * 設定輔導教師、分區牧者。
   *
   * <ul>
   *   <li>教師：只能把自己設為輔導教師，且看得到這位學員
   *   <li>牧者：負責這位學員的教會；可指派任何看得到他的教師，分區牧者只能設為自己
   *   <li>管理員：任何人
   * </ul>
   *
   * 輔導教師須看得到學員（同教會、同性別），否則 403 STUDENT_NOT_VISIBLE。
   */
  @Transactional
  public AssignmentView assign(UUID viewerId, String studentUsername, AssignmentRequest request) {
    User viewer = viewer(viewerId);
    User student = student(studentUsername);
    StudentAssignment assignment = lockAssignment(student);

    if (request.teacher() != null) {
      User teacher = member(request.teacher(), "teacher");
      boolean allowed =
          viewer.getRole() == Role.ADMIN
              || visibility.pastorsChurchOf(viewer, student)
              || (viewer.getRole() == Role.TEACHER && viewer.getId().equals(teacher.getId()));
      if (!allowed) {
        throw new BusinessException(ErrorCode.FORBIDDEN);
      }
      if (teacher.getRole() != Role.TEACHER) {
        throw AccountRules.invalid("teacher", "不是教師帳號");
      }
      if (!visibility.canMentor(teacher, student)) {
        throw new BusinessException(ErrorCode.STUDENT_NOT_VISIBLE);
      }
      assignment.setTeacher(teacher);
    }
    if (request.pastor() != null) {
      User pastor = member(request.pastor(), "pastor");
      boolean allowed =
          viewer.getRole() == Role.ADMIN
              || (visibility.pastorsChurchOf(viewer, student)
                  && viewer.getId().equals(pastor.getId()));
      if (!allowed) {
        throw new BusinessException(ErrorCode.FORBIDDEN);
      }
      if (!visibility.pastorsChurchOf(pastor, student)) {
        throw AccountRules.invalid("pastor", "須為學員所屬教會的牧者");
      }
      assignment.setPastor(pastor);
    }
    if (assignment.isEmpty()) {
      assignments.delete(assignment); // nothing was set: don't keep the empty row
    }
    return view(assignment);
  }

  /** 移除一種關懷角色：管理員、負責這間教會的牧者，或教師移除自己的輔導 */
  @Transactional
  public void unassign(UUID viewerId, String studentUsername, String role) {
    User viewer = viewer(viewerId);
    User student = student(studentUsername);
    boolean teacherRole =
        switch (role) {
          case "teacher" -> true;
          case "pastor" -> false;
          default -> throw AccountRules.invalid("role", "只能是 teacher 或 pastor");
        };
    StudentAssignment assignment = assignments.findForUpdate(student.getId()).orElse(null);
    User current =
        assignment == null ? null : teacherRole ? assignment.getTeacher() : assignment.getPastor();
    boolean allowed =
        viewer.getRole() == Role.ADMIN
            || visibility.pastorsChurchOf(viewer, student)
            || (current != null && current.getId().equals(viewer.getId()));
    if (!allowed) {
      throw new BusinessException(ErrorCode.FORBIDDEN);
    }
    if (assignment == null || current == null) {
      return;
    }
    if (teacherRole) {
      assignment.setTeacher(null);
    } else {
      assignment.setPastor(null);
    }
    if (assignment.isEmpty()) {
      assignments.delete(assignment);
    }
  }

  // ── 家長綁定 ──────────────────────────────────────────────────────────────

  /** 家長綁定的孩子：家長本人、負責的牧者、管理員 */
  @Transactional(readOnly = true)
  public ChildrenView children(UUID viewerId, String parentUsername) {
    User viewer = viewer(viewerId);
    User parent = member(parentUsername, "parentUsername");
    if (!(viewer.getId().equals(parent.getId()) || managesChurchOf(viewer, parent))) {
      throw new BusinessException(ErrorCode.FORBIDDEN);
    }
    return new ChildrenView(
        parent.getUsername(), parentChildren.findChildUsernames(parent.getId()));
  }

  /** 最近幾天內新綁定的家長顯示多久 */
  public static final int RECENT_BINDING_DAYS = 14;

  /**
   * 最近 {@value #RECENT_BINDING_DAYS} 天新綁定的家長（家長以邀請碼註冊時自己填孩子的帳號，綁定立即生效）：
   * 輔導教師看自己輔導的學員，牧者看負責的教會，管理員看全部；其他角色沒有。
   */
  @Transactional(readOnly = true)
  public List<RecentBinding> recentBindings(UUID viewerId) {
    User viewer = viewer(viewerId);
    if (viewer.getRole() != Role.ADMIN
        && viewer.getRole() != Role.PASTOR
        && viewer.getRole() != Role.TEACHER) {
      return List.of();
    }
    java.util.function.Predicate<User> mine =
        switch (viewer.getRole()) {
          case ADMIN -> s -> true;
          case PASTOR -> s -> visibility.pastorsChurchOf(viewer, s);
          case TEACHER -> {
            java.util.Set<UUID> mentored =
                assignments.findByTeacherId(viewer.getId()).stream()
                    .map(a -> a.getStudent().getId())
                    .collect(java.util.stream.Collectors.toSet());
            yield s -> mentored.contains(s.getId());
          }
          default -> s -> false;
        };
    OffsetDateTime since = OffsetDateTime.now(clock).minusDays(RECENT_BINDING_DAYS);
    return parentChildren.findBoundSince(since).stream()
        .filter(row -> mine.test((User) row[1]))
        .map(row -> {
          User parent = (User) row[0];
          String name =
              parent.getDisplayName() == null || parent.getDisplayName().isBlank()
                  ? parent.getUsername()
                  : parent.getDisplayName();
          return new RecentBinding(
              parent.getUsername(),
              name,
              ((User) row[1]).getUsername(),
              ((OffsetDateTime) row[2]).toInstant());
        })
        .toList();
  }

  /** 綁定某學員的家長：負責的牧者、管理員 */
  @Transactional(readOnly = true)
  public ParentsView parents(UUID viewerId, String studentUsername) {
    User viewer = viewer(viewerId);
    User student = student(studentUsername);
    if (!managesChurchOf(viewer, student)) {
      throw new BusinessException(ErrorCode.FORBIDDEN);
    }
    return new ParentsView(
        student.getUsername(), parentChildren.findParentUsernames(student.getId()));
  }

  /** 綁定（已綁定則不變）：家長與學員須同教會；負責的牧者、管理員 */
  @Transactional
  public ChildrenView bind(UUID viewerId, String parentUsername, String studentUsername) {
    User viewer = viewer(viewerId);
    User[] pair = bindingPair(viewer, parentUsername, studentUsername);
    if (!parentChildren.existsById(new ParentChild.Key(pair[0].getId(), pair[1].getId()))) {
      audit.record(
          viewer.getUsername(),
          com.sslecture.audit.AuditAction.PARENT_BIND,
          pair[0].getUsername(),
          Map.of("student", pair[1].getUsername()));
    }
    parentChildren.bind(pair[0].getId(), pair[1].getId());
    return new ChildrenView(
        pair[0].getUsername(), parentChildren.findChildUsernames(pair[0].getId()));
  }

  @Transactional
  public ChildrenView unbind(UUID viewerId, String parentUsername, String studentUsername) {
    User viewer = viewer(viewerId);
    User[] pair = bindingPair(viewer, parentUsername, studentUsername);
    ParentChild.Key key = new ParentChild.Key(pair[0].getId(), pair[1].getId());
    if (parentChildren.existsById(key)) {
      audit.record(
          viewer.getUsername(),
          com.sslecture.audit.AuditAction.PARENT_UNBIND,
          pair[0].getUsername(),
          Map.of("student", pair[1].getUsername()));
    }
    parentChildren.deleteById(key);
    parentChildren.flush();
    return new ChildrenView(
        pair[0].getUsername(), parentChildren.findChildUsernames(pair[0].getId()));
  }

  private User[] bindingPair(User viewer, String parentUsername, String studentUsername) {
    User parent = member(parentUsername, "parentUsername");
    User student = member(studentUsername, "studentUsername");
    if (!managesChurchOf(viewer, student)) {
      throw new BusinessException(ErrorCode.FORBIDDEN);
    }
    if (parent.getRole() != Role.PARENT || student.getRole() != Role.STUDENT) {
      throw AccountRules.invalid("parentUsername", "須為家長與學員帳號");
    }
    if (parent.getChurch() == null
        || student.getChurch() == null
        || !Objects.equals(parent.getChurch().getId(), student.getChurch().getId())) {
      throw AccountRules.invalid("studentUsername", "家長與學員須在同一間教會");
    }
    return new User[] {parent, student};
  }

  // ── 性別 ──────────────────────────────────────────────────────────────────

  /** 設定或清除教師、學員的性別：負責的牧者、管理員（使用者不能自己設定）。回應說明是否有輔導教師因此看不到他輔導的學員。 */
  @Transactional
  public GenderResult setGender(UUID viewerId, String username, String gender) {
    User viewer = viewer(viewerId);
    User target = member(username, "username");
    if (!managesChurchOf(viewer, target)) {
      throw new BusinessException(ErrorCode.FORBIDDEN);
    }
    if (target.getRole() != Role.STUDENT && target.getRole() != Role.TEACHER) {
      throw AccountRules.invalid("gender", "只有學員與教師需要設定性別");
    }
    target.setGender(parseGender(gender));
    users.save(target);
    return new GenderResult(target.getUsername(), target.getGender(), mentorMismatch(target));
  }

  /** 改變後，是否有輔導教師看不到他輔導的學員 */
  private boolean mentorMismatch(User changed) {
    if (changed.getRole() == Role.STUDENT) {
      return assignments
          .findByStudentId(changed.getId())
          .map(StudentAssignment::getTeacher)
          .filter(t -> !visibility.canMentor(t, changed))
          .isPresent();
    }
    // 這位教師輔導的學員，一次查出
    return assignments.findByTeacherId(changed.getId()).stream()
        .anyMatch(a -> !visibility.canMentor(changed, a.getStudent()));
  }

  private static Gender parseGender(String code) {
    if (code == null || code.isBlank()) {
      return null;
    }
    try {
      return CodedEnum.fromCode(Gender.class, code.strip());
    } catch (IllegalArgumentException ex) {
      throw AccountRules.invalid("gender", "只能是 male、female 或 null");
    }
  }

  // ── helpers ───────────────────────────────────────────────────────────────

  /** 管理員，或負責 {@code member} 所屬教會的牧者 */
  private boolean managesChurchOf(User viewer, User member) {
    return viewer.getRole() == Role.ADMIN || visibility.pastorsChurchOf(viewer, member);
  }

  private User viewer(UUID id) {
    return users
        .findWithChurchById(id)
        .filter(User::isActive)
        .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
  }

  private User member(String username, String field) {
    String name = AccountRules.normalize(username);
    if (name.isEmpty()) {
      throw AccountRules.invalid(field, "必填");
    }
    return users
        .findByUsername(name)
        .filter(User::isActive)
        .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
  }

  /** 這位學員的配對，鎖住直到交易結束（還沒有就先建立空的一列） */
  private StudentAssignment lockAssignment(User student) {
    assignments.createIfMissing(student.getId());
    return assignments.findForUpdate(student.getId()).orElseThrow();
  }

  private User student(String username) {
    User user = member(username, "studentUsername");
    if (user.getRole() != Role.STUDENT) {
      throw AccountRules.invalid("studentUsername", "不是學員帳號");
    }
    return user;
  }

  private Member toMember(
      User u, List<String> childUsernames, OffsetDateTime attended, OffsetDateTime lastUsed) {
    OffsetDateTime login = u.getLastLoginAt();
    boolean usedSince = lastUsed != null && (login == null || lastUsed.isAfter(login));
    return new Member(
        u.getUsername(),
        u.getRole(),
        u.getChurch() == null ? null : u.getChurch().getName(),
        u.getDisplayName(),
        u.getRealName(),
        u.getGender(),
        u.getAvatarUrl(),
        u.getLoginMethod(),
        childUsernames,
        instant(u.getCreatedAt()),
        instant(attended),
        instant(login),
        instant(usedSince ? lastUsed : login));
  }

  private static AssignmentView view(StudentAssignment a) {
    return AssignmentView.of(a.getStudent(), a.getTeacher(), a.getPastor());
  }

  private static java.time.Instant instant(OffsetDateTime time) {
    return time == null ? null : time.toInstant();
  }
}
