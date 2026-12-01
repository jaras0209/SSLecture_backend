package com.sslecture.lecturer.dto;

import java.util.List;

/** {@code GET /lecturers} */
public record LecturerList(List<LecturerView> items) {}
