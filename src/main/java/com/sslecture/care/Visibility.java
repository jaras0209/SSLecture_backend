package com.sslecture.care;

import com.sslecture.church.Church;
import com.sslecture.user.ParentChildRepository;
import com.sslecture.user.Role;
import com.sslecture.user.User;
import com.sslecture.user.UserRepository;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * 「誰看得到誰」（backend_api_spec.md〈可見範圍規則〉，與前端 src/utils/scope.ts 相同）。每個回傳或修改學員資料的 API 都經過這裡，規則只寫在這一處。
 *
 * <ul>
 *   <li>教師：同教會、同性別的學員；任一方尚未設定性別時看不到
 *   <li>牧者：同教會的所有學員（不分性別）
 *   <li>管理員、沒有所屬教會的 SS 中央：所有學員
 *   <li>家長：綁定的孩子
 *   <li>學員：只有自己
 * </ul>
 *
 * <p>講師在自己授課的預約中看得到全部學員（不分性別），屬於預約的 API，之後一起加入。
 */
@Component
public class Visibility {

  private final UserRepository users;
  private final ParentChildRepository parentChildren;

  Visibility(UserRepository users, ParentChildRepository parentChildren) {
    this.users = users;
    this.parentChildren = parentChildren;
  }

  /** {@code viewer} 是否看得到學員 {@code student}（看自己永遠可以）。 */
  public boolean canView(User viewer, User student) {
    if (viewer.getId().equals(student.getId())) {
      return true;
    }
    if (!student.isActive() || student.getRole() != Role.STUDENT) {
      return false;
    }
    return switch (viewer.getRole()) {
      case STUDENT -> false;
      case PARENT ->
          parentChildren.existsById(
              new com.sslecture.user.ParentChild.Key(viewer.getId(), student.getId()));
      case TEACHER ->
          sameChurch(viewer, student)
              && viewer.getGender() != null
              && viewer.getGender() == student.getGender();
      case PASTOR -> viewer.getChurch() == null || sameChurch(viewer, student);
      case ADMIN -> true;
    };
  }

  /** {@code teacher} 能否擔任 {@code student} 的輔導教師（看得到他，前端 canMentor()）。 */
  public boolean canMentor(User teacher, User student) {
    return teacher.isActive() && teacher.getRole() == Role.TEACHER && canView(teacher, student);
  }

  /** 牧者是否負責 {@code member} 所屬的教會（同教會；沒有所屬教會的牧者負責全部）。 */
  public boolean pastorsChurchOf(User pastor, User member) {
    return pastor.getRole() == Role.PASTOR
        && (pastor.getChurch() == null || sameChurch(pastor, member));
  }

  /** {@code viewer} 的頁面需要的帳號：自己，加上依上面的規則看得到的人。 */
  public List<User> visibleAccounts(User viewer) {
    return visibleAccounts(viewer, null);
  }

  /** 同上，只留 {@code church} 的帳號（{@code null} 表示不篩選；自己一定在內）。看得到所有教會的 管理員與 SS 中央牧者只讀出這間教會，不讀全部。 */
  public List<User> visibleAccounts(User viewer, Church church) {
    Map<UUID, User> result = new LinkedHashMap<>();
    result.put(viewer.getId(), viewer);
    List<User> all = church == null ? null : users.findActiveByChurch(church);
    List<User> candidates =
        switch (viewer.getRole()) {
          case STUDENT -> List.of();
          case PARENT -> {
            Set<UUID> children = childIds(viewer);
            yield children.isEmpty() ? List.of() : users.findActiveByIds(children);
          }
          // 牧者管理教會的配對、性別與家長綁定，所以看得到教會裡的教師、家長、牧者，不只學員
          case PASTOR ->
              viewer.getChurch() == null
                  ? (all != null ? all : users.findAllActive())
                  : users.findActiveByChurch(viewer.getChurch());
          case TEACHER ->
              viewer.getChurch() == null
                  ? List.of()
                  : users.findActiveByChurch(viewer.getChurch()).stream()
                      .filter(u -> canView(viewer, u))
                      .toList();
          case ADMIN -> all != null ? all : users.findAllActive();
        };
    for (User user : candidates) {
      if (user.isActive() && (church == null || sameChurch(user, church))) {
        result.putIfAbsent(user.getId(), user);
      }
    }
    return new ArrayList<>(result.values());
  }

  /** 家長綁定的孩子的 id */
  Set<UUID> childIds(User parent) {
    return new HashSet<>(parentChildren.findChildIds(parent.getId()));
  }

  private static boolean sameChurch(User user, Church church) {
    return user.getChurch() != null && Objects.equals(user.getChurch().getId(), church.getId());
  }

  private static boolean sameChurch(User a, User b) {
    return a.getChurch() != null
        && b.getChurch() != null
        && Objects.equals(a.getChurch().getId(), b.getChurch().getId());
  }
}
