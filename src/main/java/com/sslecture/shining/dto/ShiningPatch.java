package com.sslecture.shining.dto;

import java.util.Map;

/** {@code PATCH /shining/:username}：只傳要改的欄位。清單只傳要改的項目；講座以主題名稱為鍵，值為 null 時刪除那筆登記 */
public record ShiningPatch(
    String name,
    String birthday,
    String church,
    String schoolGrade,
    Map<String, Boolean> faithPhase1,
    Map<String, Boolean> faithPhase2,
    Map<String, Boolean> advancedChallenges,
    String customChallenge,
    Map<String, LectureEntry> characterLectures,
    Map<String, LectureEntry> comingOfAgeTopics) {}
