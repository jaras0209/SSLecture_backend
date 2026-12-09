package com.sslecture.care.dto;

import java.time.Instant;

/**
 * 最近新綁定的一位家長與孩子（{@code GET /parent-bindings/recent}）：讓輔導教師與牧者確認是不是本人的家長。
 *
 * @param parentName 家長的顯示名稱（沒有時為帳號）
 */
public record RecentBinding(
    String parentUsername, String parentName, String studentUsername, Instant boundAt) {}
