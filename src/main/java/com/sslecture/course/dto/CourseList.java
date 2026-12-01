package com.sslecture.course.dto;

import java.util.List;

/** {@code GET /courses} */
public record CourseList(List<CourseView> items, long total) {}
