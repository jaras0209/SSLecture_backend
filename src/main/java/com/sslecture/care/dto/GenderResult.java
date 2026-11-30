package com.sslecture.care.dto;

import com.sslecture.user.Gender;

/** 設定性別的結果。{@code mentorMismatch}：改變後有輔導教師看不到他輔導的學員，前端提示牧者重新指派。 */
public record GenderResult(String username, Gender gender, boolean mentorMismatch) {}
