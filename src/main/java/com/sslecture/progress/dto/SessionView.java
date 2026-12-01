package com.sslecture.progress.dto;

import com.sslecture.common.time.WallClockTime;
import com.sslecture.progress.ListenSession;
import java.time.Instant;

/** 一次聽課；{@code listenedAt} 為台灣時間 {@code YYYY-MM-DDTHH:mm} */
public record SessionView(
    String id,
    String lecturer,
    String listenedAt,
    String notes,
    Instant createdAt,
    Instant updatedAt) {

  public static SessionView of(ListenSession s) {
    return new SessionView(
        s.getId().toString(),
        s.getLecturerName(),
        WallClockTime.format(s.getListenedAt()),
        s.getNotes() == null ? "" : s.getNotes(),
        s.getCreatedAt().toInstant(),
        s.getUpdatedAt() == null ? null : s.getUpdatedAt().toInstant());
  }
}
