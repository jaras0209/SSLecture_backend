package com.sslecture.lecturer;

import java.util.List;
import java.util.Map;

/** 講師稱謂代碼（API 規格〈POST /lecturers〉、前端 src/utils/lecturerTitle.ts）。早期資料存的是中文字， 換成代碼；認不得的稱謂原樣保留。 */
public final class LecturerTitles {

  public static final List<String> CODES =
      List.of("lecturer", "pastor", "preacher", "elder", "pastor_wife", "counselor", "guest");

  private static final Map<String, String> LEGACY =
      Map.of(
          "講師", "lecturer",
          "牧師", "pastor",
          "傳道人", "preacher",
          "傳道", "preacher",
          "長老", "elder",
          "師母", "pastor_wife",
          "輔導", "counselor",
          "特約講師", "guest");

  private LecturerTitles() {}

  public static String normalize(String value) {
    String title = value.strip();
    return CODES.contains(title) ? title : LEGACY.getOrDefault(title, title);
  }
}
