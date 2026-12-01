package com.sslecture.course.dto;

import com.sslecture.course.Course;

/** 課程；{@code duration} 為秒數 */
public record CourseView(
    String id, String title, String category, String description, String coverColor, int duration) {

  public static CourseView of(Course c) {
    return new CourseView(
        c.getId(),
        c.getTitle(),
        c.getCategory(),
        c.getDescription(),
        c.getCoverColor(),
        c.getDurationSeconds());
  }
}
