package com.sslecture.booking;

import com.sslecture.auth.jwt.AuthenticatedUser;
import com.sslecture.booking.dto.AddAttendeeRequest;
import com.sslecture.booking.dto.AttendeeList;
import com.sslecture.booking.dto.AttendeeUpdate;
import com.sslecture.booking.dto.AttendeeView;
import com.sslecture.booking.dto.CompleteRequest;
import com.sslecture.booking.dto.CreateSessionRequest;
import com.sslecture.booking.dto.PrepView;
import com.sslecture.booking.dto.SessionView;
import com.sslecture.booking.dto.StatusRequest;
import com.sslecture.common.api.ApiResponse;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 聽課預約（backend_api_spec.md 第 10 節） */
@RestController
@RequestMapping("/bookings/sessions")
class BookingController {

  private final BookingService service;

  BookingController(BookingService service) {
    this.service = service;
  }

  @GetMapping
  ApiResponse<List<SessionView>> list(
      @AuthenticationPrincipal AuthenticatedUser current,
      @RequestParam(required = false) String teacherUsername,
      @RequestParam(required = false) String lecturerUsername,
      @RequestParam(required = false) String church,
      @RequestParam(required = false) String studentUsername,
      @RequestParam(required = false) String status,
      @RequestParam(defaultValue = "false") boolean includeAttendees) {
    return ApiResponse.ok(
        service.list(
            current.userId(),
            new BookingService.Filter(
                teacherUsername,
                lecturerUsername,
                church,
                studentUsername,
                status,
                includeAttendees)));
  }

  @PostMapping
  ApiResponse<SessionView> create(
      @AuthenticationPrincipal AuthenticatedUser current,
      @RequestBody CreateSessionRequest request) {
    return ApiResponse.ok(service.create(current.userId(), request));
  }

  @PatchMapping("/{id}/status")
  ApiResponse<SessionView> status(
      @AuthenticationPrincipal AuthenticatedUser current,
      @PathVariable String id,
      @RequestBody StatusRequest request) {
    return ApiResponse.ok(service.updateStatus(current.userId(), id, request));
  }

  @PatchMapping("/{id}/prep")
  ApiResponse<SessionView> prep(
      @AuthenticationPrincipal AuthenticatedUser current,
      @PathVariable String id,
      @RequestBody PrepView request) {
    return ApiResponse.ok(service.updatePrep(current.userId(), id, request));
  }

  @PostMapping("/{id}/complete")
  ApiResponse<SessionView> complete(
      @AuthenticationPrincipal AuthenticatedUser current,
      @PathVariable String id,
      @RequestBody CompleteRequest request) {
    return ApiResponse.ok(service.complete(current.userId(), id, request));
  }

  @DeleteMapping("/{id}")
  ApiResponse<Void> delete(
      @AuthenticationPrincipal AuthenticatedUser current, @PathVariable String id) {
    service.delete(current.userId(), id);
    return ApiResponse.ok();
  }

  @GetMapping("/{id}/attendees")
  ApiResponse<AttendeeList> attendees(
      @AuthenticationPrincipal AuthenticatedUser current, @PathVariable String id) {
    return ApiResponse.ok(service.attendeesOf(current.userId(), id));
  }

  @PostMapping("/{id}/attendees")
  ApiResponse<AttendeeView> addAttendee(
      @AuthenticationPrincipal AuthenticatedUser current,
      @PathVariable String id,
      @RequestBody AddAttendeeRequest request) {
    return ApiResponse.ok(service.addAttendee(current.userId(), id, request.studentUsername()));
  }

  @PatchMapping("/{id}/attendees/{username}")
  ApiResponse<AttendeeView> updateAttendee(
      @AuthenticationPrincipal AuthenticatedUser current,
      @PathVariable String id,
      @PathVariable String username,
      @RequestBody AttendeeUpdate request) {
    return ApiResponse.ok(service.updateAttendee(current.userId(), id, username, request));
  }
}
