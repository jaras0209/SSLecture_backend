package com.sslecture.auth.dto;

import jakarta.validation.constraints.NotBlank;

public record InvitePreviewRequest(@NotBlank(message = "必填") String code) {}
