package com.sslecture.auth.dto;

import com.sslecture.user.Role;
import java.time.Instant;
import java.util.List;

/**
 * {@code POST /auth/invite-codes/preview}：註冊前確認邀請碼，顯示會得到的角色與教會。家長的邀請碼另附該教會的學員，
 * 讓家長註冊時選擇要綁定的孩子（只有拿到邀請碼的人看得到，且與註冊共用嘗試次數限制）。
 */
public record InvitePreview(Role role, String church, Instant expiresAt, List<Child> students) {

  /** 可綁定的學員：帳號與暱稱 */
  public record Child(String username, String displayName) {}
}
