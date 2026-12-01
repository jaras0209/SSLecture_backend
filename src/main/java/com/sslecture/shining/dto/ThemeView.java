package com.sslecture.shining.dto;

/** 專題主題；{@code type} 為 character 或 comingOfAge */
public record ThemeView(String id, String church, String type, String name, int sortOrder) {}
