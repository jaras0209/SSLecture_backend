package com.sslecture.shining;

import com.sslecture.auth.jwt.AuthenticatedUser;
import com.sslecture.common.api.ApiResponse;
import com.sslecture.shining.dto.ShiningPatch;
import com.sslecture.shining.dto.ShiningView;
import com.sslecture.shining.dto.ThemeDeleted;
import com.sslecture.shining.dto.ThemeRequest;
import com.sslecture.shining.dto.ThemeView;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 閃耀計畫與專題主題（backend_api_spec.md 第 7 節） */
@RestController
class ShiningController {

  private final ShiningService service;

  ShiningController(ShiningService service) {
    this.service = service;
  }

  @GetMapping("/shining")
  ApiResponse<Map<String, ShiningView>> overview(
      @AuthenticationPrincipal AuthenticatedUser current) {
    return ApiResponse.ok(service.overview(current.userId()));
  }

  @GetMapping("/shining/{username}")
  ApiResponse<ShiningView> get(
      @AuthenticationPrincipal AuthenticatedUser current, @PathVariable String username) {
    return ApiResponse.ok(service.get(current.userId(), username));
  }

  @PatchMapping("/shining/{username}")
  ApiResponse<ShiningView> update(
      @AuthenticationPrincipal AuthenticatedUser current,
      @PathVariable String username,
      @RequestBody ShiningPatch patch) {
    return ApiResponse.ok(service.update(current.userId(), username, patch));
  }

  @GetMapping("/themes")
  ApiResponse<List<ThemeView>> themes(
      @RequestParam(required = false) String church, @RequestParam(required = false) String type) {
    return ApiResponse.ok(service.themes(church, type));
  }

  @PostMapping("/themes")
  ApiResponse<ThemeView> add(
      @AuthenticationPrincipal AuthenticatedUser current, @RequestBody ThemeRequest request) {
    return ApiResponse.ok(service.addTheme(current.userId(), request));
  }

  @PutMapping("/themes/{id}")
  ApiResponse<ThemeView> rename(
      @AuthenticationPrincipal AuthenticatedUser current,
      @PathVariable String id,
      @RequestBody ThemeRequest request) {
    return ApiResponse.ok(service.renameTheme(current.userId(), id, request.name()));
  }

  @DeleteMapping("/themes/{id}")
  ApiResponse<ThemeDeleted> delete(
      @AuthenticationPrincipal AuthenticatedUser current, @PathVariable String id) {
    return ApiResponse.ok(service.deleteTheme(current.userId(), id));
  }
}
