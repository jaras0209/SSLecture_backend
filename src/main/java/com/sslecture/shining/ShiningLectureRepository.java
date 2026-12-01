package com.sslecture.shining;

import com.sslecture.church.Church;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ShiningLectureRepository extends JpaRepository<ShiningLecture, UUID> {

  @Query("select l from ShiningLecture l where l.project.id in :projectIds order by l.createdAt")
  List<ShiningLecture> findByProjects(Collection<UUID> projectIds);

  /** 這間教會的學員登記在這個主題下的講座 */
  @Query(
      """
      select l from ShiningLecture l
      where l.type = :type and l.themeName = :name and l.project.student.church = :church
      """)
  List<ShiningLecture> findByTheme(Church church, String type, String name);

  /** 這間教會有幾位學員登記過這個主題 */
  @Query(
      """
      select count(distinct l.project.id) from ShiningLecture l
      where l.type = :type and l.themeName = :name and l.project.student.church = :church
      """)
  long countStudentsWith(Church church, String type, String name);
}
