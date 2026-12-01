package com.sslecture.shining.dto;

/** 登記的專題講座：講員（最多 50 字）、日期 YYYY-MM-DD（不可晚於今天） */
public record LectureEntry(String speaker, String date) {}
