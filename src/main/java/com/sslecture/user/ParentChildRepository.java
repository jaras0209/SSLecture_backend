package com.sslecture.user;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ParentChildRepository extends JpaRepository<ParentChild, ParentChild.Key> {

  @Query(
      """
      select u.username from ParentChild pc join User u on u.id = pc.id.studentId
      where pc.id.parentId = :parentId order by u.username
      """)
  List<String> findChildUsernames(UUID parentId);

  /** 綁定；已綁定（包括同時綁定的）則不變 */
  @Modifying
  @Query(
      value =
          "INSERT IGNORE INTO parent_children (parent_id, student_id)"
              + " VALUES (:#{#parentId.toString()}, :#{#studentId.toString()})",
      nativeQuery = true)
  void bind(UUID parentId, UUID studentId);

  /** 這些家長綁定的孩子，一次查出：每列為 {家長 id, 孩子的帳號}，依孩子的帳號排序 */
  @Query(
      """
      select pc.id.parentId, u.username from ParentChild pc join User u on u.id = pc.id.studentId
      where pc.id.parentId in :parentIds order by u.username
      """)
  List<Object[]> findChildUsernamesOf(java.util.Collection<UUID> parentIds);

  /** {@code since} 之後建立的綁定：每列為 {家長, 孩子, 綁定時間}，新的在前；只含啟用中的帳號 */
  @Query(
      """
      select p, s, pc.boundAt from ParentChild pc
        join User p on p.id = pc.id.parentId
        join User s on s.id = pc.id.studentId
      where pc.boundAt > :since and p.active = true and s.active = true
      order by pc.boundAt desc
      """)
  List<Object[]> findBoundSince(java.time.OffsetDateTime since);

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
