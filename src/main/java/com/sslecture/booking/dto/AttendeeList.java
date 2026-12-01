package com.sslecture.booking.dto;

import java.util.List;

/** {@code GET /bookings/sessions/:id/attendees}：看得到的學員，與看不到的人數 */
public record AttendeeList(List<AttendeeView> attendees, int hiddenAttendeeCount) {}
