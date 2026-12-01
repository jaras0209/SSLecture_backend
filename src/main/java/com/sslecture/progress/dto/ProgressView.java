package com.sslecture.progress.dto;

import java.util.List;

/** 一位學員的進度總覽：有聽課紀錄的課程 */
public record ProgressView(
    String username, int completedCount, long totalCourses, List<RecordView> records) {}
