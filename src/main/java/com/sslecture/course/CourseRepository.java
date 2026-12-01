package com.sslecture.course;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CourseRepository extends JpaRepository<Course, String> {

  /** 啟用中的課程，依排列順序 */
  @Query("select c from Course c where c.active = true order by c.sortOrder, c.id")
  List<Course> findAllActive();

  @Query("select count(c) from Course c where c.active = true")
  long countActive();
}
