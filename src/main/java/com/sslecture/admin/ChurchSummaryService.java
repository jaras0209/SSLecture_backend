package com.sslecture.admin;

import com.sslecture.church.Church;
import com.sslecture.church.ChurchRepository;
import com.sslecture.common.api.BusinessException;
import com.sslecture.common.api.ErrorCode;
import com.sslecture.course.CourseRepository;
import com.sslecture.progress.ListenSessionRepository;
import com.sslecture.progress.SessionRow;
import com.sslecture.user.Role;
import com.sslecture.user.User;
import com.sslecture.user.UserRepository;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 各教會的統計（backend_api_spec.md〈GET /admin/church-summary〉）：教師、學員人數，與學員平均完成的課程比例。
 * 管理員看全部；牧者只看自己負責的教會（沒有所屬教會的牧者看全部）。
 */
@Service
public class ChurchSummaryService {

  /** 一間教會；{@code completionRate} 為 0–1 */
  public record Summary(String church, int teacherCount, int studentCount, double completionRate) {}

  private final ChurchRepository churches;
  private final UserRepository users;
  private final CourseRepository courses;
  private final ListenSessionRepository listens;

  ChurchSummaryService(
      ChurchRepository churches,
      UserRepository users,
      CourseRepository courses,
      ListenSessionRepository listens) {
    this.churches = churches;
    this.users = users;
    this.courses = courses;
    this.listens = listens;
  }

  @Transactional(readOnly = true)
  public List<Summary> summaries(UUID viewerId) {
    User viewer =
        users
            .findWithChurchById(viewerId)
            .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
    boolean all =
        viewer.getRole() == Role.ADMIN
            || (viewer.getRole() == Role.PASTOR && viewer.getChurch() == null);
    if (!all && viewer.getRole() != Role.PASTOR) {
      throw new BusinessException(ErrorCode.FORBIDDEN);
    }
    List<User> members = users.findAllActive();
    List<UUID> studentIds =
        members.stream().filter(u -> u.getRole() == Role.STUDENT).map(User::getId).toList();
    Set<String> courseIds =
        courses.findAllActive().stream().map(c -> c.getId()).collect(Collectors.toSet());
    // the active courses each student has heard, in one query
    Map<UUID, Set<String>> heard =
        studentIds.isEmpty()
            ? Map.of()
            : listens.findRows(studentIds).stream()
                .filter(r -> courseIds.contains(r.courseId()))
                .collect(
                    Collectors.groupingBy(
                        SessionRow::studentId,
                        Collectors.mapping(
                            SessionRow::courseId, Collectors.toCollection(HashSet::new))));

    return churches.findAll().stream()
        .filter(Church::isActive)
        .filter(c -> all || Objects.equals(c.getId(), viewer.getChurch().getId()))
        .map(c -> {
          List<User> here =
              members.stream()
                  .filter(u ->
                      u.getChurch() != null && Objects.equals(u.getChurch().getId(), c.getId()))
                  .toList();
          List<User> students = here.stream().filter(u -> u.getRole() == Role.STUDENT).toList();
          int teachers = (int) here.stream().filter(u -> u.getRole() == Role.TEACHER).count();
          double rate =
              students.isEmpty() || courseIds.isEmpty()
                  ? 0
                  : students.stream()
                          .mapToDouble(s ->
                              heard.getOrDefault(s.getId(), Set.of()).size()
                                  / (double) courseIds.size())
                          .sum()
                      / students.size();
          return new Summary(
              c.getName(), teachers, students.size(), Math.round(rate * 1000) / 1000.0);
        })
        .toList();
  }
}
