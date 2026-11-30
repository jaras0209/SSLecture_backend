package com.sslecture;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.extension.AfterAllCallback;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.junit.jupiter.SpringExtension;

/**
 * 測試共用同一個資料庫，所以不能改動示範帳號（student、teacher、pastor、parent、admin）：其他測試
 * 依賴它們的初始狀態，改動後依執行順序才會失敗，很難查。這個擴充在每個 Spring 測試類別之後比對示範
 * 帳號與它們的綁定、配對，有變動就讓那個類別失敗並指出是哪一個。需要改帳號的測試請建立自己的帳號。
 *
 * <p>以 META-INF/services 自動套用到所有測試（junit-platform.properties）。
 */
public class SeedDataGuard implements BeforeAllCallback, AfterAllCallback {

  private static final String SEED = "('student', 'teacher', 'pastor', 'parent', 'admin')";

  private static final ExtensionContext.Namespace NAMESPACE =
      ExtensionContext.Namespace.create(SeedDataGuard.class);

  /** 類別開始前的狀態。與它比對（而不是與第一次的狀態），只有改動的那個類別失敗；另一個 Spring 設定會重建資料庫（drop-first），所以教會以名稱比對，不用 id。 */
  @Override
  public void beforeAll(ExtensionContext context) {
    JdbcTemplate jdbc = jdbc(context);
    if (jdbc != null) {
      context.getStore(NAMESPACE).put("before", snapshot(jdbc));
    }
  }

  @Override
  @SuppressWarnings("unchecked")
  public void afterAll(ExtensionContext context) {
    JdbcTemplate jdbc = jdbc(context);
    var before = (List<Map<String, Object>>) context.getStore(NAMESPACE).get("before");
    if (jdbc == null || before == null) {
      return;
    }
    assertThat(snapshot(jdbc))
        .as("%s 改動了示範帳號或它們的綁定、配對；請在測試中建立自己的帳號", context.getRequiredTestClass().getSimpleName())
        .isEqualTo(before);
  }

  /** 只有 @SpringBootTest 的類別有資料庫；巢狀類別由外層檢查 */
  private static JdbcTemplate jdbc(ExtensionContext context) {
    Class<?> test = context.getRequiredTestClass();
    if (test.getEnclosingClass() != null
        || !AnnotatedElementUtils.hasAnnotation(test, SpringBootTest.class)) {
      return null;
    }
    return SpringExtension.getApplicationContext(context).getBean(JdbcTemplate.class);
  }

  private static List<Map<String, Object>> snapshot(JdbcTemplate jdbc) {
    List<Map<String, Object>> rows =
        new java.util.ArrayList<>(
            jdbc.queryForList(
                "SELECT u.username, u.role, c.name AS church, u.gender, u.display_name,"
                    + " u.real_name, u.email, u.password_hash, u.is_active,"
                    + " u.must_change_password, u.token_version"
                    + " FROM users u LEFT JOIN churches c ON c.id = u.church_id"
                    + " WHERE u.username IN "
                    + SEED
                    + " ORDER BY u.username"));
    rows.addAll(
        jdbc.queryForList(
            "SELECT 'parent_children' AS kind, p.username AS parent, s.username AS student"
                + " FROM parent_children pc JOIN users p ON p.id = pc.parent_id"
                + " JOIN users s ON s.id = pc.student_id"
                + " WHERE p.username IN "
                + SEED
                + " OR s.username IN "
                + SEED
                + " ORDER BY parent, student"));
    rows.addAll(
        jdbc.queryForList(
            "SELECT 'student_assignments' AS kind, s.username AS student, t.username AS teacher,"
                + " p.username AS pastor FROM student_assignments a"
                + " JOIN users s ON s.id = a.student_id"
                + " LEFT JOIN users t ON t.id = a.teacher_id"
                + " LEFT JOIN users p ON p.id = a.pastor_id"
                + " WHERE s.username IN "
                + SEED
                + " OR t.username IN "
                + SEED
                + " OR p.username IN "
                + SEED
                + " ORDER BY student"));
    return rows;
  }
}
