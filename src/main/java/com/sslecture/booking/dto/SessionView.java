package com.sslecture.booking.dto;

import com.sslecture.booking.BookingSession;
import com.sslecture.common.time.WallClockTime;
import java.time.Instant;
import java.util.List;

/**
 * 一場預約；時間為台灣時間 {@code YYYY-MM-DDTHH:mm}。{@code attendees} 只在要求時附上，只列檢視者看得到的學員， 看不到的人數在 {@code
 * hiddenAttendeeCount}（不含姓名）。
 */
public record SessionView(
    String id,
    String courseId,
    String courseTitle,
    String lecturerId,
    String lecturerName,
    String lecturerTitle,
    String teacherUsername,
    String proposedAt,
    String confirmedAt,
    Integer durationMinutes,
    String status,
    String cancelReason,
    PrepView prep,
    String teacherSessionNotes,
    String church,
    boolean isGroupSession,
    Instant createdAt,
    Instant updatedAt,
    List<AttendeeView> attendees,
    Integer hiddenAttendeeCount) {

  public static SessionView of(BookingSession s, List<AttendeeView> attendees, Integer hidden) {
    return new SessionView(
        s.getId().toString(),
        s.getCourseId(),
        s.getCourseTitle(),
        s.getLecturerId() == null ? null : s.getLecturerId().toString(),
        s.getLecturerName(),
        s.getLecturerTitle(),
        s.getTeacher().getUsername(),
        WallClockTime.format(s.getProposedAt()),
        s.getConfirmedAt() == null ? null : WallClockTime.format(s.getConfirmedAt()),
        s.getDurationMinutes() == null ? null : s.getDurationMinutes().intValue(),
        s.getStatus(),
        s.getCancelReason(),
        new PrepView(
            List.copyOf(s.getPrepScriptures()),
            s.getPrepReadingNotes() == null ? "" : s.getPrepReadingNotes(),
            s.getPrepMaterials() == null ? "" : s.getPrepMaterials()),
        s.getTeacherSessionNotes() == null ? "" : s.getTeacherSessionNotes(),
        s.getChurch() == null ? null : s.getChurch().getName(),
        s.isGroupSession(),
        s.getCreatedAt().toInstant(),
        s.getUpdatedAt().toInstant(),
        attendees,
        hidden);
  }
}
