package com.sslecture.feedback.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** 一位學員各課程的回覆（由舊到新）與學員已讀到的時間（{@code GET /progress/:username/feedback}）。 有新回覆的課程由前端比較兩者算出。 */
public record StudentFeedback(
    String username, Map<String, List<FeedbackView>> courses, Map<String, Instant> seenUpTo) {}
