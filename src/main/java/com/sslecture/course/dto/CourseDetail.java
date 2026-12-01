package com.sslecture.course.dto;

import java.util.List;

/** {@code GET /courses/:courseId}：課程與授課講師 */
public record CourseDetail(
    String id,
    String title,
    String category,
    String description,
    String coverColor,
    int duration,
    List<Teacher> lecturers) {

  /** 授課講師（只列名稱與稱謂代碼） */
  public record Teacher(String id, String name, String title) {}
}
