package com.sslecture.booking;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface BookingAttendeeRepository
    extends JpaRepository<BookingAttendee, BookingAttendee.Key> {

  /** 這些場次的學員（含學員帳號），一次查出 */
  @EntityGraph(attributePaths = {"student", "student.church"})
  @Query(
      "select a from BookingAttendee a where a.id.sessionId in :sessionIds"
          + " order by a.createdAt, a.student.username")
  List<BookingAttendee> findBySessions(Collection<UUID> sessionIds);

  @Query("select a.id.sessionId from BookingAttendee a where a.id.studentId in :studentIds")
  List<UUID> findSessionIdsOf(Collection<UUID> studentIds);

  @Modifying
  @Query("delete from BookingAttendee a where a.id.sessionId = :sessionId")
  int deleteBySession(UUID sessionId);
}
