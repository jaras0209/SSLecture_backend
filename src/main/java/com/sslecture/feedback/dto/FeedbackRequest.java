package com.sslecture.feedback.dto;

/** {@code POST /progress/:username/:courseId/feedback} */
public record FeedbackRequest(String message) {}
