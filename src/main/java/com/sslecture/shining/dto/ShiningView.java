package com.sslecture.shining.dto;

import java.time.Instant;
import java.util.Map;

/** {@code GET /shining/:username}：沒有資料的學員回傳空白的計畫 */
public record ShiningView(
    String username,
    String name,
    String birthday,
    String church,
    String schoolGrade,
    Map<String, Boolean> faithPhase1,
    Map<String, Boolean> faithPhase2,
    Map<String, Boolean> advancedChallenges,
    String customChallenge,
    Map<String, LectureEntry> characterLectures,
    Map<String, LectureEntry> comingOfAgeTopics,
    Instant updatedAt) {}
