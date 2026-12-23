package com.sslecture.shining;

import com.sslecture.care.Visibility;
import com.sslecture.church.Church;
import com.sslecture.church.ChurchRepository;
import com.sslecture.common.api.BusinessException;
import com.sslecture.common.api.ErrorCode;
import com.sslecture.common.time.WallClockTime;
import com.sslecture.shining.dto.LectureEntry;
import com.sslecture.shining.dto.ShiningPatch;
import com.sslecture.shining.dto.ShiningView;
import com.sslecture.shining.dto.ThemeDeleted;
import com.sslecture.shining.dto.ThemeRequest;
import com.sslecture.shining.dto.ThemeView;
import com.sslecture.user.AccountRules;
import com.sslecture.user.Role;
import com.sslecture.user.User;
import com.sslecture.user.UserRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 閃耀計畫與專題主題（backend_api_spec.md 第 7 節）。看得到這位學員的人都可讀；學員本人、看得到他的教師、負責
 * 這間教會的牧者與管理員可修改。主題由該教會的教師與牧者（管理員與沒有所屬教會的牧者不限）管理。
 */
@Service
public class ShiningService {

  /** 信仰清單各類的項目：API 的名稱 → 資料庫的名稱與項目 */
  static final Map<String, String> CATEGORIES =
      Map.of(
          "faithPhase1", "faith_phase1",
          "faithPhase2", "faith_phase2",
          "advancedChallenges", "advanced_challenges");

  /** 紙本「SS閃耀計畫」兩個階段的項目，順序與紙本相同（前端 src/utils/shiningForm.ts 是同一份清單） */
  static final Map<String, List<String>> ITEMS =
      Map.of(
          "faithPhase1",
              List.of(
                  "worship",
                  "prayer",
                  "independent",
                  "reply",
                  "share",
                  "readMatthew",
                  "readMark",
                  "readLuke",
                  "readJohn",
                  "readActs",
                  "readRomans",
                  "personAbraham",
                  "personJacob",
                  "personJoseph",
                  "personMoses",
                  "personDavid",
                  "personDaniel",
                  "personEsther",
                  "personJob",
                  "personPeter",
                  "personPaul",
                  "eduWorship",
                  "eduOffering",
                  "eduPrayer",
                  "eduAffection"),
          "faithPhase2",
              List.of(
                  "courses30",
                  "morningWorship",
                  "churchService",
                  "wednesday",
                  "copySermon",
                  "readOldTestament",
                  "readNewTestament",
                  "bringFriend",
                  "eduDeacon",
                  "eduRelationships",
                  "eduWolmyeongdong"),
          "advancedChallenges", List.of("bookVietnamWar", "bookPath", "bookSaved", "witness"));

  private final ShiningProjectRepository projects;
  private final ShiningLectureRepository lectures;
  private final ThemeRepository themes;
  private final UserRepository users;
  private final ChurchRepository churches;
  private final Visibility visibility;
  private final Clock clock;

  ShiningService(
      ShiningProjectRepository projects,
      ShiningLectureRepository lectures,
      ThemeRepository themes,
      UserRepository users,
      ChurchRepository churches,
      Visibility visibility,
      Clock clock) {
    this.projects = projects;
    this.lectures = lectures;
    this.themes = themes;
    this.users = users;
    this.churches = churches;
    this.visibility = visibility;
    this.clock = clock;
  }

  // ── projects ──────────────────────────────────────────────────────────────

  @Transactional(readOnly = true)
  public ShiningView get(UUID viewerId, String username) {
    User student = student(username);
    if (!visibility.canView(viewer(viewerId), student)) {
      throw new BusinessException(ErrorCode.STUDENT_NOT_VISIBLE);
    }
    ShiningProject p = projects.findByStudentId(student.getId()).orElse(null);
    return view(student, p, p == null ? List.of() : lectures.findByProjects(List.of(p.getId())));
  }

  /** 檢視者看得到的所有學員的閃耀計畫（教師、牧者、家長頁面），一次查出；沒有資料的學員不列出 */
  @Transactional(readOnly = true)
  public Map<String, ShiningView> overview(UUID viewerId) {
    List<User> students =
        visibility.visibleAccounts(viewer(viewerId)).stream()
            .filter(u -> u.getRole() == Role.STUDENT)
            .toList();
    if (students.isEmpty()) {
      return Map.of();
    }
    List<ShiningProject> list =
        projects.findByStudentIds(students.stream().map(User::getId).toList());
    Map<UUID, List<ShiningLecture>> byProject =
        list.isEmpty()
            ? Map.of()
            : lectures.findByProjects(list.stream().map(ShiningProject::getId).toList()).stream()
                .collect(Collectors.groupingBy(l -> l.getProject().getId()));
    Map<String, ShiningView> result = new LinkedHashMap<>();
    for (ShiningProject p : list) {
      result.put(
          p.getStudent().getUsername(),
          view(p.getStudent(), p, byProject.getOrDefault(p.getId(), List.of())));
    }
    return result;
  }

  /** 部分更新；全部檢查通過才寫入 */
  @Transactional
  public ShiningView update(UUID viewerId, String username, ShiningPatch patch) {
    User viewer = viewer(viewerId);
    User student = student(username);
    boolean allowed =
        viewer.getId().equals(student.getId())
            || viewer.getRole() == Role.ADMIN
            || (viewer.getRole() == Role.TEACHER && visibility.canView(viewer, student))
            || visibility.pastorsChurchOf(viewer, student);
    if (!allowed) {
      throw new BusinessException(ErrorCode.FORBIDDEN);
    }
    LocalDate today = LocalDate.now(clock.withZone(WallClockTime.TAIPEI));

    // check everything first
    LocalDate birthday = null;
    if (patch.birthday() != null && !patch.birthday().isBlank()) {
      birthday = date("birthday", patch.birthday());
      if (birthday.isBefore(LocalDate.of(1900, 1, 1)) || birthday.isAfter(today)) {
        throw AccountRules.invalid("birthday", "須介於 1900-01-01 與今天之間");
      }
    }
    checkLength("name", patch.name(), 50);
    checkLength("church", patch.church(), 100);
    checkLength("schoolGrade", patch.schoolGrade(), 50);
    checkLength("customChallenge", patch.customChallenge(), 200);
    Map<String, Map<String, Boolean>> checklists = new LinkedHashMap<>();
    checklists.put("faithPhase1", patch.faithPhase1());
    checklists.put("faithPhase2", patch.faithPhase2());
    checklists.put("advancedChallenges", patch.advancedChallenges());
    checklists.forEach((category, items) -> {
      if (items != null) {
        for (String key : items.keySet()) {
          if (!ITEMS.get(category).contains(key)) {
            throw AccountRules.invalid(category, "沒有這一項：" + key);
          }
        }
      }
    });
    checkLectures("characterLectures", patch.characterLectures(), today);
    checkLectures("comingOfAgeTopics", patch.comingOfAgeTopics(), today);

    OffsetDateTime now = now();
    ShiningProject p =
        projects
            .findByStudentId(student.getId())
            .orElseGet(() -> projects.save(new ShiningProject(student, now)));
    if (patch.name() != null) p.setName(blankToNull(patch.name()));
    if (patch.birthday() != null) p.setBirthday(birthday);
    if (patch.church() != null) p.setChurchName(blankToNull(patch.church()));
    if (patch.schoolGrade() != null) p.setSchoolGrade(blankToNull(patch.schoolGrade()));
    if (patch.customChallenge() != null) p.setCustomChallenge(patch.customChallenge());
    checklists.forEach((category, items) -> {
      if (items == null) {
        return;
      }
      String dbCategory = CATEGORIES.get(category);
      items.forEach((key, checked) -> {
        ChecklistItem item =
            p.getChecklist().stream()
                .filter(i -> i.getCategory().equals(dbCategory) && i.getItemKey().equals(key))
                .findFirst()
                .orElseGet(() -> {
                  ChecklistItem created = new ChecklistItem(p, dbCategory, key);
                  p.getChecklist().add(created);
                  return created;
                });
        item.setChecked(Boolean.TRUE.equals(checked));
        item.setUpdatedAt(now);
      });
    });
    List<ShiningLecture> existing =
        p.getId() == null ? List.of() : lectures.findByProjects(List.of(p.getId()));
    applyLectures(p, existing, "character", patch.characterLectures(), now);
    applyLectures(p, existing, "coming_of_age", patch.comingOfAgeTopics(), now);
    p.setUpdatedAt(now);
    projects.saveAndFlush(p);
    return view(student, p, lectures.findByProjects(List.of(p.getId())));
  }

  private void applyLectures(
      ShiningProject p,
      List<ShiningLecture> existing,
      String type,
      Map<String, LectureEntry> entries,
      OffsetDateTime now) {
    if (entries == null) {
      return;
    }
    entries.forEach((theme, entry) -> {
      ShiningLecture lecture =
          existing.stream()
              .filter(l -> l.getType().equals(type) && l.getThemeName().equals(theme))
              .findFirst()
              .orElse(null);
      if (entry == null) {
        if (lecture != null) {
          lectures.delete(lecture);
        }
        return;
      }
      if (lecture == null) {
        lecture = new ShiningLecture(p, type, theme, now);
      }
      lecture.setSpeakerName(blankToNull(entry.speaker()));
      lecture.setLectureDate(
          entry.date() == null || entry.date().isBlank() ? null : LocalDate.parse(entry.date()));
      lecture.setUpdatedAt(now);
      lectures.save(lecture);
    });
  }

  private static void checkLectures(
      String field, Map<String, LectureEntry> entries, LocalDate today) {
    if (entries == null) {
      return;
    }
    entries.forEach((theme, entry) -> {
      if (theme == null || theme.isBlank()) {
        throw AccountRules.invalid(field, "主題名稱必填");
      }
      AccountRules.checkLength(field, theme, 50);
      if (entry == null) {
        return;
      }
      if (entry.speaker() != null) {
        AccountRules.checkLength(field + ".speaker", entry.speaker().strip(), 50);
      }
      if (entry.date() != null && !entry.date().isBlank()) {
        if (date(field + ".date", entry.date()).isAfter(today)) {
          throw AccountRules.invalid(field + ".date", "不可晚於今天");
        }
      }
    });
  }

  private ShiningView view(User student, ShiningProject p, List<ShiningLecture> list) {
    Map<String, Map<String, Boolean>> checklists = new LinkedHashMap<>();
    for (String category : List.of("faithPhase1", "faithPhase2", "advancedChallenges")) {
      Map<String, Boolean> items = new LinkedHashMap<>();
      for (String key : ITEMS.get(category)) {
        items.put(key, false);
      }
      checklists.put(category, items);
    }
    if (p != null) {
      for (ChecklistItem item : p.getChecklist()) {
        CATEGORIES.forEach((api, db) -> {
          // items of the older form stay in the database but are no longer listed
          if (db.equals(item.getCategory()) && ITEMS.get(api).contains(item.getItemKey())) {
            checklists.get(api).put(item.getItemKey(), item.isChecked());
          }
        });
      }
    }
    Map<String, LectureEntry> character = new LinkedHashMap<>();
    Map<String, LectureEntry> comingOfAge = new LinkedHashMap<>();
    for (ShiningLecture l : list) {
      LectureEntry entry =
          new LectureEntry(
              l.getSpeakerName() == null ? "" : l.getSpeakerName(),
              l.getLectureDate() == null ? "" : l.getLectureDate().toString());
      ("character".equals(l.getType()) ? character : comingOfAge).put(l.getThemeName(), entry);
    }
    return new ShiningView(
        student.getUsername(),
        p == null || p.getName() == null ? "" : p.getName(),
        p == null || p.getBirthday() == null ? "" : p.getBirthday().toString(),
        p == null || p.getChurchName() == null ? "" : p.getChurchName(),
        p == null || p.getSchoolGrade() == null ? "" : p.getSchoolGrade(),
        checklists.get("faithPhase1"),
        checklists.get("faithPhase2"),
        checklists.get("advancedChallenges"),
        p == null || p.getCustomChallenge() == null ? "" : p.getCustomChallenge(),
        character,
        comingOfAge,
        p == null ? null : p.getUpdatedAt().toInstant());
  }

  // ── themes ────────────────────────────────────────────────────────────────

  @Transactional(readOnly = true)
  public List<ThemeView> themes(String church, String type) {
    String dbType = type == null || type.isBlank() ? null : dbType(type);
    return themes.findAllActive().stream()
        .filter(t ->
            church == null || church.isBlank() || t.getChurch().getName().equals(church.strip()))
        .filter(t -> dbType == null || t.getType().equals(dbType))
        .map(ShiningService::themeView)
        .toList();
  }

  /** 新增在最後；同名的停用主題重新啟用 */
  @Transactional
  public ThemeView addTheme(UUID viewerId, ThemeRequest r) {
    Church church = church(r.church());
    requireThemeManager(viewer(viewerId), church);
    String type = dbType(r.type());
    String name = themeName(r.name());
    Theme existing = themes.findByName(church, type, name).orElse(null);
    if (existing != null && existing.isActive()) {
      throw new BusinessException(ErrorCode.THEME_EXISTS);
    }
    int order = themes.maxSortOrder(church, type) + 1;
    Theme theme = existing != null ? existing : new Theme(church, type, name, order);
    theme.setActive(true);
    theme.setSortOrder(order);
    return themeView(themes.saveAndFlush(theme));
  }

  /** 改名：同一個交易中，這間教會的學員登記在舊名稱下的講座改到新名稱（5.3） */
  @Transactional
  public ThemeView renameTheme(UUID viewerId, String id, String newName) {
    Theme theme = theme(id);
    requireThemeManager(viewer(viewerId), theme.getChurch());
    String name = themeName(newName);
    if (name.equals(theme.getName())) {
      return themeView(theme);
    }
    Theme other = themes.findByName(theme.getChurch(), theme.getType(), name).orElse(null);
    if (other != null && other.isActive()) {
      throw new BusinessException(ErrorCode.THEME_EXISTS);
    }
    if (other != null) {
      // a deleted theme had that name: it gives the name up
      themes.delete(other);
      themes.flush();
    }
    // A student who already has a lecture under the new name keeps theirs; the old one stays
    java.util.Set<UUID> taken =
        lectures.findByTheme(theme.getChurch(), theme.getType(), name).stream()
            .map(l -> l.getProject().getId())
            .collect(Collectors.toSet());
    for (ShiningLecture l :
        lectures.findByTheme(theme.getChurch(), theme.getType(), theme.getName())) {
      if (!taken.contains(l.getProject().getId())) {
        l.setThemeName(name);
      }
    }
    theme.setName(name);
    return themeView(themes.saveAndFlush(theme));
  }

  /** 停用；學員已登記的講座保留為歷史，回應說明有幾位學員登記過 */
  @Transactional
  public ThemeDeleted deleteTheme(UUID viewerId, String id) {
    Theme theme = theme(id);
    requireThemeManager(viewer(viewerId), theme.getChurch());
    theme.setActive(false);
    long count = lectures.countStudentsWith(theme.getChurch(), theme.getType(), theme.getName());
    return new ThemeDeleted(theme.getId().toString(), count);
  }

  private static void requireThemeManager(User viewer, Church church) {
    boolean allowed =
        switch (viewer.getRole()) {
          case ADMIN -> true;
          case PASTOR ->
              viewer.getChurch() == null
                  || Objects.equals(viewer.getChurch().getId(), church.getId());
          case TEACHER ->
              viewer.getChurch() != null
                  && Objects.equals(viewer.getChurch().getId(), church.getId());
          default -> false;
        };
    if (!allowed) {
      throw new BusinessException(ErrorCode.FORBIDDEN);
    }
  }

  private static ThemeView themeView(Theme t) {
    return new ThemeView(
        t.getId().toString(),
        t.getChurch().getName(),
        "character".equals(t.getType()) ? "character" : "comingOfAge",
        t.getName(),
        t.getSortOrder());
  }

  private static String dbType(String type) {
    return switch (type == null ? "" : type) {
      case "character" -> "character";
      case "comingOfAge" -> "coming_of_age";
      default -> throw AccountRules.invalid("type", "只能是 character 或 comingOfAge");
    };
  }

  private static String themeName(String raw) {
    String name = raw == null ? "" : raw.strip();
    if (name.isEmpty()) {
      throw AccountRules.invalid("name", "必填");
    }
    AccountRules.checkLength("name", name, 50);
    return name;
  }

  private Theme theme(String id) {
    try {
      return themes
          .findById(UUID.fromString(id))
          .filter(Theme::isActive)
          .orElseThrow(() -> AccountRules.invalid("themeId", "找不到此主題"));
    } catch (IllegalArgumentException ex) {
      throw AccountRules.invalid("themeId", "找不到此主題");
    }
  }

  private Church church(String name) {
    if (name == null || name.isBlank()) {
      throw new BusinessException(ErrorCode.CHURCH_REQUIRED);
    }
    return churches
        .findByName(name.strip())
        .orElseThrow(() -> AccountRules.invalid("church", "找不到此教會"));
  }

  // ── common ────────────────────────────────────────────────────────────────

  private static LocalDate date(String field, String raw) {
    try {
      return LocalDate.parse(raw.strip());
    } catch (DateTimeParseException ex) {
      throw AccountRules.invalid(field, "格式須為 YYYY-MM-DD");
    }
  }

  private static void checkLength(String field, String value, int max) {
    if (value != null) {
      AccountRules.checkLength(field, value.strip(), max);
    }
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.strip();
  }

  private User student(String username) {
    return users
        .findByUsername(AccountRules.normalize(username))
        .filter(u -> u.isActive() && u.getRole() == Role.STUDENT)
        .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
  }

  private User viewer(UUID id) {
    return users
        .findWithChurchById(id)
        .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
  }

  private OffsetDateTime now() {
    return OffsetDateTime.now(clock)
        .withOffsetSameInstant(ZoneOffset.UTC)
        .truncatedTo(ChronoUnit.MILLIS);
  }
}
