package com.sslecture.progress;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ListenSessionRepository extends JpaRepository<ListenSession, UUID> {

  /** 一位學員的聽課紀錄，新的在前 */
  @Query(
      "select s from ListenSession s where s.student.id = :studentId"
          + " order by s.listenedAt desc, s.createdAt desc")
  List<ListenSession> findByStudent(UUID studentId);

  @Query(
      "select s from ListenSession s where s.student.id = :studentId and s.courseId = :courseId"
          + " order by s.listenedAt desc, s.createdAt desc")
  List<ListenSession> findByStudentAndCourse(UUID studentId, String courseId);

  /** 這些學員的聽課紀錄（含心得），一次查出，新的在前 */
  @Query(
      "select s from ListenSession s where s.student.id in :studentIds"
          + " order by s.listenedAt desc, s.createdAt desc")
  List<ListenSession> findByStudents(Collection<UUID> studentIds);

  /** 這些學員的聽課紀錄，一次查出（不含心得） */
  @Query(
      """
      select new com.sslecture.progress.SessionRow(s.student.id, s.courseId, s.lecturerName,
        s.listenedAt, s.createdAt, s.updatedAt)
      from ListenSession s where s.student.id in :studentIds
      """)
  List<SessionRow> findRows(Collection<UUID> studentIds);
}
