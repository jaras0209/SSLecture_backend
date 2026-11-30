package com.sslecture.user;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ParentChildRepository extends JpaRepository<ParentChild, ParentChild.Key> {

  @Query(
      """
      select u.username from ParentChild pc join User u on u.id = pc.id.studentId
      where pc.id.parentId = :parentId order by u.username
      """)
  List<String> findChildUsernames(UUID parentId);

  @Query("select pc.id.studentId from ParentChild pc where pc.id.parentId = :parentId")
  List<UUID> findChildIds(UUID parentId);

  /** 綁定某學員的家長的帳號 */
  @Query(
      """
      select u.username from ParentChild pc join User u on u.id = pc.id.parentId
      where pc.id.studentId = :studentId and u.active = true order by u.username
      """)
  List<String> findParentUsernames(UUID studentId);
}
