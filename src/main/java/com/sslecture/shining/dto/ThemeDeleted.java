package com.sslecture.shining.dto;

/** {@code DELETE /themes/:id}：有幾位學員登記過這個主題（登記保留為歷史） */
public record ThemeDeleted(String id, long studentsWithRecords) {}
