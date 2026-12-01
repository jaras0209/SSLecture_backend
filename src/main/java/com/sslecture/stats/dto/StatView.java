package com.sslecture.stats.dto;

import com.sslecture.stats.TeachingStat;
import java.time.Instant;

/** 一位教師某年度的教學人次；{@code church} 為教師目前所屬的教會 */
public record StatView(
    String teacherUsername,
    int year,
    String church,
    int oneOnOne30,
    int oneToMany30,
    int oneOnOneShining,
    int oneToManyShining,
    Instant submittedAt) {

  public static StatView of(TeachingStat s) {
    return new StatView(
        s.getTeacher().getUsername(),
        s.getYear(),
        s.getTeacher().getChurch() == null ? null : s.getTeacher().getChurch().getName(),
        s.getOneOnOne30(),
        s.getOneToMany30(),
        s.getOneOnOneShining(),
        s.getOneToManyShining(),
        s.getSubmittedAt() == null ? null : s.getSubmittedAt().toInstant());
  }
}
