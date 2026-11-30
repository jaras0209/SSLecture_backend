package com.sslecture.care;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface StudentAssignmentRepository extends JpaRepository<StudentAssignment, UUID> {

  @EntityGraph(attributePaths = {"student", "teacher", "pastor"})
  @Query("select a from StudentAssignment a where a.student.id = :studentId")
  Optional<StudentAssignment> findByStudentId(UUID studentId);

  @EntityGraph(attributePaths = {"student", "teacher", "pastor"})
  @Query("select a from StudentAssignment a where a.student.id in :studentIds")
  List<StudentAssignment> findByStudentIds(Collection<UUID> studentIds);
}
