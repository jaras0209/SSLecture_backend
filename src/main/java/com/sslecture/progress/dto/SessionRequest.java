package com.sslecture.progress.dto;

/** 新增或修改聽課紀錄；修改時只傳要改的欄位 */
public record SessionRequest(String lecturer, String listenedAt, String notes) {}
