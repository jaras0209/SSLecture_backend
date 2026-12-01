package com.sslecture.stats;

import com.sslecture.common.api.BusinessException;
import com.sslecture.common.api.ErrorCode;
import com.sslecture.common.time.WallClockTime;
import com.sslecture.stats.dto.StatRequest;
import com.sslecture.stats.dto.StatSummary;
import com.sslecture.stats.dto.StatView;
import com.sslecture.user.AccountRules;
import com.sslecture.user.Role;
import com.sslecture.user.User;
import com.sslecture.user.UserRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 年度教學統計（backend_api_spec.md 第 9 節）。教師與牧者填報、查詢自己的；管理員（SS 中央）查詢全部、可代為填報。 */
@Service
public class TeachingStatService {

  private final TeachingStatRepository stats;
  private final UserRepository users;
  private final Clock clock;

  TeachingStatService(TeachingStatRepository stats, UserRepository users, Clock clock) {
    this.stats = stats;
    this.users = users;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public List<StatView> list(UUID viewerId, Integer year, String teacherUsername) {
    User viewer = viewer(viewerId);
    String only;
    if (viewer.getRole() == Role.ADMIN) {
      only =
          teacherUsername == null || teacherUsername.isBlank()
              ? null
              : AccountRules.normalize(teacherUsername);
    } else if (viewer.getRole() == Role.TEACHER || viewer.getRole() == Role.PASTOR) {
      only = viewer.getUsername();
    } else {
      throw new BusinessException(ErrorCode.FORBIDDEN);
    }
    return stats.findByYear(year == null ? null : year.shortValue()).stream()
        .filter(s -> only == null || s.getTeacher().getUsername().equals(only))
        .map(StatView::of)
        .toList();
  }

  /** 有則更新、無則新增；四項必填、非負整數；年度 2020–明年 */
  @Transactional
  public StatView put(UUID viewerId, String teacherUsername, int year, StatRequest r) {
    User viewer = viewer(viewerId);
    User teacher =
        users
            .findByUsername(AccountRules.normalize(teacherUsername))
            .filter(
                u -> u.isActive() && (u.getRole() == Role.TEACHER || u.getRole() == Role.PASTOR))
            .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
    if (viewer.getRole() != Role.ADMIN && !viewer.getId().equals(teacher.getId())) {
      throw new BusinessException(ErrorCode.FORBIDDEN);
    }
    int thisYear = LocalDate.now(clock.withZone(WallClockTime.TAIPEI)).getYear();
    if (year < 2020 || year > thisYear + 1) {
      throw AccountRules.invalid("year", "須介於 2020 與 " + (thisYear + 1) + " 之間");
    }
    int a = count("oneOnOne30", r.oneOnOne30());
    int b = count("oneToMany30", r.oneToMany30());
    int c = count("oneOnOneShining", r.oneOnOneShining());
    int d = count("oneToManyShining", r.oneToManyShining());
    OffsetDateTime now =
        OffsetDateTime.now(clock)
            .withOffsetSameInstant(ZoneOffset.UTC)
            .truncatedTo(ChronoUnit.MILLIS);
    TeachingStat s =
        stats
            .find(teacher.getId(), (short) year)
            .orElseGet(() -> new TeachingStat(teacher, (short) year, now));
    s.setOneOnOne30(a);
    s.setOneToMany30(b);
    s.setOneOnOneShining(c);
    s.setOneToManyShining(d);
    s.setSubmittedAt(now);
    s.setUpdatedAt(now);
    return StatView.of(stats.saveAndFlush(s));
  }

  /** 管理員：某年度每位教師的人次與全體合計 */
  @Transactional(readOnly = true)
  public StatSummary summary(UUID viewerId, int year) {
    if (viewer(viewerId).getRole() != Role.ADMIN) {
      throw new BusinessException(ErrorCode.FORBIDDEN);
    }
    List<StatSummary.Row> rows =
        stats.findByYear((short) year).stream()
            .map(s -> {
              User t = s.getTeacher();
              int total =
                  s.getOneOnOne30()
                      + s.getOneToMany30()
                      + s.getOneOnOneShining()
                      + s.getOneToManyShining();
              return new StatSummary.Row(
                  t.getUsername(),
                  t.getRealName(),
                  t.getChurch() == null ? null : t.getChurch().getName(),
                  s.getOneOnOne30(),
                  s.getOneToMany30(),
                  s.getOneOnOneShining(),
                  s.getOneToManyShining(),
                  total,
                  s.getSubmittedAt() == null ? null : s.getSubmittedAt().toInstant());
            })
            .toList();
    int a = rows.stream().mapToInt(StatSummary.Row::oneOnOne30).sum();
    int b = rows.stream().mapToInt(StatSummary.Row::oneToMany30).sum();
    int c = rows.stream().mapToInt(StatSummary.Row::oneOnOneShining).sum();
    int d = rows.stream().mapToInt(StatSummary.Row::oneToManyShining).sum();
    return new StatSummary(year, rows, new StatSummary.Totals(a, b, c, d, a + b + c + d));
  }

  private static int count(String field, Integer value) {
    if (value == null) {
      throw AccountRules.invalid(field, "必填");
    }
    if (value < 0) {
      throw AccountRules.invalid(field, "不可為負數");
    }
    return value;
  }

  private User viewer(UUID id) {
    return users
        .findWithChurchById(id)
        .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
  }
}
