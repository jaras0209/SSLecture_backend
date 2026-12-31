package com.sslecture.care;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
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
 * 可見範圍、關懷配對、家長綁定、性別（backend_api_spec.md 第 6 節）的整合測試。
 *
 * <p>每個測試建立自己的一組帳號：教會 A（愛與話語）有男、女、未設定性別的教師與學員、牧者與家長；教會 B（主大明）有一位男學員與牧者。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CareApiTests {

  private static final AtomicInteger SEQ = new AtomicInteger();
  private static final String A = "愛與話語";
  private static final String B = "主大明";

  @Autowired MockMvc mvc;
  @Autowired JdbcTemplate jdbc;

  private String admin;

  /** 這個測試的帳號前綴 */
  private String p;

  @BeforeEach
  void setUp() throws Exception {
    jdbc.update("DELETE FROM auth_attempts");
    admin = token("admin");
    p = "c" + SEQ.incrementAndGet() + ".";
    create("t.m", "teacher", A, "male");
    create("t.f", "teacher", A, "female");
    create("t.none", "teacher", A, null);
    create("s.m", "student", A, "male");
    create("s.f", "student", A, "female");
    create("s.none", "student", A, null);
    create("pa", "pastor", A, null);
    create("par", "parent", A, null);
    create("sb.m", "student", B, "male");
    create("pb", "pastor", B, null);
    call(put("/parents/" + p + "par/children/" + p + "s.m"), admin, null)
        .andExpect(status().isOk());
  }

  // ─── helpers ───────────────────────────────────────────────────────────────

  private String token(String username) throws Exception {
    String password = username.startsWith("c") && username.contains(".") ? "Temp-123" : "123456";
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

  /** 以「前綴＋名稱」登入（測試建立的帳號，第一次登入就需換密碼，但可讀取） */
  private String as(String name) throws Exception {
    jdbc.update("UPDATE users SET must_change_password = FALSE WHERE username = ?", p + name);
    return token(p + name);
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

  private String[] names(String... names) {
    String[] out = new String[names.length];
    for (int i = 0; i < names.length; i++) {
      out[i] = p + names[i];
    }
    return out;
  }

  @Autowired jakarta.persistence.EntityManagerFactory entityManagerFactory;

  interface Request {
    void run() throws Exception;
  }

  /** 執行一次請求用了幾個 SQL 查詢 */
  private long queriesFor(Request request) throws Exception {
    var stats = entityManagerFactory.unwrap(org.hibernate.SessionFactory.class).getStatistics();
    stats.clear();
    request.run();
    return stats.getPrepareStatementCount();
  }

  /** {@code GET /users} 中這個測試的帳號 */
  private ResultActions usersOf(String token) throws Exception {
    return call(get("/users"), token, null);
  }

  private static String mine(String prefix) {
    return "$.data[?(@.username =~ /" + prefix.replace(".", "\\.") + ".*/)].username";
  }

  // ─── who sees whom ─────────────────────────────────────────────────────────

  @Nested
  class Visibility {

    @Test
    void aTeacherSeesStudentsOfTheSameChurchAndGender() throws Exception {
      usersOf(as("t.m"))
          .andExpect(jsonPath(mine(p)).value(containsInAnyOrder(names("t.m", "s.m"))))
          .andExpect(jsonPath("$.data[0].email").doesNotExist());
      usersOf(as("t.f"))
          .andExpect(jsonPath(mine(p)).value(containsInAnyOrder(names("t.f", "s.f"))));
    }

    @Test
    void aTeacherWithoutAGenderSeesNoStudents() throws Exception {
      usersOf(as("t.none")).andExpect(jsonPath(mine(p)).value(containsInAnyOrder(names("t.none"))));
    }

    @Test
    void aPastorSeesTheWholeChurchOnly() throws Exception {
      usersOf(as("pa"))
          .andExpect(
              jsonPath(mine(p))
                  .value(
                      containsInAnyOrder(
                          names("t.m", "t.f", "t.none", "s.m", "s.f", "s.none", "pa", "par"))));
    }

    @Test
    void someoneStillSignedInCountsAsActiveLongAfterSigningIn() throws Exception {
      as("t.m");
      String id = " = (SELECT id FROM users WHERE username = ?)";
      jdbc.update(
          "UPDATE users SET last_login_at = NOW(3) - INTERVAL 25 DAY WHERE username = ?",
          p + "t.m");
      jdbc.update(
          "UPDATE refresh_tokens SET last_used_at = NOW(3) - INTERVAL 3 DAY WHERE user_id" + id,
          p + "t.m");
      String body = usersOf(as("pa")).andReturn().getResponse().getContentAsString();
      assertThat(daysSince(body, "t.m", "lastLoginAt")).isBetween(24L, 25L);
      assertThat(daysSince(body, "t.m", "lastActiveAt")).isBetween(2L, 3L);

      // the ended session's record is gone: what is left is the last sign-in
      jdbc.update("DELETE FROM refresh_tokens WHERE user_id" + id, p + "t.m");
      body = usersOf(as("pa")).andReturn().getResponse().getContentAsString();
      assertThat(daysSince(body, "t.m", "lastActiveAt")).isBetween(24L, 25L);
      // never signed in
      List<Object> never =
          JsonPath.read(body, "$.data[?(@.username == '" + p + "t.f')].lastActiveAt");
      assertThat(never).containsOnlyNulls();
    }

    private long daysSince(String body, String name, String field) {
      List<String> at = JsonPath.read(body, "$.data[?(@.username == '" + p + name + "')]." + field);
      return Duration.between(Instant.parse(at.getFirst()), Instant.now()).toDays();
    }

    @Test
    void aParentSeesTheirChildrenOnly() throws Exception {
      usersOf(as("par"))
          .andExpect(jsonPath(mine(p)).value(containsInAnyOrder(names("par", "s.m"))))
          .andExpect(
              jsonPath("$.data[?(@.username == '" + p + "par')].childUsernames[0]")
                  .value(p + "s.m"));
    }

    @Test
    void aStudentSeesOnlyThemselves() throws Exception {
      usersOf(as("s.m"))
          .andExpect(jsonPath("$.data[*].username").value(containsInAnyOrder(p + "s.m")));
    }

    @Test
    void anAdminSeesEveryone() throws Exception {
      usersOf(admin).andExpect(jsonPath("$.data[*].username", hasItem(p + "sb.m")));
    }

    @Test
    void theListsCanBeNarrowedToOneChurch() throws Exception {
      call(get("/users").param("church", B), admin, null)
          .andExpect(status().isOk())
          .andExpect(jsonPath(mine(p)).value(containsInAnyOrder(names("sb.m", "pb"))))
          .andExpect(jsonPath("$.data[*].username", hasItem("admin"))) // themselves
          .andExpect(jsonPath("$.data[?(@.church == '" + A + "')]").isEmpty());
      // A pastor of A asking for B gets only themselves
      call(get("/users").param("church", B), as("pa"), null)
          .andExpect(jsonPath("$.data[*].username").value(contains(p + "pa")));
      call(get("/assignments").param("church", B), admin, null).andExpect(status().isOk());
      call(get("/users").param("church", "沒有這間"), admin, null)
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
    }

    @Test
    void readingTheListTakesTheSameQueriesHoweverManyParents() throws Exception {
      String pastor = as("pa");
      long before = queriesFor(() -> usersOf(pastor).andExpect(status().isOk()));
      for (int i = 0; i < 4; i++) {
        create("more.par" + i, "parent", A, null);
        call(put("/parents/" + p + "more.par" + i + "/children/" + p + "s.m"), admin, null)
            .andExpect(status().isOk());
      }
      long after = queriesFor(() -> usersOf(pastor).andExpect(status().isOk()));
      org.assertj.core.api.Assertions.assertThat(after).isEqualTo(before);
    }
  }

  // ─── assignments ───────────────────────────────────────────────────────────

  @Nested
  class Assignments {

    @Test
    void aTeacherMentorsVisibleStudentsOnly() throws Exception {
      String teacher = as("t.m");
      call(put("/assignments/" + p + "s.m"), teacher, "{\"teacher\": \"" + p + "t.m\"}")
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.data.teacher").value(p + "t.m"));
      call(put("/assignments/" + p + "s.f"), teacher, "{\"teacher\": \"" + p + "t.m\"}")
          .andExpect(status().isForbidden())
          .andExpect(jsonPath("$.error.code").value("STUDENT_NOT_VISIBLE"));
      // only themselves
      call(put("/assignments/" + p + "s.m"), teacher, "{\"teacher\": \"" + p + "t.f\"}")
          .andExpect(status().isForbidden())
          .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
      call(get("/assignments/" + p + "s.f"), teacher, null)
          .andExpect(jsonPath("$.error.code").value("STUDENT_NOT_VISIBLE"));
    }

    @Test
    void aPastorAssignsTeachersWhoCanSeeTheStudent() throws Exception {
      String pastor = as("pa");
      call(
              put("/assignments/" + p + "s.f"),
              pastor,
              "{\"teacher\": \"" + p + "t.f\", \"pastor\": \"" + p + "pa\"}")
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.data.teacher").value(p + "t.f"))
          .andExpect(jsonPath("$.data.pastor").value(p + "pa"));
      call(put("/assignments/" + p + "s.f"), pastor, "{\"teacher\": \"" + p + "t.m\"}")
          .andExpect(jsonPath("$.error.code").value("STUDENT_NOT_VISIBLE"));
      // another church's pastor
      call(put("/assignments/" + p + "s.f"), as("pb"), "{\"pastor\": \"" + p + "pb\"}")
          .andExpect(status().isForbidden());
    }

    @Test
    void theListShowsOnlyVisibleStudents() throws Exception {
      String pastor = as("pa");
      call(put("/assignments/" + p + "s.m"), pastor, "{\"teacher\": \"" + p + "t.m\"}")
          .andExpect(status().isOk());
      call(put("/assignments/" + p + "s.f"), pastor, "{\"teacher\": \"" + p + "t.f\"}")
          .andExpect(status().isOk());
      call(get("/assignments"), as("t.m"), null)
          .andExpect(jsonPath(mineStudents()).value(containsInAnyOrder(names("s.m"))));
      call(get("/assignments"), pastor, null)
          .andExpect(jsonPath(mineStudents()).value(containsInAnyOrder(names("s.m", "s.f"))));
      call(get("/assignments"), as("s.f"), null)
          .andExpect(jsonPath(mineStudents()).value(containsInAnyOrder(names("s.f"))));
    }

    /** A student sees no account but their own (GET /users), so the names come with the pairing */
    @Test
    void theNamesOfTheCaretakersComeAlong() throws Exception {
      String pastor = as("pa");
      call(
              put("/assignments/" + p + "s.m"),
              pastor,
              "{\"teacher\": \"" + p + "t.m\", \"pastor\": \"" + p + "pa\"}")
          .andExpect(status().isOk());
      jdbc.update("UPDATE users SET real_name = '陳牧師' WHERE username = ?", p + "pa");
      jdbc.update(
          "UPDATE users SET real_name = NULL, display_name = '小王' WHERE username = ?", p + "t.m");
      for (String viewer : List.of("s.m", "t.m")) {
        call(get("/assignments/" + p + "s.m"), as(viewer), null)
            .andExpect(jsonPath("$.data.pastor").value(p + "pa"))
            .andExpect(jsonPath("$.data.pastorName").value("陳牧師"))
            .andExpect(jsonPath("$.data.teacherName").value("小王"));
      }
      jdbc.update(
          "UPDATE users SET real_name = ' ', display_name = NULL WHERE username = ?", p + "t.m");
      call(get("/assignments/" + p + "s.m"), as("s.m"), null)
          .andExpect(jsonPath("$.data.teacherName").value(p + "t.m"));
    }

    private String mineStudents() {
      return "$.data[?(@.studentUsername =~ /" + p.replace(".", "\\.") + ".*/)].studentUsername";
    }

    @Test
    void removingAMentor() throws Exception {
      String teacher = as("t.m");
      call(put("/assignments/" + p + "s.m"), teacher, "{\"teacher\": \"" + p + "t.m\"}")
          .andExpect(status().isOk());
      // another teacher can't remove it
      call(delete("/assignments/" + p + "s.m/teacher"), as("t.f"), null)
          .andExpect(status().isForbidden());
      call(delete("/assignments/" + p + "s.m/teacher"), teacher, null).andExpect(status().isOk());
      call(get("/assignments/" + p + "s.m"), teacher, null)
          .andExpect(jsonPath("$.data.teacher").doesNotExist());
      call(delete("/assignments/" + p + "s.m/parent"), admin, null)
          .andExpect(status().isBadRequest());
    }
  }

  // ─── parent bindings ───────────────────────────────────────────────────────

  @Nested
  class ParentBindings {

    @Test
    void aPastorBindsAndUnbindsWithinTheChurch() throws Exception {
      String pastor = as("pa");
      call(put("/parents/" + p + "par/children/" + p + "s.f"), pastor, null)
          .andExpect(jsonPath("$.data.children").value(containsInAnyOrder(names("s.m", "s.f"))));
      usersOf(as("par"))
          .andExpect(jsonPath(mine(p)).value(containsInAnyOrder(names("par", "s.m", "s.f"))));
      call(get("/students/" + p + "s.f/parents"), pastor, null)
          .andExpect(jsonPath("$.data.parents").value(containsInAnyOrder(names("par"))));
      call(delete("/parents/" + p + "par/children/" + p + "s.f"), pastor, null)
          .andExpect(jsonPath("$.data.children").value(containsInAnyOrder(names("s.m"))));
      // both are in the admins' audit log, by the pastor; binding again what is bound is not
      call(put("/parents/" + p + "par/children/" + p + "s.m"), pastor, null)
          .andExpect(status().isOk());
      call(get("/admin/audit-log").param("username", p + "par"), admin, null)
          .andExpect(
              jsonPath("$.data.items[?(@.actor == '" + p + "pa')].action")
                  .value(contains("parent_unbind", "parent_bind")))
          .andExpect(jsonPath("$.data.items[0].detail.student").value(p + "s.f"));
    }

    @Test
    void refusesOtherChurchesAndWrongRoles() throws Exception {
      call(put("/parents/" + p + "par/children/" + p + "sb.m"), admin, null)
          .andExpect(status().isBadRequest());
      call(put("/parents/" + p + "par/children/" + p + "s.f"), as("pb"), null)
          .andExpect(status().isForbidden());
      call(put("/parents/" + p + "t.m/children/" + p + "s.f"), admin, null)
          .andExpect(status().isBadRequest());
      call(put("/parents/" + p + "par/children/" + p + "s.f"), as("par"), null)
          .andExpect(status().isForbidden());
    }

    @Test
    void aParentReadsTheirOwnChildren() throws Exception {
      call(get("/parents/" + p + "par/children"), as("par"), null)
          .andExpect(jsonPath("$.data.children").value(containsInAnyOrder(names("s.m"))));
      call(get("/parents/" + p + "par/children"), as("t.m"), null)
          .andExpect(status().isForbidden());
    }
  }

  // ─── gender ────────────────────────────────────────────────────────────────

  @Nested
  class Gender {

    @Test
    void aPastorSetsItAndHearsWhenAMentorCanNoLongerSee() throws Exception {
      String pastor = as("pa");
      call(put("/assignments/" + p + "s.m"), pastor, "{\"teacher\": \"" + p + "t.m\"}")
          .andExpect(status().isOk());
      call(put("/users/" + p + "s.m/gender"), pastor, "{\"gender\": \"female\"}")
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.data.gender").value("female"))
          .andExpect(jsonPath("$.data.mentorMismatch").value(true));
      // the teacher no longer sees the student
      usersOf(as("t.m")).andExpect(jsonPath(mine(p)).value(not(hasItem(p + "s.m"))));
      call(put("/users/" + p + "s.none/gender"), pastor, "{\"gender\": \"male\"}")
          .andExpect(jsonPath("$.data.mentorMismatch").value(false));
      // A teacher whose gender changes no longer fits the students they mentor
      call(put("/assignments/" + p + "s.none"), pastor, "{\"teacher\": \"" + p + "t.m\"}")
          .andExpect(status().isOk());
      call(put("/users/" + p + "t.m/gender"), pastor, "{\"gender\": \"female\"}")
          .andExpect(jsonPath("$.data.mentorMismatch").value(true));
      call(put("/users/" + p + "s.none/gender"), pastor, "{\"gender\": null}")
          .andExpect(jsonPath("$.data.gender").doesNotExist());
    }

    @Test
    void onlyPastorsOfTheChurchAndAdminsSetIt() throws Exception {
      call(put("/users/" + p + "s.none/gender"), as("t.m"), "{\"gender\": \"male\"}")
          .andExpect(status().isForbidden());
      call(put("/users/" + p + "s.none/gender"), as("pb"), "{\"gender\": \"male\"}")
          .andExpect(status().isForbidden());
      call(put("/users/" + p + "par/gender"), admin, "{\"gender\": \"male\"}")
          .andExpect(status().isBadRequest());
      call(put("/users/" + p + "s.none/gender"), admin, "{\"gender\": \"other\"}")
          .andExpect(status().isBadRequest());
    }
  }

  // ─── invite preview ────────────────────────────────────────────────────────

  @Nested
  class InvitePreview {

    private String invite(String role) throws Exception {
      String body =
          call(
                  post("/admin/invite-codes"),
                  admin,
                  "{\"role\": \"%s\", \"church\": \"%s\"}".formatted(role, A))
              .andReturn()
              .getResponse()
              .getContentAsString();
      return JsonPath.read(body, "$.data.code");
    }

    private ResultActions preview(String code) throws Exception {
      return mvc.perform(
          post("/auth/invite-codes/preview")
              .contentType(MediaType.APPLICATION_JSON)
              .content("{\"code\": \"" + code + "\"}"));
    }

    @Test
    void aParentCodeSaysTheRoleAndChurchButListsNoStudents() throws Exception {
      preview(invite("parent").toLowerCase())
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.data.role").value("parent"))
          .andExpect(jsonPath("$.data.church").value(A))
          .andExpect(jsonPath("$.data.students").doesNotExist());
    }

    @Test
    void otherCodesListNoOneAndWrongCodesAreRefused() throws Exception {
      preview(invite("teacher")).andExpect(jsonPath("$.data.role").value("teacher"));
      preview("SS-STU-NOPE2345")
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.error.code").value("INVALID_INVITE_CODE"));
    }
  }

  // ─── recent parent bindings ────────────────────────────────────────────────

  @Nested
  class RecentBindings {

    private ResultActions recent(String who) throws Exception {
      return call(get("/parent-bindings/recent"), as(who), null);
    }

    private String mine(String parent, String student) {
      return "$.data[?(@.parentUsername == '%s' && @.studentUsername == '%s')]"
          .formatted(p + parent, p + student);
    }

    @Test
    void theMentorThePastorAndAdminsSeeANewBindingForAFortnight() throws Exception {
      // par was bound to s.m in setUp; t.m mentors s.m
      call(put("/assignments/" + p + "s.m"), admin, "{\"teacher\": \"" + p + "t.m\"}")
          .andExpect(status().isOk());
      recent("t.m")
          .andExpect(status().isOk())
          .andExpect(jsonPath(mine("par", "s.m") + ".parentName", hasItem(p + "par")))
          .andExpect(jsonPath(mine("par", "s.m") + ".boundAt").isNotEmpty());
      recent("pa").andExpect(jsonPath(mine("par", "s.m")).isNotEmpty());
      call(get("/parent-bindings/recent"), admin, null)
          .andExpect(jsonPath(mine("par", "s.m")).isNotEmpty());
      // not their student, another church, or not someone who looks after students
      recent("t.f").andExpect(jsonPath(mine("par", "s.m")).isEmpty());
      recent("pb").andExpect(jsonPath(mine("par", "s.m")).isEmpty());
      recent("s.m").andExpect(jsonPath("$.data").isEmpty());
      recent("par").andExpect(jsonPath("$.data").isEmpty());

      // older than 14 days: no longer shown
      jdbc.update(
          "UPDATE parent_children SET bound_at = NOW(3) - INTERVAL 15 DAY WHERE parent_id = (SELECT"
              + " id FROM users WHERE username = ?)",
          p + "par");
      recent("t.m").andExpect(jsonPath(mine("par", "s.m")).isEmpty());
      recent("pa").andExpect(jsonPath(mine("par", "s.m")).isEmpty());
    }
  }
}
