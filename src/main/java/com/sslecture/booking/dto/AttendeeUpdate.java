package com.sslecture.booking.dto;

/** 更新一位學員的出席與回饋；只傳要改的欄位 */
public record AttendeeUpdate(
    String attendanceStatus,
    String teacherFeedback,
    String studentFeedback,
    String linkedListenSessionId) {}
