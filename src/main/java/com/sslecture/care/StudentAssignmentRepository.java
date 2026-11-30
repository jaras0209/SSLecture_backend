package com.sslecture.care;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface StudentAssignmentRepository extends JpaRepository<StudentAssignment, UUID> {

  @EntityGraph(attributePaths = {"student", "teacher", "pastor"})
  @Query("select a from StudentAssignment a where a.student.id = :studentId")
  Optional<StudentAssignment> findByStudentId(UUID studentId);

  /** 修改配對前鎖住這位學員的那一列，直到交易結束：同時設定教師與牧者時不會互相蓋掉。 先以 {@link #createIfMissing} 確保有這一列。 */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select a from StudentAssignment a where a.student.id = :studentId")
  Optional<StudentAssignment> findForUpdate(UUID studentId);

  /** 還沒有配對時建立空的一列；已有（包括同時建立的）則不變 */
  @Modifying
  @Query(
      value =
          "INSERT IGNORE INTO student_assignments (student_id) VALUES (:#{#studentId.toString()})",
      nativeQuery = true)
  void createIfMissing(UUID studentId);

  /** 這位教師輔導的學員的配對（含學員與學員的教會） */
  @EntityGraph(attributePaths = {"student", "student.church"})
  @Query("select a from StudentAssignment a where a.teacher.id = :teacherId")
  List<StudentAssignment> findByTeacherId(UUID teacherId);

  @EntityGraph(attributePaths = {"student", "teacher", "pastor"})
  @Query("select a from StudentAssignment a where a.student.id in :studentIds")
  List<StudentAssignment> findByStudentIds(Collection<UUID> studentIds);
}
