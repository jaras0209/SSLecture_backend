package com.sslecture.progress.dto;

import java.util.List;

/** {@code GET /assignments/teacher/:teacherUsername/students} */
public record ManagedStudents(String teacherUsername, List<Student> students) {

  public record Student(
      String username, String displayName, String church, int completedCount, long totalCourses) {}
}
