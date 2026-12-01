package com.sslecture.lecturer.dto;

import com.sslecture.lecturer.Lecturer;
import java.util.List;

/** 講師；{@code linkedUsername} 為 null 表示外來或自訂的講師 */
public record LecturerView(
    String id,
    String name,
    String title,
    String church,
    List<String> courseIds,
    String linkedUsername) {

  public static LecturerView of(Lecturer l) {
    return new LecturerView(
        l.getId().toString(),
        l.getName(),
        l.getTitle(),
        l.getChurch() == null ? null : l.getChurch().getName(),
        List.copyOf(l.getCourseIds()),
        l.getLinkedUser() == null ? null : l.getLinkedUser().getUsername());
  }
}
