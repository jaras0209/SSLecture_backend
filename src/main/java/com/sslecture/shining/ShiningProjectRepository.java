package com.sslecture.shining;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ShiningProjectRepository extends JpaRepository<ShiningProject, UUID> {

  @EntityGraph(attributePaths = {"student", "checklist"})
  @Query("select p from ShiningProject p where p.student.id = :studentId")
  Optional<ShiningProject> findByStudentId(UUID studentId);

  /** 這些學員的閃耀計畫（含信仰清單），一次查出；講座另外一次查出 */
  @EntityGraph(attributePaths = {"student", "checklist"})
  @Query("select distinct p from ShiningProject p where p.student.id in :studentIds")
  List<ShiningProject> findByStudentIds(Collection<UUID> studentIds);
}
