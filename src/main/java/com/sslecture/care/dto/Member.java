package com.sslecture.care.dto;

import com.sslecture.user.Gender;
import com.sslecture.user.LoginMethod;
import com.sslecture.user.Role;
import java.time.Instant;
import java.util.List;

/**
 * 依可見範圍看得到的帳號（{@code GET /users}）。不含信箱：只有管理員（{@code GET /admin/users}）看得到。
 *
 * @param createdAt 註冊時間：還沒開始聽課的學員從這時起算多久沒有動靜
 * @param lastAttendedAt 學員最近一次出席的預約課程的時間；教師只看得到自己安排的預約，所以由這裡提供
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
    Instant createdAt,
    Instant lastAttendedAt,
    Instant lastLoginAt,
    Instant lastActiveAt) {}
