package com.sslecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.sslecture.admin.AdminUserService;
import com.sslecture.care.CareService;
import com.sslecture.care.dto.AssignmentRequest;
import com.sslecture.user.User;
import com.sslecture.user.UserRepository;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

/** 兩個請求同時修改同一筆資料：彼此的修改都要留下，也不因同時建立而失敗。 （換發與登出同時發生見 auth.session.SessionRaceTests） */
@SpringBootTest
@ActiveProfiles("test")
class ConcurrentWritesTests {

  private static final AtomicInteger SEQ = new AtomicInteger();

  @Autowired UserRepository users;
  @Autowired AdminUserService admin;
  @Autowired CareService care;
  @Autowired TransactionTemplate transactions;
  @Autowired JdbcTemplate jdbc;

  private UUID adminId;

  @BeforeEach
  void findAdmin() {
    adminId = users.findByUsername("admin").orElseThrow().getId();
  }

  /** A student of 愛與話語 with a gender, made directly in the database */
  private String student(String gender) {
    String username = "cw." + System.currentTimeMillis() % 100000 + "." + SEQ.incrementAndGet();
    jdbc.update(
        """
        INSERT INTO users (username, password_hash, role, church_id, gender)
        VALUES (?, 'x', 'student', (SELECT id FROM churches WHERE name = '愛與話語'), ?)
        """,
        username,
        gender);
    return username;
  }

  @Test
  void aSignInSavedAfterTheAccountWasDisabledKeepsItDisabled() {
    String username = student("male");
    int versionBefore =
        jdbc.queryForObject(
            "SELECT token_version FROM users WHERE username = ?", Integer.class, username);

    transactions.executeWithoutResult(tx -> {
      // The sign-in has read the account ...
      User user = users.findByUsername(username).orElseThrow();
      // ... an admin disables it in the meantime ...
      CompletableFuture.runAsync(
              () -> transactions.executeWithoutResult(t -> admin.delete(username, "admin")))
          .join();
      // ... and the sign-in saves when it last signed in
      user.setLastLoginAt(OffsetDateTime.now());
    });

    var row =
        jdbc.queryForMap(
            "SELECT is_active, token_version, last_login_at FROM users WHERE username = ?",
            username);
    assertThat(row.get("is_active")).isEqualTo(false);
    assertThat((Integer) row.get("token_version")).isGreaterThan(versionBefore);
    assertThat(row.get("last_login_at")).isNotNull();
  }

  /** Run both at the same moment, a few times over */
  private static void together(Runnable a, Runnable b) {
    CyclicBarrier start = new CyclicBarrier(2);
    Supplier<Runnable> atStart =
        () ->
            () -> {
              try {
                start.await();
              } catch (Exception e) {
                throw new IllegalStateException(e);
              }
            };
    Runnable waitA = atStart.get();
    Runnable waitB = atStart.get();
    CompletableFuture.allOf(
            CompletableFuture.runAsync(() -> {
              waitA.run();
              a.run();
            }),
            CompletableFuture.runAsync(() -> {
              waitB.run();
              b.run();
            }))
        .join();
  }

  @Test
  void aMentorAndAPastorAssignedAtTheSameMomentAreBothKept() {
    for (int round = 0; round < 8; round++) {
      String student = student("male");
      together(
          () -> care.assign(adminId, student, new AssignmentRequest("teacher", null)),
          () -> care.assign(adminId, student, new AssignmentRequest(null, "pastor")));
      var view = care.assignment(adminId, student);
      assertThat(List.of(String.valueOf(view.teacher()), String.valueOf(view.pastor())))
          .as("round %d", round)
          .containsExactly("teacher", "pastor");
    }
  }

  @Test
  void bindingTheSameChildTwiceAtOnceBindsItOnce() {
    for (int round = 0; round < 8; round++) {
      String student = student("female");
      together(
          () -> care.bind(adminId, "parent", student), () -> care.bind(adminId, "parent", student));
      Integer rows =
          jdbc.queryForObject(
              """
              SELECT COUNT(*) FROM parent_children pc JOIN users u ON u.id = pc.student_id
              WHERE u.username = ?
              """,
              Integer.class,
              student);
      assertThat(rows).as("round %d", round).isEqualTo(1);
    }
  }
}
