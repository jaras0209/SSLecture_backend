package com.sslecture.shining;

import com.sslecture.church.Church;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ThemeRepository extends JpaRepository<Theme, UUID> {

  @EntityGraph(attributePaths = "church")
  @Query(
      "select t from Theme t where t.active = true order by t.church.name, t.type, t.sortOrder,"
          + " t.createdAt")
  List<Theme> findAllActive();

  /** 同一教會、同一類型、同名的主題（包括停用的：唯一限制也包括它們） */
  @Query("select t from Theme t where t.church = :church and t.type = :type and t.name = :name")
  Optional<Theme> findByName(Church church, String type, String name);

  @Query(
      "select coalesce(max(t.sortOrder), 0) from Theme t where t.church = :church and t.type ="
          + " :type")
  int maxSortOrder(Church church, String type);
}
