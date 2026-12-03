package com.sslecture.auth.dto;

import com.sslecture.user.Role;
import java.time.Instant;

/**
 * {@code POST /auth/invite-codes/preview}：註冊前確認邀請碼，顯示會得到的角色與教會。不列出教會的學員：家長註冊時自己填寫孩子的帳號 （{@code
 * RegisterRequest.childUsernames}）。
 */
public record InvitePreview(Role role, String church, Instant expiresAt) {}
