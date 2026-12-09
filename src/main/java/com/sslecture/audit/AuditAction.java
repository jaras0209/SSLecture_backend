package com.sslecture.audit;

import com.sslecture.common.jpa.CodedEnum;
import com.sslecture.common.jpa.CodedEnumConverter;
import jakarta.persistence.Converter;

/** 會留下紀錄的管理操作（database_schema.md 2.23）。 */
public enum AuditAction implements CodedEnum {
  /** 管理員建立帳號；detail：role、church */
  USER_CREATE("user_create"),
  /** 管理員修改帳號；detail：改了什麼（role、church、gender、displayName 為 [原本, 之後]，password 為 true） */
  USER_UPDATE("user_update"),
  /** 管理員停用帳號；detail：role */
  USER_DELETE("user_delete"),
  /** 產生邀請碼；detail：code、role、church */
  INVITE_CREATE("invite_create"),
  /** 作廢邀請碼；detail：code */
  INVITE_REVOKE("invite_revoke"),
  /** 關閉或開放某帳號的頁面；detail：page、restricted */
  PAGE_RESTRICTION("page_restriction"),
  /** 牧者或管理員綁定家長與孩子；target 為家長，detail：student */
  PARENT_BIND("parent_bind"),
  /** 牧者或管理員解除綁定；target 為家長，detail：student */
  PARENT_UNBIND("parent_unbind");

  private final String code;

  AuditAction(String code) {
    this.code = code;
  }

  @Override
  public String code() {
    return code;
  }

  /** 依 API 的代碼找出操作；不認得時回 null */
  public static AuditAction fromCode(String code) {
    for (AuditAction a : values()) {
      if (a.code.equals(code)) {
        return a;
      }
    }
    return null;
  }

  @Converter(autoApply = true)
  public static class DbConverter extends CodedEnumConverter<AuditAction> {
    public DbConverter() {
      super(AuditAction.class);
    }
  }
}
