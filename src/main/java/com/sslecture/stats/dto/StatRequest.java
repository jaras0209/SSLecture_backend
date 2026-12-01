package com.sslecture.stats.dto;

/** {@code PUT /teaching-stats/:teacherUsername/:year}：四項都必填，非負整數 */
public record StatRequest(
    Integer oneOnOne30, Integer oneToMany30, Integer oneOnOneShining, Integer oneToManyShining) {}
