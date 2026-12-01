package com.sslecture.restriction;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface PageRestrictionRepository extends JpaRepository<PageRestriction, UUID> {

  @Query("select r.pagePath from PageRestriction r where r.userId = :userId order by r.pagePath")
  List<String> findPages(UUID userId);

  @Query("select r from PageRestriction r where r.userId = :userId and r.pagePath = :page")
  Optional<PageRestriction> find(UUID userId, String page);

  /** 每個帳號關閉的頁面：每列為 {帳號, 頁面}（只列啟用中的帳號） */
  @Query(
      """
      select u.username, r.pagePath from PageRestriction r, com.sslecture.user.User u
      where u.id = r.userId and u.active = true order by u.username, r.pagePath
      """)
  List<Object[]> findAllWithUsernames();
}
