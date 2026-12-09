package com.sslecture.audit;

import com.sslecture.admin.dto.Page;
import com.sslecture.user.AccountRules;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 管理操作紀錄（database_schema.md 2.23、backend_api_spec.md〈GET /admin/audit-log〉）：改角色、重設密碼、停用帳號、
 * 邀請碼、頁面限制、家長綁定等，記下誰、什麼時候、對誰做了什麼。
 *
 * <p>在操作的同一個交易中寫入：操作失敗回滾時紀錄也不留下，成功時一定有紀錄。
 */
@Service
public class AuditLog {

  /** 一頁最多幾筆 */
  static final int MAX_PAGE_SIZE = 100;

  /** {@code GET /admin/audit-log} 的一筆 */
  public record Entry(
      long id,
      String actor,
      String action,
      String target,
      Map<String, Object> detail,
      Instant createdAt) {}

  private final AuditRepository repository;
  private final Clock clock;

  AuditLog(AuditRepository repository, Clock clock) {
    this.repository = repository;
    this.clock = clock;
  }

  /**
   * 記下一筆操作（必須在操作的交易中呼叫）。
   *
   * @param detail 依操作而定的內容（見 {@link AuditAction}）；值為 null 的項目不記
   */
  @Transactional(propagation = Propagation.MANDATORY)
  public void record(String actor, AuditAction action, String target, Map<String, ?> detail) {
    Map<String, Object> kept = new LinkedHashMap<>();
    if (detail != null) {
      detail.forEach((k, v) -> {
        if (v != null) {
          kept.put(k, v);
        }
      });
    }
    repository.save(
        new AuditEntry(
            actor,
            action,
            target,
            kept.isEmpty() ? null : kept,
            OffsetDateTime.now(clock)
                .withOffsetSameInstant(ZoneOffset.UTC)
                .truncatedTo(ChronoUnit.MILLIS)));
  }

  /** 查詢：新的在前，可依操作、帳號（執行者或受影響的帳號）篩選 */
  @Transactional(readOnly = true)
  public Page<Entry> search(String action, String username, int page, int pageSize) {
    if (page < 1 || pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
      throw AccountRules.invalid("pageSize", "page 須 ≥ 1，pageSize 須在 1–" + MAX_PAGE_SIZE + " 之間");
    }
    AuditAction filter = null;
    if (action != null && !action.isBlank()) {
      filter = AuditAction.fromCode(action.strip());
      if (filter == null) {
        throw AccountRules.invalid("action", "不認得的操作：" + action);
      }
    }
    String who = username == null || username.isBlank() ? null : AccountRules.normalize(username);
    var result = repository.search(filter, who, PageRequest.of(page - 1, pageSize));
    List<Entry> items =
        result.getContent().stream()
            .map(e ->
                new Entry(
                    e.getId(),
                    e.getActor(),
                    e.getAction().code(),
                    e.getTarget(),
                    e.getDetail(),
                    e.getCreatedAt().toInstant()))
            .toList();
    return new Page<>(items, result.getTotalElements(), page, pageSize);
  }
}
