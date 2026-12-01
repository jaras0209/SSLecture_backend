package com.sslecture.lecturer;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface LecturerRepository extends JpaRepository<Lecturer, UUID> {

  /** 啟用中的講師（含教會、連結的帳號、授課課程），依名稱排序 */
  @EntityGraph(attributePaths = {"church", "linkedUser", "courseIds"})
  @Query("select l from Lecturer l where l.active = true order by l.name, l.title")
  List<Lecturer> findAllActive();

  @EntityGraph(attributePaths = {"church", "linkedUser", "courseIds"})
  @Query("select l from Lecturer l where l.id = :id and l.active = true")
  Optional<Lecturer> findActive(UUID id);

  /** 同一教會、同名同稱謂的啟用中講師（church 為 null 時比對沒有教會的） */
  @Query(
      """
      select count(l) > 0 from Lecturer l where l.active = true and l.name = :name
      and l.title = :title and l.church.id = :churchId and (:except is null or l.id <> :except)
      """)
  boolean existsInChurch(String name, String title, UUID churchId, UUID except);

  /** 連結到這個帳號的講師的 id（停用的也算：預約記的是當時的講師） */
  @Query("select l.id from Lecturer l where l.linkedUser.id = :userId")
  List<UUID> findIdsLinkedTo(UUID userId);

  /** 已連結這個帳號的另一筆啟用中講師 */
  @EntityGraph(attributePaths = "linkedUser")
  @Query(
      """
      select l from Lecturer l where l.active = true and l.linkedUser.id = :userId
      and (:except is null or l.id <> :except)
      """)
  Optional<Lecturer> findLinkedTo(UUID userId, UUID except);
}
