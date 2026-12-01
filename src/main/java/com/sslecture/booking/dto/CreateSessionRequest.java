package com.sslecture.booking.dto;

import java.util.List;

/** {@code POST /bookings/sessions} */
public record CreateSessionRequest(
    String courseId,
    String courseTitle,
    String lecturerId,
    String lecturerName,
    String lecturerTitle,
    String proposedAt,
    Integer durationMinutes,
    PrepView prep,
    List<String> studentUsernames,
    String church) {}
