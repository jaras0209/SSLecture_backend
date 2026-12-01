package com.sslecture.booking.dto;

/** {@code PATCH /bookings/sessions/:id/status}：確認時間（confirmed）或取消（cancelled） */
public record StatusRequest(String status, String confirmedAt, String cancelReason) {}
