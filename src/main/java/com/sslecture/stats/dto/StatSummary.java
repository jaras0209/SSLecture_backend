package com.sslecture.stats.dto;

import java.time.Instant;
import java.util.List;

/** {@code GET /teaching-stats/summary}：某年度每位教師的人次與全體合計 */
public record StatSummary(int year, List<Row> rows, Totals totals) {

  public record Row(
      String teacherUsername,
      String realName,
      String church,
      int oneOnOne30,
      int oneToMany30,
      int oneOnOneShining,
      int oneToManyShining,
      int total,
      Instant submittedAt) {}

  public record Totals(
      int oneOnOne30, int oneToMany30, int oneOnOneShining, int oneToManyShining, int total) {}
}
