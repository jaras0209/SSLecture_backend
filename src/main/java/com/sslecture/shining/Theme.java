package com.sslecture.shining;

import com.sslecture.church.Church;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 教會的專題講座主題（database_schema.md 2.11）。刪除是停用 */
@Entity
@Table(name = "themes")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Theme {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Setter(AccessLevel.NONE)
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "church_id", nullable = false, updatable = false)
  private Church church;

  /** character、coming_of_age */
  @Setter(AccessLevel.NONE)
  @Column(nullable = false, updatable = false, length = 20)
  private String type;

  @Column(nullable = false, length = 50)
  private String name;

  @Column(name = "sort_order", nullable = false)
  private int sortOrder;

  @Column(name = "is_active", nullable = false)
  private boolean active = true;

  @Column(name = "created_at", nullable = false, updatable = false, insertable = false)
  private OffsetDateTime createdAt;

  public Theme(Church church, String type, String name, int sortOrder) {
    this.church = church;
    this.type = type;
    this.name = name;
    this.sortOrder = sortOrder;
  }
}
