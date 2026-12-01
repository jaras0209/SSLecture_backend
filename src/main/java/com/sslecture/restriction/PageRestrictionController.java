package com.sslecture.restriction;

import com.sslecture.auth.jwt.AuthenticatedUser;
import com.sslecture.common.api.ApiResponse;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** 頁面存取限制（backend_api_spec.md 第 8 節） */
@RestController
class PageRestrictionController {

  /** {@code POST .../toggle} */
  record ToggleRequest(String page) {}

  /** 一個帳號關閉的頁面 */
  record Restrictions(String username, List<String> restrictedPages) {}

  private final PageRestrictionService service;

  PageRestrictionController(PageRestrictionService service) {
    this.service = service;
  }

  @GetMapping("/page-restrictions")
  ApiResponse<Map<String, List<String>>> visible(
      @AuthenticationPrincipal AuthenticatedUser current) {
    return ApiResponse.ok(service.visible(current.userId()));
  }

  @GetMapping("/admin/page-restrictions/{username}")
  ApiResponse<Restrictions> of(
      @AuthenticationPrincipal AuthenticatedUser current, @PathVariable String username) {
    return ApiResponse.ok(new Restrictions(username, service.of(current.userId(), username)));
  }

  @PostMapping("/admin/page-restrictions/{username}/toggle")
  ApiResponse<Restrictions> toggle(
      @AuthenticationPrincipal AuthenticatedUser current,
      @PathVariable String username,
      @RequestBody ToggleRequest request) {
    return ApiResponse.ok(
        new Restrictions(username, service.toggle(current.userId(), username, request.page())));
  }
}
