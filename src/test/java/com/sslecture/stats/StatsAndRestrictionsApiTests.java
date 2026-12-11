package com.sslecture.stats;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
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

/** 年度教學統計、頁面存取限制、教會統計（backend_api_spec.md 第 8、9 節）的整合測試。每個測試建立自己的帳號： 教會 A 的教師 t、t2、學員 s、牧者 pa。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StatsAndRestrictionsApiTests {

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
    p = "k" + SEQ.incrementAndGet() + ".";
    create("t", "teacher", A, "male");
    create("t2", "teacher", A, "male");
    create("s", "student", A, "male");
    create("pa", "pastor", A, null);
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

  private String report(String token, String teacher, int year, String body) throws Exception {
    return call(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                "/teaching-stats/" + teacher + "/" + year),
            token,
            body)
        .andReturn()
        .getResponse()
        .getContentAsString();
  }

  private static final String STATS =
      "{\"oneOnOne30\": 3, \"oneToMany30\": 1, \"oneOnOneShining\": 0, \"oneToManyShining\": 2}";

  @Test
  void teachersReportTheirOwnYearAndAdminsSeeEveryone() throws Exception {
    int year = java.time.LocalDate.now(com.sslecture.common.time.WallClockTime.TAIPEI).getYear();
    String t = as("t");
    org.assertj.core.api.Assertions.assertThat(report(t, p + "t", year, STATS))
        .contains("\"oneToManyShining\":2")
        .contains("\"church\":\"" + A + "\"");
    // again: updated, not a second row
    report(t, p + "t", year, STATS.replace("\"oneOnOne30\": 3", "\"oneOnOne30\": 5"));
    call(get("/teaching-stats").param("year", String.valueOf(year)), t, null)
        .andExpect(jsonPath("$.data[*].teacherUsername").value(contains(p + "t")))
        .andExpect(jsonPath("$.data[0].oneOnOne30").value(5));
    // someone else's, a negative count, a missing one, a year out of range
    org.assertj.core.api.Assertions.assertThat(report(t, p + "t2", year, STATS))
        .contains("FORBIDDEN");
    org.assertj.core.api.Assertions.assertThat(
            report(t, p + "t", year, STATS.replace("\"oneToMany30\": 1", "\"oneToMany30\": -1")))
        .contains("VALIDATION_ERROR");
    org.assertj.core.api.Assertions.assertThat(report(t, p + "t", year, "{\"oneOnOne30\": 1}"))
        .contains("VALIDATION_ERROR");
    org.assertj.core.api.Assertions.assertThat(report(t, p + "t", 2019, STATS))
        .contains("VALIDATION_ERROR");
    org.assertj.core.api.Assertions.assertThat(report(t, p + "t", year + 2, STATS))
        .contains("VALIDATION_ERROR");
    // the admin reports for a teacher, and sees everyone with totals
    report(admin, p + "t2", year, STATS);
    call(get("/teaching-stats").param("teacherUsername", p + "t2"), admin, null)
        .andExpect(jsonPath("$.data[0].teacherUsername").value(p + "t2"));
    call(get("/teaching-stats/summary").param("year", String.valueOf(year)), admin, null)
        .andExpect(
            jsonPath("$.data.rows[?(@.teacherUsername == '" + p + "t')].total").value(contains(8)));
    call(get("/teaching-stats/summary").param("year", String.valueOf(year)), t, null)
        .andExpect(status().isForbidden());
    call(get("/teaching-stats"), as("s"), null).andExpect(status().isForbidden());
  }

  @Test
  void anAdminClosesPagesForAnAccountWhoThenSeesItInTheirOwnAccount() throws Exception {
    String toggle = "/admin/page-restrictions/" + p + "s/toggle";
    // not their own pages: closing /admin would lock them out of this page
    call(post("/admin/page-restrictions/admin/toggle"), admin, "{\"page\": \"/admin\"}")
        .andExpect(status().isBadRequest());
    call(post(toggle), admin, "{\"page\": \"/shining\"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.restrictedPages").value(contains("/shining")));
    String s = as("s");
    call(get("/auth/me"), s, null)
        .andExpect(jsonPath("$.data.restrictedPages").value(contains("/shining")));
    call(get("/page-restrictions"), s, null)
        .andExpect(jsonPath("$.data['" + p + "s']").value(contains("/shining")));
    call(get("/page-restrictions"), admin, null)
        .andExpect(jsonPath("$.data['" + p + "s']").value(contains("/shining")));
    call(get("/page-restrictions"), as("t"), null)
        .andExpect(jsonPath("$.data['" + p + "s']").doesNotExist());
    // only admins change them; a page is a path
    call(post(toggle), as("t"), "{\"page\": \"/student\"}").andExpect(status().isForbidden());
    call(post(toggle), admin, "{\"page\": \"shining\"}").andExpect(status().isBadRequest());
    // toggled again: open
    call(post(toggle), admin, "{\"page\": \"/shining\"}")
        .andExpect(jsonPath("$.data.restrictedPages").isEmpty());
    call(get("/admin/page-restrictions/" + p + "s"), admin, null)
        .andExpect(jsonPath("$.data.restrictedPages").isEmpty());
  }

  @Test
  void theChurchSummaryCountsEachChurchForAdminsAndAPastorSeesTheirOwn() throws Exception {
    call(get("/admin/church-summary"), admin, null)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data[*].church", hasItem(A)))
        .andExpect(jsonPath("$.data[*].church", hasItem(B)));
    call(get("/admin/church-summary"), as("pa"), null)
        .andExpect(jsonPath("$.data[*].church").value(contains(A)))
        .andExpect(jsonPath("$.data[0].completionRate").isNumber());
    call(get("/admin/church-summary"), as("t"), null).andExpect(status().isForbidden());
  }
}
