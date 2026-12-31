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

  /** 這些學員最近一次出席的課的時間：{@code [學員 id, 時間]}，沒有出席過的不列出 */
  @Query(
      """
      select a.id.studentId, max(s.confirmedAt) from BookingAttendee a, BookingSession s
      where s.id = a.id.sessionId and a.id.studentId in :studentIds
        and a.attendanceStatus = 'attended' and s.status <> 'cancelled'
        and s.confirmedAt is not null
      group by a.id.studentId
      """)
  List<Object[]> findLastAttended(Collection<UUID> studentIds);

  @Modifying
  @Query("delete from BookingAttendee a where a.id.sessionId = :sessionId")
  int deleteBySession(UUID sessionId);
}
