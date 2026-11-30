package com.sslecture.care.dto;

/** {@code PUT /users/:username/gender}：{@code male}、{@code female}，或 null 表示清除。 */
public record GenderRequest(String gender) {}
