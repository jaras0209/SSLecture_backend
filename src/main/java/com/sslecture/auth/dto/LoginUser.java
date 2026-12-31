package com.sslecture.auth.dto;

import com.sslecture.user.Role;
import java.time.Instant;
import java.util.UUID;

/**
 * 登入回應裡的使用者摘要。
 *
 * @param previousLoginAt 這一次之前最後一次登入的時間（第一次登入時沒有），讓本人看出帳號有沒有被別人用過
 */
public record LoginUser(
    UUID id,
    String username,
    Role role,
    String church,
    String email,
    String avatarUrl,
    boolean mustChangePassword,
    Instant previousLoginAt) {}
