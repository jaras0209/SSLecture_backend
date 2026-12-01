package com.sslecture.feedback.dto;

import java.time.Instant;

/** {@code POST .../feedback/seen}：已讀到的最新一則回覆的時間（沒有回覆時為 null） */
public record SeenView(String courseId, Instant seenUpTo) {}
