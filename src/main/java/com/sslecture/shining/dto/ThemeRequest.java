package com.sslecture.shining.dto;

/** {@code POST /themes}（church、type、name）、{@code PUT /themes/:id}（name） */
public record ThemeRequest(String church, String type, String name) {}
