package com.sslecture.care.dto;

import com.sslecture.user.Gender;
import com.sslecture.user.LoginMethod;
import com.sslecture.user.Role;
import java.time.Instant;
import java.util.List;

/** 依可見範圍看得到的帳號（{@code GET /users}）。不含信箱：只有管理員（{@code GET /admin/users}）看得到。 */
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
    Instant lastLoginAt) {}
