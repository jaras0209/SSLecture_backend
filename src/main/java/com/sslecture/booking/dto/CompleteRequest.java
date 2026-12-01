package com.sslecture.booking.dto;

import java.util.Map;

/** {@code POST /bookings/sessions/:id/complete}：整體備註，與每位學員的出席與回饋（一次完成） */
public record CompleteRequest(String teacherSessionNotes, Map<String, AttendeeUpdate> attendees) {}
