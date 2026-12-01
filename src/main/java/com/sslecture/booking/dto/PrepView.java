package com.sslecture.booking.dto;

import java.util.List;

/** 預習內容：經文（每段最多 100 字）、閱讀說明、材料 */
public record PrepView(List<String> scriptures, String readingNotes, String materials) {}
