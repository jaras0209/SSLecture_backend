package com.sslecture.feedback;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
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

/**
 * 心得回覆與新回覆提醒（backend_api_spec.md 第 4 節）的整合測試。每個測試建立自己的帳號：教會 A 有男教師、 女教師、男學員 s1 與 s2、牧者、家長（綁定 s1）；教會
 * B 有一位牧者。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FeedbackApiTests {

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
    p = "f" + SEQ.incrementAndGet() + ".";
    create("t", "teacher", A, "male");
    create("tf", "teacher", A, "female");
    create("s1", "student", A, "male");
    create("s2", "student", A, "male");
    create("pa", "pastor", A, null);
    create("par", "parent", A, null);
    create("pb", "pastor", B, null);
    call(put("/parents/" + p + "par/children/" + p + "s1"), admin, null).andExpect(status().isOk());
    jdbc.update("UPDATE users SET real_name = '王老師' WHERE username = ?", p + "t");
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

  private ResultActions reply(String who, String student, String course, String message)
      throws Exception {
    return call(
        post("/progress/" + p + student + "/" + course + "/feedback"),
        as(who),
        "{\"message\": \"%s\"}".formatted(message));
  }

  // ─── tests ─────────────────────────────────────────────────────────────────

  @Test
  void teachersPastorsAndAdminsReplyOldestFirst() throws Exception {
    reply("t", "s1", "bible-01", " 寫得很好 ")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.author").value(p + "t"))
        .andExpect(jsonPath("$.data.authorName").value("王老師"))
        .andExpect(jsonPath("$.data.message").value("寫得很好"));
    reply("pa", "s1", "bible-01", "繼續加油").andExpect(status().isOk());
    call(post("/progress/" + p + "s1/bible-01/feedback"), admin, "{\"message\": \"好\"}")
        .andExpect(status().isOk());
    call(get("/progress/" + p + "s1/bible-01/feedback"), as("s1"), null)
        .andExpect(jsonPath("$.data[*].message").value(contains("寫得很好", "繼續加油", "好")));
  }

  @Test
  void othersCannotReplyAndBlankOrLongRepliesAreRefused() throws Exception {
    // a teacher of the other gender, a pastor of another church, a parent, the student
    reply("tf", "s1", "bible-01", "x").andExpect(status().isForbidden());
    reply("pb", "s1", "bible-01", "x").andExpect(status().isForbidden());
    reply("par", "s1", "bible-01", "x").andExpect(status().isForbidden());
    reply("s1", "s1", "bible-01", "x").andExpect(status().isForbidden());
    reply("t", "s1", "bible-01", "  ")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
    reply("t", "s1", "bible-01", "字".repeat(1001)).andExpect(status().isBadRequest());
    reply("t", "s1", "nope", "x").andExpect(status().isNotFound());
  }

  @Test
  void whoCanReadTheReplies() throws Exception {
    reply("t", "s1", "bible-01", "好").andExpect(status().isOk());
    String one = "/progress/" + p + "s1/feedback";
    call(get(one), as("s1"), null).andExpect(status().isOk());
    call(get(one), as("par"), null)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.courses['bible-01'][0].message").value("好"));
    call(get(one), as("pa"), null).andExpect(status().isOk());
    call(get(one), as("tf"), null).andExpect(status().isForbidden());
    call(get(one), as("s2"), null).andExpect(status().isForbidden());
  }

  @Test
  void theStudentSeesWhatIsNewUntilTheyOpenTheCourse() throws Exception {
    reply("t", "s1", "bible-01", "一").andExpect(status().isOk());
    reply("t", "s1", "bible-01", "二").andExpect(status().isOk());
    reply("t", "s1", "lecture-02", "三").andExpect(status().isOk());
    String s1 = as("s1");
    String unread = "/progress/" + p + "s1/feedback/unread";
    call(get(unread), s1, null)
        .andExpect(jsonPath("$.data['bible-01']").value(2))
        .andExpect(jsonPath("$.data['lecture-02']").value(1));

    call(post("/progress/" + p + "s1/bible-01/feedback/seen"), s1, null)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.seenUpTo").exists());
    call(get(unread), s1, null)
        .andExpect(jsonPath("$.data['bible-01']").doesNotExist())
        .andExpect(jsonPath("$.data['lecture-02']").value(1));
    call(get("/progress/" + p + "s1/feedback"), s1, null)
        .andExpect(jsonPath("$.data.seenUpTo['bible-01']").exists())
        .andExpect(jsonPath("$.data.seenUpTo['lecture-02']").doesNotExist());

    // a later reply is new again
    reply("pa", "s1", "bible-01", "四").andExpect(status().isOk());
    call(get(unread), s1, null).andExpect(jsonPath("$.data['bible-01']").value(1));

    // only the student changes it: a parent or teacher looking doesn't
    call(post("/progress/" + p + "s1/bible-01/feedback/seen"), as("par"), null)
        .andExpect(status().isForbidden());
    call(get(unread), as("t"), null).andExpect(status().isForbidden());
    // nothing to see yet
    call(post("/progress/" + p + "s1/bible-02/feedback/seen"), s1, null)
        .andExpect(jsonPath("$.data.seenUpTo").doesNotExist());
  }

  @Test
  void theOverviewListsTheRepliesOfEveryVisibleStudent() throws Exception {
    reply("t", "s1", "bible-01", "一").andExpect(status().isOk());
    reply("t", "s2", "bible-02", "二").andExpect(status().isOk());
    call(get("/feedback"), as("t"), null)
        .andExpect(jsonPath("$.data['" + p + "s1']['bible-01'][0].message").value("一"))
        .andExpect(jsonPath("$.data['" + p + "s2']['bible-02'][0].message").value("二"));
    call(get("/feedback"), as("par"), null)
        .andExpect(jsonPath("$.data['" + p + "s1']").exists())
        .andExpect(jsonPath("$.data['" + p + "s2']").doesNotExist());
    call(get("/feedback"), as("tf"), null)
        .andExpect(jsonPath("$.data['" + p + "s1']").doesNotExist());
    call(get("/feedback").param("church", B), admin, null)
        .andExpect(jsonPath("$.data.keys()", not(hasItem(p + "s1"))));
  }
}
