package com.sslecture.booking;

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
 * 聽課預約（backend_api_spec.md 第 10 節）的整合測試。每個測試建立自己的帳號：教會 A 有男教師 t、女教師 tf、 擔任講師的男教師 lt（連結講師資料）、男學員
 * sm、女學員 sf、牧者 pa、家長 par（綁定 sm）；教會 B 有牧者 pb。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BookingApiTests {

  private static final AtomicInteger SEQ = new AtomicInteger();
  private static final String A = "愛與話語";
  private static final String B = "主大明";

  @Autowired MockMvc mvc;
  @Autowired JdbcTemplate jdbc;

  private String admin;
  private String p;
  private String lecturerId;

  @BeforeEach
  void setUp() throws Exception {
    jdbc.update("DELETE FROM auth_attempts");
    admin = token("admin", "123456");
    p = "b" + SEQ.incrementAndGet() + ".";
    create("t", "teacher", A, "male");
    create("tf", "teacher", A, "female");
    create("lt", "teacher", A, "male");
    create("sm", "student", A, "male");
    create("sf", "student", A, "female");
    create("pa", "pastor", A, null);
    create("pb", "pastor", B, null);
    create("par", "parent", A, null);
    call(put("/parents/" + p + "par/children/" + p + "sm"), admin, null).andExpect(status().isOk());
    String body =
        call(
                post("/lecturers"),
                admin,
                ("{\"name\": \"%s講師\", \"title\": \"pastor\", \"church\": \"%s\","
                        + " \"courseIds\": [\"bible-01\"], \"linkedUsername\": \"%s\"}")
                    .formatted(p, A, p + "lt"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    lecturerId = JsonPath.read(body, "$.data.id");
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

  /** 台灣時間，現在加上幾天 */
  private static String taipeiInDays(int days) {
    return LocalDateTime.now(WallClockTime.TAIPEI)
        .plusDays(days)
        .format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"));
  }

  private String bookingJson(String at, String... students) {
    StringBuilder list = new StringBuilder();
    for (String s : students) {
      list.append(list.isEmpty() ? "" : ", ").append('"').append(p).append(s).append('"');
    }
    return ("{\"courseId\": \"bible-01\", \"courseTitle\": \"聖經時觀\", \"lecturerId\": \"%s\","
            + " \"lecturerName\": \"%s講師\", \"lecturerTitle\": \"牧師\", \"proposedAt\": \"%s\","
            + " \"durationMinutes\": 90, \"prep\": {\"scriptures\": [\"約翰福音 1:1-18\"],"
            + " \"readingNotes\": \"先讀\", \"materials\": \"\"}, \"studentUsernames\": [%s]}")
        .formatted(lecturerId, p, at, list);
  }

  /** 教師 t 預約，回傳場次 id */
  private String book(String... students) throws Exception {
    String body =
        call(post("/bookings/sessions"), as("t"), bookingJson(taipeiInDays(3), students))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return JsonPath.read(body, "$.data.id");
  }

  /** 把場次的時間移到過去（課已開始）：預約只能是未來的時間，所以直接改資料庫 */
  private void startedAnHourAgo(String id) {
    jdbc.update(
        "UPDATE booking_sessions SET created_at = UTC_TIMESTAMP(3) - INTERVAL 2 DAY,"
            + " proposed_at = UTC_TIMESTAMP(3) - INTERVAL 1 HOUR,"
            + " confirmed_at = IF(confirmed_at IS NULL, NULL, UTC_TIMESTAMP(3) - INTERVAL 1 HOUR)"
            + " WHERE id = ?",
        id);
  }

  private String mine() {
    return "$.data[?(@.teacherUsername == '" + p + "t')]";
  }

  // ─── tests ─────────────────────────────────────────────────────────────────

  @Test
  void aTeacherBooksStudentsTheyMaySeeForATimeStillToCome() throws Exception {
    String t = as("t");
    call(post("/bookings/sessions"), t, bookingJson(taipeiInDays(3), "sm"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("pending"))
        .andExpect(jsonPath("$.data.lecturerTitle").value("pastor"))
        .andExpect(jsonPath("$.data.church").value(A))
        .andExpect(jsonPath("$.data.prep.scriptures[0]").value("約翰福音 1:1-18"))
        .andExpect(jsonPath("$.data.isGroupSession").value(false))
        .andExpect(jsonPath("$.data.attendees[0].studentUsername").value(p + "sm"))
        .andExpect(jsonPath("$.data.attendees[0].attendanceStatus").value("invited"));
    // a student of the other gender, a time already past, no students
    call(post("/bookings/sessions"), t, bookingJson(taipeiInDays(3), "sm", "sf"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.error.code").value("STUDENT_NOT_VISIBLE"));
    call(post("/bookings/sessions"), t, bookingJson(taipeiInDays(-1), "sm"))
        .andExpect(status().isBadRequest());
    call(post("/bookings/sessions"), t, bookingJson(taipeiInDays(3)))
        .andExpect(status().isBadRequest());
    // only teachers and admins book
    call(post("/bookings/sessions"), as("sm"), bookingJson(taipeiInDays(3), "sm"))
        .andExpect(status().isForbidden());
    call(post("/bookings/sessions"), as("pa"), bookingJson(taipeiInDays(3), "sm"))
        .andExpect(status().isForbidden());
  }

  @Test
  void eachSeesTheBookingsTheyShould() throws Exception {
    String id = book("sm");
    String all = "$.data[*].id";
    call(get("/bookings/sessions"), as("t"), null).andExpect(jsonPath(all, hasItem(id)));
    call(get("/bookings/sessions"), as("lt"), null).andExpect(jsonPath(all, hasItem(id)));
    call(get("/bookings/sessions"), as("pa"), null).andExpect(jsonPath(all, hasItem(id)));
    call(get("/bookings/sessions"), as("sm"), null).andExpect(jsonPath(all, hasItem(id)));
    call(get("/bookings/sessions"), as("par"), null).andExpect(jsonPath(all, hasItem(id)));
    call(get("/bookings/sessions"), as("tf"), null).andExpect(jsonPath(all, not(hasItem(id))));
    call(get("/bookings/sessions"), as("sf"), null).andExpect(jsonPath(all, not(hasItem(id))));
    call(get("/bookings/sessions"), as("pb"), null).andExpect(jsonPath(all, not(hasItem(id))));
    // filters: "my lectures" only for oneself; a pastor only their own church
    call(get("/bookings/sessions").param("lecturerUsername", p + "lt"), as("lt"), null)
        .andExpect(jsonPath(all).value(contains(id)));
    call(get("/bookings/sessions").param("lecturerUsername", p + "lt"), as("t"), null)
        .andExpect(status().isForbidden());
    call(get("/bookings/sessions").param("church", B), as("pa"), null)
        .andExpect(status().isForbidden());
    call(get("/bookings/sessions").param("studentUsername", p + "sm"), as("par"), null)
        .andExpect(jsonPath(all).value(contains(id)));
    call(get("/bookings/sessions").param("studentUsername", p + "sf"), as("par"), null)
        .andExpect(status().isForbidden());
  }

  @Test
  void aBookingWithoutALecturerIsListedForEveryoneWhoSeesIt() throws Exception {
    String json =
        bookingJson(taipeiInDays(3), "sm").replace("\"lecturerId\": \"" + lecturerId + "\",", "");
    String body =
        call(post("/bookings/sessions"), as("t"), json)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.lecturerId").doesNotExist())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String id = JsonPath.read(body, "$.data.id");
    String all = "$.data[*].id";
    // a student, a parent and a teacher with no lecturer record of their own
    call(get("/bookings/sessions"), as("sm"), null).andExpect(jsonPath(all, hasItem(id)));
    call(get("/bookings/sessions"), as("par"), null).andExpect(jsonPath(all, hasItem(id)));
    call(get("/bookings/sessions").param("includeAttendees", "true"), as("t"), null)
        .andExpect(jsonPath(all, hasItem(id)));
  }

  @Test
  void aTeacherSeesOnlyTheirStudentsAndHowManyAreHidden() throws Exception {
    String id = book("sm");
    // an admin adds a student this teacher can't see
    call(
            post("/bookings/sessions/" + id + "/attendees"),
            admin,
            "{\"studentUsername\": \"" + p + "sf\"}")
        .andExpect(status().isOk());
    call(get("/bookings/sessions").param("includeAttendees", "true"), as("t"), null)
        .andExpect(jsonPath(mine() + ".attendees[*].studentUsername").value(contains(p + "sm")))
        .andExpect(jsonPath(mine() + ".hiddenAttendeeCount").value(contains(1)))
        .andExpect(jsonPath(mine() + ".isGroupSession").value(contains(true)));
    // the lecturer and the pastor see everyone; a parent only their child
    call(get("/bookings/sessions/" + id + "/attendees"), as("lt"), null)
        .andExpect(
            jsonPath("$.data.attendees[*].studentUsername")
                .value(containsInAnyOrder(p + "sm", p + "sf")))
        .andExpect(jsonPath("$.data.hiddenAttendeeCount").value(0));
    call(get("/bookings/sessions/" + id + "/attendees"), as("pa"), null)
        .andExpect(jsonPath("$.data.hiddenAttendeeCount").value(0));
    call(get("/bookings/sessions/" + id + "/attendees"), as("par"), null)
        .andExpect(jsonPath("$.data.attendees[*].studentUsername").value(contains(p + "sm")));
    call(get("/bookings/sessions/" + id + "/attendees"), as("tf"), null)
        .andExpect(status().isForbidden());
    // the same student twice
    call(
            post("/bookings/sessions/" + id + "/attendees"),
            as("t"),
            "{\"studentUsername\": \"" + p + "sm\"}")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error.code").value("ATTENDEE_ALREADY_EXISTS"));
  }

  @Test
  void confirmingRecordingAndCompletingFollowTheTimeRules() throws Exception {
    String id = book("sm");
    String t = as("t");
    String status = "/bookings/sessions/" + id + "/status";
    String attendee = "/bookings/sessions/" + id + "/attendees/" + p + "sm";
    // nothing is recorded before the time is confirmed
    call(patch(attendee), as("lt"), "{\"attendanceStatus\": \"attended\"}")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error.code").value("BOOKING_NOT_CONFIRMED"));
    call(
            patch(status),
            t,
            "{\"status\": \"confirmed\", \"confirmedAt\": \"%s\"}".formatted(taipeiInDays(-1)))
        .andExpect(status().isBadRequest());
    call(
            patch(status),
            as("lt"),
            "{\"status\": \"confirmed\", \"confirmedAt\": \"%s\"}".formatted(taipeiInDays(4)))
        .andExpect(status().isForbidden());
    call(
            patch(status),
            t,
            "{\"status\": \"confirmed\", \"confirmedAt\": \"%s\"}".formatted(taipeiInDays(4)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("confirmed"));
    call(
            patch(status),
            t,
            "{\"status\": \"confirmed\", \"confirmedAt\": \"%s\"}".formatted(taipeiInDays(5)))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error.code").value("BOOKING_NOT_PENDING"));
    // confirmed, but it hasn't started
    call(patch(attendee), as("lt"), "{\"attendanceStatus\": \"attended\"}")
        .andExpect(jsonPath("$.error.code").value("BOOKING_NOT_STARTED"));
    call(post("/bookings/sessions/" + id + "/complete"), t, "{\"teacherSessionNotes\": \"x\"}")
        .andExpect(jsonPath("$.error.code").value("BOOKING_NOT_STARTED"));

    startedAnHourAgo(id);
    // the lecturer records attendance only; the student writes only their own feedback
    call(patch(attendee), as("lt"), "{\"attendanceStatus\": \"absent\"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.attendanceStatus").value("absent"));
    call(patch(attendee), as("lt"), "{\"teacherFeedback\": \"x\"}")
        .andExpect(status().isForbidden());
    call(patch(attendee), as("sm"), "{\"studentFeedback\": \"收穫很多\"}")
        .andExpect(jsonPath("$.data.studentFeedback").value("收穫很多"))
        .andExpect(jsonPath("$.data.feedbackAt").exists());
    call(patch(attendee), as("sm"), "{\"attendanceStatus\": \"attended\"}")
        .andExpect(status().isForbidden());
    call(patch(attendee), as("par"), "{\"studentFeedback\": \"x\"}")
        .andExpect(status().isForbidden());

    // completed in one go, with each student's attendance and feedback
    call(
            post("/bookings/sessions/" + id + "/complete"),
            t,
            ("{\"teacherSessionNotes\": \"大家都很投入\", \"attendees\": {\"%ssm\":"
                    + " {\"attendanceStatus\": \"attended\", \"teacherFeedback\": \"專心\"}}}")
                .formatted(p))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("completed"))
        .andExpect(jsonPath("$.data.teacherSessionNotes").value("大家都很投入"))
        .andExpect(jsonPath("$.data.attendees[0].attendanceStatus").value("attended"))
        .andExpect(jsonPath("$.data.attendees[0].teacherFeedback").value("專心"));
    // whoever looks after the student sees when they last came, not only the teacher who booked it
    String members = "$.data[?(@.username == '" + p + "sm')]";
    call(get("/users"), as("pa"), null)
        .andExpect(jsonPath(members + ".createdAt").isNotEmpty())
        .andExpect(jsonPath(members + ".lastAttendedAt").isNotEmpty());
    // attendance can still be corrected afterwards
    call(patch(attendee), as("lt"), "{\"attendanceStatus\": \"absent\"}")
        .andExpect(status().isOk());
    call(get("/users"), as("pa"), null).andExpect(jsonPath(members + ".lastAttendedAt").isEmpty());
    call(patch(status), t, "{\"status\": \"cancelled\"}")
        .andExpect(jsonPath("$.error.code").value("INVALID_STATUS_TRANSITION"));
  }

  @Test
  void aLectureAlreadyHeldCanStillBeConfirmedThenRecorded() throws Exception {
    String id = book("sm");
    String t = as("t");
    String status = "/bookings/sessions/" + id + "/status";
    startedAnHourAgo(id); // booked two days ago; its proposed time passed unconfirmed
    String confirm = "{\"status\": \"confirmed\", \"confirmedAt\": \"%s\"}";
    // not before it was booked
    call(patch(status), t, confirm.formatted(taipeiInDays(-3)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
    call(patch(status), t, "{\"status\": \"confirmed\"}").andExpect(status().isBadRequest());

    String held = taipeiInDays(-1);
    call(patch(status), t, confirm.formatted(held))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("confirmed"))
        .andExpect(jsonPath("$.data.confirmedAt").value(held));
    call(
            post("/bookings/sessions/" + id + "/complete"),
            t,
            "{\"attendees\": {\"%ssm\": {\"attendanceStatus\": \"attended\"}}}".formatted(p))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("completed"))
        .andExpect(jsonPath("$.data.attendees[0].attendanceStatus").value("attended"));
  }

  @Test
  void aTeacherBooksOnlyForTheirOwnChurchSoNoOtherPastorSeesTheirStudents() throws Exception {
    // the last } closes the request: put church inside it
    String json = bookingJson(taipeiInDays(3), "sm");
    json = json.substring(0, json.length() - 1) + ", \"church\": \"" + B + "\"}";
    call(post("/bookings/sessions"), as("t"), json).andExpect(status().isForbidden());
    call(get("/bookings/sessions").param("includeAttendees", "true"), as("pb"), null)
        .andExpect(jsonPath("$.data[*].attendees[*].studentUsername", not(hasItem(p + "sm"))));
    // their own church named outright is fine
    String own = bookingJson(taipeiInDays(3), "sm");
    own = own.substring(0, own.length() - 1) + ", \"church\": \"" + A + "\"}";
    call(post("/bookings/sessions"), as("t"), own)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.church").value(A));
  }

  @Test
  void cancellingAndDeleting() throws Exception {
    String id = book("sm");
    String t = as("t");
    call(
            patch("/bookings/sessions/" + id + "/status"),
            t,
            "{\"status\": \"cancelled\", \"cancelReason\": \"講師臨時有事\"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.cancelReason").value("講師臨時有事"));
    // cancelled bookings aren't in "my lectures"
    call(get("/bookings/sessions").param("lecturerUsername", p + "lt"), as("lt"), null)
        .andExpect(jsonPath("$.data[*].id", not(hasItem(id))));
    // nobody is added to a cancelled booking
    call(
            post("/bookings/sessions/" + id + "/attendees"),
            t,
            "{\"studentUsername\": \"" + p + "sm2\"}")
        .andExpect(jsonPath("$.error.code").value("INVALID_STATUS_TRANSITION"));
    call(patch("/bookings/sessions/" + id + "/prep"), t, "{\"materials\": \"筆記本\"}")
        .andExpect(jsonPath("$.data.prep.materials").value("筆記本"))
        .andExpect(jsonPath("$.data.prep.scriptures[0]").value("約翰福音 1:1-18"));
    call(delete("/bookings/sessions/" + id), as("tf"), null).andExpect(status().isForbidden());
    call(delete("/bookings/sessions/" + id), t, null).andExpect(status().isOk());
    call(get("/bookings/sessions/" + id + "/attendees"), t, null).andExpect(status().isNotFound());
  }
}
