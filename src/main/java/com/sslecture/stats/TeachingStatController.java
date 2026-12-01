package com.sslecture.stats;

import com.sslecture.auth.jwt.AuthenticatedUser;
import com.sslecture.common.api.ApiResponse;
import com.sslecture.stats.dto.StatRequest;
import com.sslecture.stats.dto.StatSummary;
import com.sslecture.stats.dto.StatView;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 年度教學統計（backend_api_spec.md 第 9 節） */
@RestController
@RequestMapping("/teaching-stats")
class TeachingStatController {

  private final TeachingStatService service;

  TeachingStatController(TeachingStatService service) {
    this.service = service;
  }

  @GetMapping
  ApiResponse<List<StatView>> list(
      @AuthenticationPrincipal AuthenticatedUser current,
      @RequestParam(required = false) Integer year,
      @RequestParam(required = false) String teacherUsername) {
    return ApiResponse.ok(service.list(current.userId(), year, teacherUsername));
  }

  @GetMapping("/summary")
  ApiResponse<StatSummary> summary(
      @AuthenticationPrincipal AuthenticatedUser current, @RequestParam int year) {
    return ApiResponse.ok(service.summary(current.userId(), year));
  }

  @PutMapping("/{teacherUsername}/{year}")
  ApiResponse<StatView> put(
      @AuthenticationPrincipal AuthenticatedUser current,
      @PathVariable String teacherUsername,
      @PathVariable int year,
      @RequestBody StatRequest request) {
    return ApiResponse.ok(service.put(current.userId(), teacherUsername, year, request));
  }
}
