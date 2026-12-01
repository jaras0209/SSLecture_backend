package com.sslecture.progress.dto;

import java.time.Instant;
import java.util.List;

/** 一門課的進度。{@code sessions} 只在要求時（{@code includeSessions=true}）附上，新的在前。 */
public record RecordView(
    String courseId,
    boolean completed,
    int sessionCount,
    Instant lastUpdated,
    String latestLecturer,
    List<SessionView> sessions) {}
