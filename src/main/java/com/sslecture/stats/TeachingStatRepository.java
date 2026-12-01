package com.sslecture.stats;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface TeachingStatRepository extends JpaRepository<TeachingStat, UUID> {

  @EntityGraph(attributePaths = {"teacher", "teacher.church"})
  @Query(
      "select s from TeachingStat s where (:year is null or s.year = :year)"
          + " order by s.year desc, s.teacher.username")
  List<TeachingStat> findByYear(Short year);

  @Query("select s from TeachingStat s where s.teacher.id = :teacherId and s.year = :year")
  Optional<TeachingStat> find(UUID teacherId, short year);
}
