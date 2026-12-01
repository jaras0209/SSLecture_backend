package com.sslecture.lecturer;

import com.sslecture.auth.jwt.AuthenticatedUser;
import com.sslecture.common.api.ApiResponse;
import com.sslecture.common.api.BusinessException;
import com.sslecture.common.api.ErrorCode;
import com.sslecture.lecturer.dto.LecturerList;
import com.sslecture.lecturer.dto.LecturerRequest;
import com.sslecture.lecturer.dto.LecturerView;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 講師（backend_api_spec.md 第 5 節） */
@RestController
@RequestMapping("/lecturers")
class LecturerController {

  private final LecturerService service;

  LecturerController(LecturerService service) {
    this.service = service;
  }

  @GetMapping
  ApiResponse<LecturerList> list(
      @RequestParam(required = false) String church,
      @RequestParam(required = false) String courseId) {
    return ApiResponse.ok(new LecturerList(service.list(church, courseId)));
  }

  @PostMapping
  ApiResponse<LecturerView> create(
      @AuthenticationPrincipal AuthenticatedUser current, @RequestBody LecturerRequest request) {
    return ApiResponse.ok(service.create(current.userId(), request));
  }

  @PutMapping("/{id}")
  ApiResponse<LecturerView> update(
      @AuthenticationPrincipal AuthenticatedUser current,
      @PathVariable String id,
      @RequestBody LecturerRequest request) {
    return ApiResponse.ok(service.update(current.userId(), uuid(id), request));
  }

  @DeleteMapping("/{id}")
  ApiResponse<Void> delete(
      @AuthenticationPrincipal AuthenticatedUser current, @PathVariable String id) {
    service.delete(current.userId(), uuid(id));
    return ApiResponse.ok();
  }

  /** 不是 UUID 的 id 不會是任何講師 */
  private static UUID uuid(String id) {
    try {
      return UUID.fromString(id);
    } catch (IllegalArgumentException ex) {
      throw new BusinessException(ErrorCode.LECTURER_NOT_FOUND);
    }
  }
}
