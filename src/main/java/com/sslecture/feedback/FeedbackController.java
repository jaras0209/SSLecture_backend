package com.sslecture.feedback;

import com.sslecture.auth.jwt.AuthenticatedUser;
import com.sslecture.common.api.ApiResponse;
import com.sslecture.feedback.dto.FeedbackRequest;
import com.sslecture.feedback.dto.FeedbackView;
import com.sslecture.feedback.dto.SeenView;
import com.sslecture.feedback.dto.StudentFeedback;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 心得回覆與新回覆提醒（backend_api_spec.md 第 4 節） */
@RestController
class FeedbackController {

  private final FeedbackService service;

  FeedbackController(FeedbackService service) {
    this.service = service;
  }

  @GetMapping("/feedback")
  ApiResponse<Map<String, Map<String, List<FeedbackView>>>> overview(
      @AuthenticationPrincipal AuthenticatedUser current,
      @RequestParam(required = false) String church) {
    return ApiResponse.ok(service.overview(current.userId(), church));
  }

  @GetMapping("/progress/{username}/feedback")
  ApiResponse<StudentFeedback> ofStudent(
      @AuthenticationPrincipal AuthenticatedUser current, @PathVariable String username) {
    return ApiResponse.ok(service.ofStudent(current.userId(), username));
  }

  @GetMapping("/progress/{username}/feedback/unread")
  ApiResponse<Map<String, Long>> unread(
      @AuthenticationPrincipal AuthenticatedUser current, @PathVariable String username) {
    return ApiResponse.ok(service.unread(current.userId(), username));
  }

  @GetMapping("/progress/{username}/{courseId}/feedback")
  ApiResponse<List<FeedbackView>> ofCourse(
      @AuthenticationPrincipal AuthenticatedUser current,
      @PathVariable String username,
      @PathVariable String courseId) {
    return ApiResponse.ok(service.ofCourse(current.userId(), username, courseId));
  }

  @PostMapping("/progress/{username}/{courseId}/feedback")
  ApiResponse<FeedbackView> reply(
      @AuthenticationPrincipal AuthenticatedUser current,
      @PathVariable String username,
      @PathVariable String courseId,
      @RequestBody FeedbackRequest request) {
    return ApiResponse.ok(service.reply(current.userId(), username, courseId, request.message()));
  }

  @PostMapping("/progress/{username}/{courseId}/feedback/seen")
  ApiResponse<SeenView> seen(
      @AuthenticationPrincipal AuthenticatedUser current,
      @PathVariable String username,
      @PathVariable String courseId) {
    return ApiResponse.ok(service.seen(current.userId(), username, courseId));
  }
}
