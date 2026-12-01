package com.sslecture.lecturer.dto;

import java.util.List;

/**
 * {@code POST /lecturers}、{@code PUT /lecturers/:id}。PUT 時 {@code linkedUsername} 為
 * null（未傳）表示維持現有的連結， 空字串表示取消連結。
 */
public record LecturerRequest(
    String name, String title, String church, List<String> courseIds, String linkedUsername) {}
