package com.sslecture.progress;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.sslecture.common.time.WallClockTime;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * 課程、講師、聽課紀錄與進度（backend_api_spec.md 第 3–5 節）的整合測試。
 *
 * <p>每個測試建立自己的帳號：教會 A（愛與話語）有男教師、男學員 s1、s2、女學員 sf、牧者、家長（綁定 s1）； 教會 B（主大明）有一位教師。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProgressApiTests {

  private static final AtomicInteger SEQ = new AtomicInteger();
  private static final String A = "愛與話語";
  private static final String B = "主大明";

  @Autowired MockMvc mvc;
  @Autowired JdbcTemplate jdbc;

  private String admin;
  private String p;

  @BeforeEach
  void setUp() throws Exception {
    jdbc.update("DELETE FROM auth_attempts");
    admin = token("admin", "123456");
    p = "g" + SEQ.incrementAndGet() + ".";
    create("t", "teacher", A, "male");
    create("s1", "student", A, "male");
    create("s2", "student", A, "male");
    create("sf", "student", A, "female");
    create("pa", "pastor", A, null);
    create("par", "parent", A, null);
    create("tb", "teacher", B, "male");
    call(put("/parents/" + p + "par/children/" + p + "s1"), admin, null).andExpect(status().isOk());
  }

  // ─── helpers ───────────────────────────────────────────────────────────────

  private String token(String username, String password) throws Exception {
    String body =
        mvc.perform(
                post("/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"identifier\": \"%s\", \"password\": \"%s\"}"
                            .formatted(username, password)))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return JsonPath.read(body, "$.data.accessToken");
  }

  /** 這個測試的帳號（第一次登入須換密碼的設定先取消） */
  private String as(String name) throws Exception {
    jdbc.update("UPDATE users SET must_change_password = FALSE WHERE username = ?", p + name);
    return token(p + name, "Temp-123");
  }

  private void create(String name, String role, String church, String gender) throws Exception {
    call(
            post("/admin/users"),
            admin,
            "{\"username\": \"%s\", \"password\": \"Temp-123\", \"role\": \"%s\", \"church\": \"%s\"}"
                .formatted(p + name, role, church))
        .andExpect(status().isOk());
    if (gender != null) {
      call(put("/admin/users/" + p + name), admin, "{\"gender\": \"%s\"}".formatted(gender))
          .andExpect(status().isOk());
    }
  }

  private ResultActions call(MockHttpServletRequestBuilder request, String token, String json)
      throws Exception {
    request.header("Authorization", "Bearer " + token);
    if (json != null) {
      request.contentType(MediaType.APPLICATION_JSON).content(json);
    }
    return mvc.perform(request);
  }

  private String sessions(String student, String course) {
    return "/progress/" + p + student + "/" + course + "/sessions";
  }

  private static String listen(String lecturer, String at, String notes) {
    return "{\"lecturer\": \"%s\", \"listenedAt\": \"%s\", \"notes\": \"%s\"}"
        .formatted(lecturer, at, notes);
  }

  /** 台灣時間，現在加上幾分鐘 */
  private static String taipeiIn(int minutes) {
    return LocalDateTime.now(WallClockTime.TAIPEI)
        .plusMinutes(minutes)
        .format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"));
  }

  /** 學員登記一次聽課，回傳紀錄的 id */
  private String add(String student, String course, String lecturer, String at) throws Exception {
    String body =
        call(post(sessions(student, course)), as(student), listen(lecturer, at, "心得"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return JsonPath.read(body, "$.data.id");
  }

  // ─── courses ───────────────────────────────────────────────────────────────

  @Nested
  class Courses {

    @Test
    void listsTheCoursesInOrderAndByCategory() throws Exception {
      String s1 = as("s1");
      call(get("/courses"), s1, null)
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.data.total").value(30))
          .andExpect(jsonPath("$.data.items[0].id").value("bible-01"))
          .andExpect(jsonPath("$.data.items[0].duration").value(180));
      call(get("/courses").param("category", "lecture"), s1, null)
          .andExpect(jsonPath("$.data.items[*].category", not(hasItem("bible"))));
    }

    @Test
    void aCourseListsItsLecturers() throws Exception {
      call(
              post("/lecturers"),
              as("t"),
              "{\"name\": \"%sname\", \"title\": \"牧師\", \"church\": \"%s\", \"courseIds\": [\"bible-02\"]}"
                  .formatted(p, A))
          .andExpect(status().isOk());
      call(get("/courses/bible-02"), as("s1"), null)
          .andExpect(jsonPath("$.data.lecturers[*].name", hasItem(p + "name")));
      call(get("/courses/nope"), as("s1"), null)
          .andExpect(status().isNotFound())
          .andExpect(jsonPath("$.error.code").value("COURSE_NOT_FOUND"));
    }
  }

  // ─── lecturers ─────────────────────────────────────────────────────────────

  @Nested
  class Lecturers {

    private String lecturer(String token, String name, String title, String church, String linked)
        throws Exception {
      return call(
              post("/lecturers"),
              token,
              ("{\"name\": \"%s\", \"title\": \"%s\", \"church\": \"%s\","
                      + " \"courseIds\": [\"bible-01\", \"lecture-02\"]%s}")
                  .formatted(
                      name,
                      title,
                      church,
                      linked == null ? "" : ", \"linkedUsername\": \"" + linked + "\""))
          .andReturn()
          .getResponse()
          .getContentAsString();
    }

    @Test
    void aTeacherAddsOneForTheirChurchWithTheTitleAsACode() throws Exception {
      String body = lecturer(as("t"), "  " + p + "林 ", "長老", A, p + "t");
      org.assertj.core.api.Assertions.assertThat((String) JsonPath.read(body, "$.data.name"))
          .isEqualTo(p + "林");
      org.assertj.core.api.Assertions.assertThat((String) JsonPath.read(body, "$.data.title"))
          .isEqualTo("elder");
      call(get("/lecturers").param("church", A), as("s1"), null)
          .andExpect(
              jsonPath("$.data.items[?(@.name == '" + p + "林')].linkedUsername")
                  .value(contains(p + "t")))
          .andExpect(
              jsonPath("$.data.items[?(@.name == '" + p + "林')].courseIds[*]")
                  .value(containsInAnyOrder("bible-01", "lecture-02")));
    }

    @Test
    void refusesOtherChurchesDuplicatesAndASecondLinkToTheSameAccount() throws Exception {
      String t = as("t");
      // another church's teacher, a student
      org.assertj.core.api.Assertions.assertThat(lecturer(as("tb"), p + "x", "pastor", A, null))
          .contains("FORBIDDEN");
      org.assertj.core.api.Assertions.assertThat(lecturer(as("s1"), p + "x", "pastor", A, null))
          .contains("FORBIDDEN");
      lecturer(t, p + "dup", "pastor", A, p + "t");
      org.assertj.core.api.Assertions.assertThat(lecturer(t, p + "dup", "牧師", A, null))
          .contains("LECTURER_EXISTS");
      // the same name with another title is another person
      org.assertj.core.api.Assertions.assertThat(lecturer(t, p + "dup", "elder", A, null))
          .contains("\"success\":true");
      org.assertj.core.api.Assertions.assertThat(lecturer(t, p + "other", "pastor", A, p + "t"))
          .contains("LECTURER_ACCOUNT_LINKED");
      // only teachers and pastors can be linked
      org.assertj.core.api.Assertions.assertThat(lecturer(t, p + "y", "pastor", A, p + "s1"))
          .contains("VALIDATION_ERROR");
      org.assertj.core.api.Assertions.assertThat(lecturer(t, " ", "pastor", A, null))
          .contains("VALIDATION_ERROR");
    }

    @Test
    void updatesKeepingOrDroppingTheLinkAndDeletesByDeactivating() throws Exception {
      String t = as("t");
      String id = JsonPath.read(lecturer(t, p + "z", "pastor", A, p + "t"), "$.data.id");
      // no linkedUsername: the link stays
      call(
              put("/lecturers/" + id),
              t,
              "{\"name\": \"%sz2\", \"title\": \"pastor\", \"courseIds\": [\"bible-03\"]}"
                  .formatted(p))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.data.name").value(p + "z2"))
          .andExpect(jsonPath("$.data.church").value(A))
          .andExpect(jsonPath("$.data.linkedUsername").value(p + "t"))
          .andExpect(jsonPath("$.data.courseIds").value(contains("bible-03")));
      // an empty one drops it
      call(
              put("/lecturers/" + id),
              t,
              "{\"name\": \"%sz2\", \"title\": \"pastor\", \"courseIds\": [], \"linkedUsername\": \"\"}"
                  .formatted(p))
          .andExpect(jsonPath("$.data.linkedUsername").doesNotExist());
      call(put("/lecturers/" + id), as("tb"), "{\"name\": \"x\", \"title\": \"pastor\"}")
          .andExpect(status().isForbidden());
      call(delete("/lecturers/" + id), t, null).andExpect(status().isOk());
      call(get("/lecturers"), t, null).andExpect(jsonPath("$.data.items[*].id", not(hasItem(id))));
      // the name is free again
      org.assertj.core.api.Assertions.assertThat(lecturer(t, p + "z2", "pastor", A, null))
          .contains("\"success\":true");
      call(delete("/lecturers/not-an-id"), t, null).andExpect(status().isNotFound());
    }
  }

  // ─── listen sessions ───────────────────────────────────────────────────────

  @Nested
  class Sessions {

    @Test
    void aStudentRecordsListensAndTheCourseCountsAsDone() throws Exception {
      String s1 = as("s1");
      call(post(sessions("s1", "bible-01")), s1, listen(" 張牧師 ", "2026-01-02T10:00", "好"))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.data.lecturer").value("張牧師"))
          .andExpect(jsonPath("$.data.listenedAt").value("2026-01-02T10:00"))
          .andExpect(jsonPath("$.data.courseCompleted").value(true));
      add("s1", "bible-01", "陳傳道", "2026-01-05T19:30");
      add("s1", "lecture-02", "林老師", "2026-01-03T09:00");

      call(get("/progress/" + p + "s1"), s1, null)
          .andExpect(jsonPath("$.data.completedCount").value(2))
          .andExpect(jsonPath("$.data.totalCourses").value(30))
          .andExpect(jsonPath("$.data.records[0].courseId").value("bible-01"))
          .andExpect(jsonPath("$.data.records[0].sessionCount").value(2))
          .andExpect(jsonPath("$.data.records[0].latestLecturer").value("陳傳道"))
          .andExpect(jsonPath("$.data.records[0].sessions").doesNotExist());
      call(get("/progress/" + p + "s1").param("includeSessions", "true"), s1, null)
          .andExpect(
              jsonPath("$.data.records[0].sessions[0].listenedAt").value("2026-01-05T19:30"));
      call(get(sessions("s1", "bible-01")), s1, null)
          .andExpect(jsonPath("$.data.completed").value(true))
          .andExpect(jsonPath("$.data.sessions[*].lecturer").value(contains("陳傳道", "張牧師")));
      // stored as UTC: 10:00 in Taipei is 02:00
      org.assertj.core.api.Assertions.assertThat(
              jdbc.queryForObject(
                  "SELECT DATE_FORMAT(listened_at, '%H:%i') FROM listen_sessions s JOIN users u"
                      + " ON u.id = s.student_id WHERE u.username = ? AND s.notes = '好'",
                  String.class, p + "s1"))
          .isEqualTo("02:00");
    }

    @Test
    void refusesWhatBreaksTheRules() throws Exception {
      String s1 = as("s1");
      call(post(sessions("s1", "bible-01")), s1, listen(" ", "2026-01-02T10:00", ""))
          .andExpect(status().isBadRequest());
      call(post(sessions("s1", "bible-01")), s1, listen("x".repeat(51), "2026-01-02T10:00", ""))
          .andExpect(status().isBadRequest());
      call(post(sessions("s1", "bible-01")), s1, listen("張", "2026/01/02 10:00", ""))
          .andExpect(status().isBadRequest());
      // up to an hour ahead is fine (clocks, a lecture that just ended), later is not
      call(post(sessions("s1", "bible-01")), s1, listen("張", taipeiIn(50), ""))
          .andExpect(status().isOk());
      call(post(sessions("s1", "bible-01")), s1, listen("張", taipeiIn(120), ""))
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
      call(
              post(sessions("s1", "bible-01")),
              s1,
              "{\"lecturer\": \"張\", \"listenedAt\": \"2026-01-02T10:00\", \"notes\": \"%s\"}"
                  .formatted("字".repeat(2001)))
          .andExpect(status().isBadRequest());
      call(post(sessions("s1", "nope")), s1, listen("張", "2026-01-02T10:00", ""))
          .andExpect(status().isNotFound())
          .andExpect(jsonPath("$.error.code").value("COURSE_NOT_FOUND"));
      // only the student records their own
      call(post(sessions("s1", "bible-01")), as("t"), listen("張", "2026-01-02T10:00", ""))
          .andExpect(status().isForbidden());
      call(post(sessions("s1", "bible-01")), as("s2"), listen("張", "2026-01-02T10:00", ""))
          .andExpect(status().isForbidden());
    }

    @Test
    void theStudentAndTheirTeacherEditAndTheStudentOrAnAdminDeletes() throws Exception {
      String id = add("s1", "bible-01", "張牧師", "2026-01-02T10:00");
      String one = sessions("s1", "bible-01") + "/" + id;
      call(patch(one), as("s1"), "{\"notes\": \"改過\"}")
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.data.notes").value("改過"))
          .andExpect(jsonPath("$.data.lecturer").value("張牧師"))
          .andExpect(jsonPath("$.data.updatedAt").exists());
      call(patch(one), as("t"), "{\"lecturer\": \"陳傳道\"}")
          .andExpect(jsonPath("$.data.lecturer").value("陳傳道"));
      // after the change it must still follow the rules
      call(patch(one), as("s1"), "{\"listenedAt\": \"%s\"}".formatted(taipeiIn(180)))
          .andExpect(status().isBadRequest());
      call(patch(one), as("s1"), "{\"lecturer\": \"\"}").andExpect(status().isBadRequest());
      call(get(sessions("s1", "bible-01")), as("s1"), null)
          .andExpect(jsonPath("$.data.sessions[0].lecturer").value("陳傳道"));
      // a teacher of another church, a pastor, a parent can't
      call(patch(one), as("tb"), "{\"notes\": \"x\"}").andExpect(status().isForbidden());
      call(patch(one), as("pa"), "{\"notes\": \"x\"}").andExpect(status().isForbidden());
      call(patch(sessions("s1", "bible-01") + "/" + java.util.UUID.randomUUID()), as("s1"), "{}")
          .andExpect(status().isNotFound())
          .andExpect(jsonPath("$.error.code").value("SESSION_NOT_FOUND"));
      // the course must match too
      call(patch(sessions("s1", "bible-02") + "/" + id), as("s1"), "{}")
          .andExpect(status().isNotFound());

      // another student, or the teacher who may edit it, can't delete it
      call(delete(one), as("s2"), null).andExpect(status().isForbidden());
      call(delete(one), as("t"), null).andExpect(status().isForbidden());
      String other =
          sessions("s1", "bible-01") + "/" + add("s1", "bible-01", "張", "2026-01-03T10:00");
      call(delete(one), as("s1"), null).andExpect(status().isOk());
      call(delete(one), as("s1"), null)
          .andExpect(status().isNotFound())
          .andExpect(jsonPath("$.error.code").value("SESSION_NOT_FOUND"));
      call(get("/progress/" + p + "s1"), as("s1"), null)
          .andExpect(jsonPath("$.data.completedCount").value(1));
      call(delete(other), admin, null).andExpect(status().isOk());
      call(get("/progress/" + p + "s1"), as("s1"), null)
          .andExpect(jsonPath("$.data.completedCount").value(0));
    }
  }

  // ─── who sees whose progress ───────────────────────────────────────────────

  @Nested
  class Visibility {

    @Test
    void eachSeesTheProgressOfTheStudentsTheyMaySee() throws Exception {
      add("s1", "bible-01", "張牧師", "2026-01-02T10:00");
      add("sf", "bible-01", "張牧師", "2026-01-02T10:00");
      call(get("/progress/" + p + "s1"), as("t"), null).andExpect(status().isOk());
      call(get("/progress/" + p + "sf"), as("t"), null)
          .andExpect(status().isForbidden())
          .andExpect(jsonPath("$.error.code").value("STUDENT_NOT_VISIBLE"));
      call(get("/progress/" + p + "sf"), as("pa"), null).andExpect(status().isOk());
      call(get("/progress/" + p + "s1"), as("par"), null).andExpect(status().isOk());
      call(get("/progress/" + p + "s2"), as("par"), null).andExpect(status().isForbidden());
      call(get("/progress/" + p + "s1"), as("s2"), null).andExpect(status().isForbidden());
      call(get("/progress/" + p + "s1"), as("tb"), null).andExpect(status().isForbidden());
    }

    @Test
    void theOverviewListsEveryVisibleStudentInOneGo() throws Exception {
      add("s1", "bible-01", "張牧師", "2026-01-02T10:00");
      add("s1", "bible-02", "張牧師", "2026-01-03T10:00");
      add("s2", "bible-01", "陳傳道", "2026-01-02T10:00");
      String mine = "$.data[?(@.username =~ /" + p.replace(".", "\\.") + ".*/)]";
      call(get("/progress"), as("t"), null)
          .andExpect(status().isOk())
          .andExpect(jsonPath(mine + ".username").value(containsInAnyOrder(p + "s1", p + "s2")))
          .andExpect(
              jsonPath("$.data[?(@.username == '" + p + "s1')].completedCount").value(contains(2)));
      call(get("/progress"), as("par"), null)
          .andExpect(jsonPath("$.data[*].username").value(contains(p + "s1")))
          .andExpect(jsonPath("$.data[0].records[0].sessions").doesNotExist());
      call(get("/progress").param("includeSessions", "true"), as("par"), null)
          .andExpect(
              jsonPath("$.data[0].records[*].sessions[*].lecturer").value(contains("張牧師", "張牧師")));
      call(get("/progress").param("church", B), admin, null)
          .andExpect(jsonPath("$.data[*].username", not(hasItem(p + "s1"))));
    }

    @Test
    void aTeacherListsTheStudentsTheyMentorWithProgress() throws Exception {
      call(put("/assignments/" + p + "s1"), as("t"), "{\"teacher\": \"" + p + "t\"}")
          .andExpect(status().isOk());
      add("s1", "bible-01", "張牧師", "2026-01-02T10:00");
      call(get("/assignments/teacher/" + p + "t/students"), as("t"), null)
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.data.students[*].username").value(contains(p + "s1")))
          .andExpect(jsonPath("$.data.students[0].completedCount").value(1))
          .andExpect(jsonPath("$.data.students[0].church").value(A));
      call(get("/assignments/teacher/" + p + "t/students"), as("tb"), null)
          .andExpect(status().isForbidden());
      call(get("/assignments/teacher/" + p + "t/students"), admin, null).andExpect(status().isOk());
    }
  }
}
