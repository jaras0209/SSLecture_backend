package com.sslecture.booking.dto;

import com.sslecture.booking.BookingAttendee;
import java.time.Instant;

/** 一位學員在一場預約的出席與回饋 */
public record AttendeeView(
    String sessionId,
    String studentUsername,
    String attendanceStatus,
    String studentFeedback,
    String teacherFeedback,
    Instant feedbackAt,
    String linkedListenSessionId,
    Instant createdAt,
    Instant updatedAt) {

  public static AttendeeView of(BookingAttendee a) {
    return new AttendeeView(
        a.getId().getSessionId().toString(),
        a.getStudent().getUsername(),
        a.getAttendanceStatus(),
        a.getStudentFeedback() == null ? "" : a.getStudentFeedback(),
        a.getTeacherFeedback() == null ? "" : a.getTeacherFeedback(),
        a.getFeedbackAt() == null ? null : a.getFeedbackAt().toInstant(),
        a.getLinkedListenSessionId() == null ? null : a.getLinkedListenSessionId().toString(),
        a.getCreatedAt().toInstant(),
        a.getUpdatedAt().toInstant());
  }
}
