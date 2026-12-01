package com.sslecture.booking.dto;

/** {@code POST /bookings/sessions/:id/attendees} */
public record AddAttendeeRequest(String studentUsername) {}
