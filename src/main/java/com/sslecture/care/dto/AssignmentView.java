package com.sslecture.care.dto;

/** 一位學員的關懷配對：輔導教師、分區牧者的帳號，沒有時為 null。 */
public record AssignmentView(String studentUsername, String teacher, String pastor) {}
