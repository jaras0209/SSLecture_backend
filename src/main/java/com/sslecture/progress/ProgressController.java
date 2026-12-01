package com.sslecture.progress;

import com.sslecture.auth.jwt.AuthenticatedUser;
import com.sslecture.common.api.ApiResponse;
import com.sslecture.progress.dto.CourseSessions;
import com.sslecture.progress.dto.CreatedSession;
import com.sslecture.progress.dto.ManagedStudents;
import com.sslecture.progress.dto.ProgressView;
import com.sslecture.progress.dto.SessionRequest;
import com.sslecture.progress.dto.SessionView;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 聽課紀錄與進度（backend_api_spec.md 第 4 節），以及教師輔導的學員（第 6 節） */
@RestController
class ProgressController {

  private final ProgressService service;

  ProgressController(ProgressService service) {
    this.service = service;
  }

  @GetMapping("/progress")
  ApiResponse<List<ProgressView>> overview(
      @AuthenticationPrincipal AuthenticatedUser current,
      @RequestParam(required = false) String church,
      @RequestParam(defaultValue = "false") boolean includeSessions) {
    return ApiResponse.ok(service.overview(current.userId(), church, includeSessions));
  }

  @GetMapping("/progress/{username}")
  ApiResponse<ProgressView> progress(
      @AuthenticationPrincipal AuthenticatedUser current,
      @PathVariable String username,
      @RequestParam(defaultValue = "false") boolean includeSessions) {
    return ApiResponse.ok(service.progress(current.userId(), username, includeSessions));
  }

  @GetMapping("/progress/{username}/{courseId}/sessions")
  ApiResponse<CourseSessions> sessions(
      @AuthenticationPrincipal AuthenticatedUser current,
      @PathVariable String username,
      @PathVariable String courseId) {
    return ApiResponse.ok(service.courseSessions(current.userId(), username, courseId));
  }

  @PostMapping("/progress/{username}/{courseId}/sessions")
  ApiResponse<CreatedSession> add(
      @AuthenticationPrincipal AuthenticatedUser current,
      @PathVariable String username,
      @PathVariable String courseId,
      @RequestBody SessionRequest request) {
    return ApiResponse.ok(service.add(current.userId(), username, courseId, request));
  }

  @PatchMapping("/progress/{username}/{courseId}/sessions/{sessionId}")
  ApiResponse<SessionView> update(
      @AuthenticationPrincipal AuthenticatedUser current,
      @PathVariable String username,
      @PathVariable String courseId,
      @PathVariable String sessionId,
      @RequestBody SessionRequest request) {
    return ApiResponse.ok(service.update(current.userId(), username, courseId, sessionId, request));
  }

  @DeleteMapping("/progress/{username}/{courseId}/sessions/{sessionId}")
  ApiResponse<Void> delete(
      @AuthenticationPrincipal AuthenticatedUser current,
      @PathVariable String username,
      @PathVariable String courseId,
      @PathVariable String sessionId) {
    service.delete(current.userId(), username, courseId, sessionId);
    return ApiResponse.ok();
  }

  @GetMapping("/assignments/teacher/{teacherUsername}/students")
  ApiResponse<ManagedStudents> managed(
      @AuthenticationPrincipal AuthenticatedUser current, @PathVariable String teacherUsername) {
    return ApiResponse.ok(service.managedBy(current.userId(), teacherUsername));
  }
}
