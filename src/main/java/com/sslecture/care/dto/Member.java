package com.sslecture.care.dto;

import com.sslecture.user.Gender;
import com.sslecture.user.LoginMethod;
import com.sslecture.user.Role;
import java.time.Instant;
import java.util.List;

/**
 * 依可見範圍看得到的帳號（{@code GET /users}）。不含信箱：只有管理員（{@code GET /admin/users}）看得到。
 *
 * @param lastActiveAt 最近一次使用網站的時間；勾選「記住我」時可以比 {@code lastLoginAt} 晚很多
 */
public record Member(
    String username,
    Role role,
    String church,
    String displayName,
    String realName,
    Gender gender,
    String avatarUrl,
    LoginMethod loginMethod,
    List<String> childUsernames,
    Instant lastLoginAt,
    Instant lastActiveAt) {}
