package com.sslecture.progress.dto;

import java.util.List;

/** {@code GET /progress/:username/:courseId/sessions} */
public record CourseSessions(String courseId, boolean completed, List<SessionView> sessions) {}
