package com.sslecture.care;

import com.sslecture.auth.jwt.AuthenticatedUser;
import com.sslecture.care.dto.AssignmentRequest;
import com.sslecture.care.dto.AssignmentView;
import com.sslecture.care.dto.ChildrenView;
import com.sslecture.care.dto.GenderRequest;
import com.sslecture.care.dto.GenderResult;
import com.sslecture.care.dto.Member;
import com.sslecture.care.dto.ParentsView;
import com.sslecture.common.api.ApiResponse;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 關懷配對、家長綁定、性別，以及依可見範圍的帳號（backend_api_spec.md 第 6 節）。 */
@RestController
class CareController {

  private final CareService care;

  CareController(CareService care) {
    this.care = care;
  }

  @GetMapping("/users")
  ApiResponse<List<Member>> members(
      @AuthenticationPrincipal AuthenticatedUser current,
      @RequestParam(required = false) String church) {
    return ApiResponse.ok(care.members(current.userId(), church));
  }

  @PutMapping("/users/{username}/gender")
  ApiResponse<GenderResult> setGender(
      @AuthenticationPrincipal AuthenticatedUser current,
      @PathVariable String username,
      @RequestBody GenderRequest request) {
    return ApiResponse.ok(care.setGender(current.userId(), username, request.gender()));
  }

  @GetMapping("/assignments")
  ApiResponse<List<AssignmentView>> assignments(
      @AuthenticationPrincipal AuthenticatedUser current,
      @RequestParam(required = false) String church) {
    return ApiResponse.ok(care.assignments(current.userId(), church));
  }

  @GetMapping("/assignments/{studentUsername}")
  ApiResponse<AssignmentView> assignment(
      @AuthenticationPrincipal AuthenticatedUser current, @PathVariable String studentUsername) {
    return ApiResponse.ok(care.assignment(current.userId(), studentUsername));
  }

  @PutMapping("/assignments/{studentUsername}")
  ApiResponse<AssignmentView> assign(
      @AuthenticationPrincipal AuthenticatedUser current,
      @PathVariable String studentUsername,
      @RequestBody AssignmentRequest request) {
    return ApiResponse.ok(care.assign(current.userId(), studentUsername, request));
  }

  @DeleteMapping("/assignments/{studentUsername}/{role}")
  ApiResponse<Void> unassign(
      @AuthenticationPrincipal AuthenticatedUser current,
      @PathVariable String studentUsername,
      @PathVariable String role) {
    care.unassign(current.userId(), studentUsername, role);
    return ApiResponse.ok();
  }

  @GetMapping("/parents/{parentUsername}/children")
  ApiResponse<ChildrenView> children(
      @AuthenticationPrincipal AuthenticatedUser current, @PathVariable String parentUsername) {
    return ApiResponse.ok(care.children(current.userId(), parentUsername));
  }

  @PutMapping("/parents/{parentUsername}/children/{studentUsername}")
  ApiResponse<ChildrenView> bind(
      @AuthenticationPrincipal AuthenticatedUser current,
      @PathVariable String parentUsername,
      @PathVariable String studentUsername) {
    return ApiResponse.ok(care.bind(current.userId(), parentUsername, studentUsername));
  }

  @DeleteMapping("/parents/{parentUsername}/children/{studentUsername}")
  ApiResponse<ChildrenView> unbind(
      @AuthenticationPrincipal AuthenticatedUser current,
      @PathVariable String parentUsername,
      @PathVariable String studentUsername) {
    return ApiResponse.ok(care.unbind(current.userId(), parentUsername, studentUsername));
  }

  /** 最近新綁定的家長（輔導教師、牧者、管理員確認是不是本人的家長） */
  @GetMapping("/parent-bindings/recent")
  ApiResponse<java.util.List<com.sslecture.care.dto.RecentBinding>> recentBindings(
      @AuthenticationPrincipal AuthenticatedUser current) {
    return ApiResponse.ok(care.recentBindings(current.userId()));
  }

  @GetMapping("/students/{studentUsername}/parents")
  ApiResponse<ParentsView> parents(
      @AuthenticationPrincipal AuthenticatedUser current, @PathVariable String studentUsername) {
    return ApiResponse.ok(care.parents(current.userId(), studentUsername));
  }
}
