package com.sslecture.progress;

import java.time.OffsetDateTime;
import java.util.UUID;

/** 計算進度用的聽課紀錄（不含心得） */
public record SessionRow(
    UUID studentId,
    String courseId,
    String lecturerName,
    OffsetDateTime listenedAt,
    OffsetDateTime createdAt,
    OffsetDateTime updatedAt) {}
