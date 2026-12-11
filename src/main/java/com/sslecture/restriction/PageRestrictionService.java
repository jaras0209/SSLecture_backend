package com.sslecture.restriction;

import com.sslecture.audit.AuditAction;
import com.sslecture.audit.AuditLog;
import com.sslecture.common.api.BusinessException;
import com.sslecture.common.api.ErrorCode;
import com.sslecture.user.AccountRules;
import com.sslecture.user.Role;
import com.sslecture.user.User;
import com.sslecture.user.UserRepository;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 頁面存取限制（backend_api_spec.md 第 8 節）。管理員設定；每個人可以讀自己的（前端的路由依此擋下頁面，也在 {@code GET /auth/me} 的 {@code
 * restrictedPages}）。
 */
@Service
public class PageRestrictionService {

  private static final Pattern PAGE = Pattern.compile("/[a-z0-9/_-]{1,99}");

  private final PageRestrictionRepository restrictions;
  private final UserRepository users;

  private final AuditLog audit;

  PageRestrictionService(
      PageRestrictionRepository restrictions, UserRepository users, AuditLog audit) {
    this.restrictions = restrictions;
    this.users = users;
    this.audit = audit;
  }

  /** 這個帳號關閉的頁面 */
  @Transactional(readOnly = true)
  public List<String> pagesOf(UUID userId) {
    return restrictions.findPages(userId);
  }

  /** 管理員：每個有限制的帳號；其他人：只有自己 */
  @Transactional(readOnly = true)
  public Map<String, List<String>> visible(UUID viewerId) {
    User viewer = viewer(viewerId);
    if (viewer.getRole() != Role.ADMIN) {
      List<String> own = restrictions.findPages(viewer.getId());
      return own.isEmpty() ? Map.of() : Map.of(viewer.getUsername(), own);
    }
    Map<String, List<String>> result = new LinkedHashMap<>();
    for (Object[] row : restrictions.findAllWithUsernames()) {
      result.computeIfAbsent((String) row[0], k -> new ArrayList<>()).add((String) row[1]);
    }
    return result;
  }

  @Transactional(readOnly = true)
  public List<String> of(UUID viewerId, String username) {
    requireAdmin(viewerId);
    return restrictions.findPages(target(username).getId());
  }

  /** 有則移除、無則新增；回傳之後的清單 */
  @Transactional
  public List<String> toggle(UUID viewerId, String username, String page) {
    User admin = viewer(viewerId);
    if (admin.getRole() != Role.ADMIN) {
      throw new BusinessException(ErrorCode.FORBIDDEN);
    }
    User user = target(username);
    // 關閉自己的頁面（例如 /admin）會把自己鎖在管理頁面外
    if (user.getId().equals(admin.getId())) {
      throw AccountRules.invalid("username", "不能限制自己的頁面");
    }
    String path = page == null ? "" : page.strip();
    if (!PAGE.matcher(path).matches()) {
      throw AccountRules.invalid("page", "須為以 / 開頭的頁面路徑");
    }
    restrictions
        .find(user.getId(), path)
        .ifPresentOrElse(
            restrictions::delete, () -> restrictions.save(new PageRestriction(user.getId(), path)));
    restrictions.flush();
    List<String> pages = restrictions.findPages(user.getId());
    Map<String, Object> detail = new LinkedHashMap<>();
    detail.put("page", path);
    detail.put("restricted", pages.contains(path));
    audit.record(admin.getUsername(), AuditAction.PAGE_RESTRICTION, user.getUsername(), detail);
    return pages;
  }

  private void requireAdmin(UUID viewerId) {
    if (viewer(viewerId).getRole() != Role.ADMIN) {
      throw new BusinessException(ErrorCode.FORBIDDEN);
    }
  }

  private User target(String username) {
    return users
        .findByUsername(AccountRules.normalize(username))
        .filter(User::isActive)
        .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
  }

  private User viewer(UUID id) {
    return users.findById(id).orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
  }
}
