package com.sslecture.booking;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface BookingSessionRepository extends JpaRepository<BookingSession, UUID> {

  /** 全部場次（含教師與教會），新的在前；可見範圍由服務過濾 */
  @EntityGraph(attributePaths = {"teacher", "church"})
  @Query("select s from BookingSession s order by s.proposedAt desc, s.createdAt desc")
  List<BookingSession> findAllNewestFirst();
}
