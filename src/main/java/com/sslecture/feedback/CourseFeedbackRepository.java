package com.sslecture.feedback;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CourseFeedbackRepository extends JpaRepository<CourseFeedback, UUID> {

  /** 這些學員的回覆（含回覆者），依時間由舊到新，一次查出 */
  @EntityGraph(attributePaths = {"student", "author"})
  @Query(
      "select f from CourseFeedback f where f.student.id in :studentIds"
          + " order by f.createdAt, f.id")
  List<CourseFeedback> findByStudents(Collection<UUID> studentIds);

  @EntityGraph(attributePaths = {"student", "author"})
  @Query(
      "select f from CourseFeedback f where f.student.id = :studentId and f.courseId = :courseId"
          + " order by f.createdAt, f.id")
  List<CourseFeedback> findByStudentAndCourse(UUID studentId, String courseId);

  /** 這門課最新一則回覆的時間 */
  @Query(
      "select max(f.createdAt) from CourseFeedback f"
          + " where f.student.id = :studentId and f.courseId = :courseId")
  OffsetDateTime latest(UUID studentId, String courseId);
}
