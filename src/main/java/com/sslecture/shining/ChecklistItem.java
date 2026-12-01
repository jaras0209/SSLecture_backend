package com.sslecture.shining;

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

/** 閃耀計畫信仰清單的一項（database_schema.md 2.9） */
@Entity
@Table(name = "shining_faith_checklists")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChecklistItem {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Setter(AccessLevel.NONE)
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "shining_project_id", nullable = false, updatable = false)
  private ShiningProject project;

  /** faith_phase1、faith_phase2、advanced_challenges */
  @Setter(AccessLevel.NONE)
  @Column(nullable = false, updatable = false, length = 30)
  private String category;

  @Setter(AccessLevel.NONE)
  @Column(name = "item_key", nullable = false, updatable = false, length = 50)
  private String itemKey;

  @Column(name = "is_checked", nullable = false)
  private boolean checked;

  @Column(name = "updated_at", nullable = false)
  private OffsetDateTime updatedAt;

  public ChecklistItem(ShiningProject project, String category, String itemKey) {
    this.project = project;
    this.category = category;
    this.itemKey = itemKey;
  }
}
