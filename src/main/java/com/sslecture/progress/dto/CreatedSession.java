package com.sslecture.progress.dto;

import java.time.Instant;

/** {@code POST /progress/:username/:courseId/sessions} */
public record CreatedSession(
    String id,
    String lecturer,
    String listenedAt,
    String notes,
    Instant createdAt,
    boolean courseCompleted) {

  public static CreatedSession of(SessionView s) {
    return new CreatedSession(s.id(), s.lecturer(), s.listenedAt(), s.notes(), s.createdAt(), true);
  }
}
