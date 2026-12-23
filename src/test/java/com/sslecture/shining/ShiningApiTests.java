package com.sslecture.shining;

import static org.hamcrest.Matchers.contains;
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
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * 閃耀計畫與專題主題（backend_api_spec.md 第 7 節）的整合測試。每個測試建立自己的帳號：教會 A 有男教師 t、 女教師 tf、男學員 s1、s2、牧者 pa、家長
 * par（綁定 s1）；教會 B 有教師 tb。主題建在教會 B，名稱帶前綴。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ShiningApiTests {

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
    p = "h" + SEQ.incrementAndGet() + ".";
    create("t", "teacher", A, "male");
    create("tf", "teacher", A, "female");
    create("s1", "student", A, "male");
    create("s2", "student", A, "male");
    create("pa", "pastor", A, null);
    create("par", "parent", A, null);
    create("tb", "teacher", B, "male");
    create("sb", "student", B, "male");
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

  private String shining(String student) {
    return "/shining/" + p + student;
  }

  private static String today(int plusDays) {
    return LocalDate.now(WallClockTime.TAIPEI).plusDays(plusDays).toString();
  }

  // ─── projects ──────────────────────────────────────────────────────────────

  @Test
  void aStudentWithoutAProjectGetsABlankOne() throws Exception {
    call(get(shining("s1")), as("s1"), null)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.name").value(""))
        .andExpect(jsonPath("$.data.faithPhase1.worship").value(false))
        .andExpect(jsonPath("$.data.advancedChallenges.witness").value(false))
        .andExpect(jsonPath("$.data.characterLectures").isEmpty());
  }

  @Test
  void theStudentFillsItInPieceByPiece() throws Exception {
    String s1 = as("s1");
    call(
            patch(shining("s1")),
            s1,
            "{\"name\": \"王小明\", \"birthday\": \"2012-05-01\", \"church\": \"%s\", \"schoolGrade\": \"國一\"}"
                .formatted(A))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.birthday").value("2012-05-01"));
    call(
            patch(shining("s1")),
            s1,
            "{\"faithPhase1\": {\"worship\": true}, \"customChallenge\": \"每天背經文\"}")
        .andExpect(jsonPath("$.data.faithPhase1.worship").value(true))
        .andExpect(jsonPath("$.data.faithPhase1.prayer").value(false))
        .andExpect(jsonPath("$.data.name").value("王小明"));
    call(
            patch(shining("s1")),
            s1,
            "{\"characterLectures\": {\"品格力 - 自律\": {\"speaker\": \" 張牧師 \", \"date\": \"%s\"}}}"
                .formatted(today(0)))
        .andExpect(jsonPath("$.data['characterLectures']['品格力 - 自律'].speaker").value("張牧師"));
    // unticking, and taking a lecture back off
    call(
            patch(shining("s1")),
            s1,
            "{\"faithPhase1\": {\"worship\": false}, \"characterLectures\": {\"品格力 - 自律\": null}}")
        .andExpect(jsonPath("$.data.faithPhase1.worship").value(false))
        .andExpect(jsonPath("$.data.characterLectures").isEmpty())
        .andExpect(jsonPath("$.data.customChallenge").value("每天背經文"));
  }

  @Test
  void itemsOfTheOlderFormMoveToTheirPlaceInTheNewOne() throws Exception {
    String s1 = as("s1");
    call(patch(shining("s1")), s1, "{\"faithPhase1\": {\"prayer\": true}}")
        .andExpect(status().isOk());
    // ticked before changeset 004
    for (String[] old :
        new String[][] {
          {"faith_phase2", "readBible", "1"},
          {"faith_phase2", "prayerLong", "1"},
          {"advanced_challenges", "wednesday", "1"},
          {"advanced_challenges", "copySermon", "0"},
          {"advanced_challenges", "shareFaith", "1"}
        }) {
      jdbc.update(
          "INSERT INTO shining_faith_checklists (shining_project_id, category, item_key,"
              + " is_checked) SELECT p.id, ?, ?, ? FROM shining_projects p JOIN users u ON u.id ="
              + " p.student_id WHERE u.username = ?",
          old[0],
          old[1],
          Integer.valueOf(old[2]),
          p + "s1");
    }
    runChangeset004();
    call(get(shining("s1")), s1, null)
        .andExpect(jsonPath("$.data.faithPhase1.prayer").value(true))
        .andExpect(jsonPath("$.data.faithPhase2.wednesday").value(true))
        .andExpect(jsonPath("$.data.faithPhase2.copySermon").value(false))
        .andExpect(jsonPath("$.data.faithPhase2.readOldTestament").value(true))
        .andExpect(jsonPath("$.data.faithPhase2.readNewTestament").value(true))
        // no longer on the form
        .andExpect(jsonPath("$.data.faithPhase2.prayerLong").doesNotExist())
        .andExpect(jsonPath("$.data.faithPhase2.readBible").doesNotExist())
        .andExpect(jsonPath("$.data.advancedChallenges.shareFaith").doesNotExist())
        // a different item from the old "willing to share": not ticked for them
        .andExpect(jsonPath("$.data.advancedChallenges.witness").value(false));
    // and they can be changed as usual
    call(patch(shining("s1")), s1, "{\"faithPhase2\": {\"wednesday\": false}}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.faithPhase2.wednesday").value(false));
    call(patch(shining("s1")), s1, "{\"advancedChallenges\": {\"wednesday\": true}}")
        .andExpect(status().isBadRequest());
  }

  /** The statements of the changeset itself, run once more on what the test put in */
  private void runChangeset004() throws Exception {
    String sql =
        new ClassPathResource("db/changelog/changes/004-shining-form.sql")
            .getContentAsString(StandardCharsets.UTF_8)
            .replaceAll("(?m)^--.*$", "");
    for (String statement : sql.split(";")) {
      if (!statement.isBlank()) {
        jdbc.update(statement);
      }
    }
  }

  @Test
  void refusesFutureDatesAndUnknownItemsWithoutChangingAnything() throws Exception {
    String s1 = as("s1");
    call(patch(shining("s1")), s1, "{\"name\": \"原本\"}").andExpect(status().isOk());
    call(patch(shining("s1")), s1, "{\"name\": \"新的\", \"birthday\": \"%s\"}".formatted(today(1)))
        .andExpect(status().isBadRequest());
    call(patch(shining("s1")), s1, "{\"birthday\": \"1899-12-31\"}")
        .andExpect(status().isBadRequest());
    call(
            patch(shining("s1")),
            s1,
            "{\"comingOfAgeTopics\": {\"x\": {\"speaker\": \"a\", \"date\": \"%s\"}}}"
                .formatted(today(1)))
        .andExpect(status().isBadRequest());
    call(patch(shining("s1")), s1, "{\"faithPhase1\": {\"nope\": true}}")
        .andExpect(status().isBadRequest());
    call(get(shining("s1")), s1, null).andExpect(jsonPath("$.data.name").value("原本"));
  }

  @Test
  void whoMayReadAndChangeIt() throws Exception {
    call(patch(shining("s1")), as("t"), "{\"faithPhase2\": {\"readOldTestament\": true}}")
        .andExpect(status().isOk());
    call(patch(shining("s1")), as("pa"), "{\"faithPhase2\": {\"churchService\": true}}")
        .andExpect(status().isOk());
    call(patch(shining("s1")), as("tf"), "{}").andExpect(status().isForbidden());
    call(patch(shining("s1")), as("par"), "{}").andExpect(status().isForbidden());
    call(patch(shining("s1")), as("s2"), "{}").andExpect(status().isForbidden());
    call(patch(shining("s1")), as("tb"), "{}").andExpect(status().isForbidden());
    call(get(shining("s1")), as("par"), null)
        .andExpect(jsonPath("$.data.faithPhase2.readOldTestament").value(true));
    call(get(shining("s1")), as("tf"), null).andExpect(status().isForbidden());
    // everyone a teacher may see, in one go
    call(get("/shining"), as("t"), null)
        .andExpect(jsonPath("$.data['" + p + "s1'].faithPhase2.churchService").value(true));
    call(get("/shining"), as("par"), null)
        .andExpect(jsonPath("$.data['" + p + "s2']").doesNotExist());
  }

  // ─── themes ────────────────────────────────────────────────────────────────

  private String addTheme(String token, String name) throws Exception {
    String body =
        call(
                post("/themes"),
                token,
                "{\"church\": \"%s\", \"type\": \"character\", \"name\": \"%s\"}"
                    .formatted(B, name))
            .andReturn()
            .getResponse()
            .getContentAsString();
    return body.contains("\"success\":true") ? JsonPath.read(body, "$.data.id") : body;
  }

  @Test
  void theChurchManagesItsThemesInOrder() throws Exception {
    String tb = as("tb");
    String first = addTheme(tb, p + "一");
    addTheme(tb, p + "二");
    call(get("/themes").param("church", B).param("type", "character"), tb, null)
        .andExpect(
            jsonPath("$.data[?(@.name =~ /" + p.replace(".", "\\.") + ".*/)].name")
                .value(contains(p + "一", p + "二")));
    org.assertj.core.api.Assertions.assertThat(addTheme(tb, p + "一")).contains("THEME_EXISTS");
    org.assertj.core.api.Assertions.assertThat(addTheme(as("t"), p + "三")).contains("FORBIDDEN");
    org.assertj.core.api.Assertions.assertThat(addTheme(tb, " ")).contains("VALIDATION_ERROR");
    call(put("/themes/" + first), tb, "{\"name\": \"%s二\"}".formatted(p))
        .andExpect(jsonPath("$.error.code").value("THEME_EXISTS"));

    // deleted, then added again under the same name
    call(delete("/themes/" + first), tb, null).andExpect(status().isOk());
    call(get("/themes").param("church", B), tb, null)
        .andExpect(jsonPath("$.data[*].id", not(hasItem(first))));
    org.assertj.core.api.Assertions.assertThat(addTheme(tb, p + "一")).isEqualTo(first);
  }

  @Test
  void renamingAThemeMovesTheStudentsRecordsWithIt() throws Exception {
    String tb = as("tb");
    String id = addTheme(tb, p + "勇氣");
    call(
            patch(shining("sb")),
            tb,
            "{\"characterLectures\": {\"%s勇氣\": {\"speaker\": \"張牧師\", \"date\": \"\"}}}"
                .formatted(p))
        .andExpect(status().isOk());
    call(put("/themes/" + id), tb, "{\"name\": \"%s勇敢\"}".formatted(p))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.name").value(p + "勇敢"));
    call(get(shining("sb")), tb, null)
        .andExpect(jsonPath("$.data.characterLectures['" + p + "勇敢'].speaker").value("張牧師"))
        .andExpect(jsonPath("$.data.characterLectures['" + p + "勇氣']").doesNotExist());
    // deleting says how many students recorded it; their records stay
    call(delete("/themes/" + id), tb, null)
        .andExpect(jsonPath("$.data.studentsWithRecords").value(1));
    call(get(shining("sb")), tb, null)
        .andExpect(jsonPath("$.data.characterLectures['" + p + "勇敢']").exists());
  }
}
