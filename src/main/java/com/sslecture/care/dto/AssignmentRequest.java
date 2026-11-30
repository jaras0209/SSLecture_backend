package com.sslecture.care.dto;

/** {@code PUT /assignments/:studentUsername}：欄位均選填，沒有送的不改；移除用 DELETE。 */
public record AssignmentRequest(String teacher, String pastor) {}
