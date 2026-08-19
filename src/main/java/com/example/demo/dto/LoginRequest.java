package com.example.demo.dto;

import jakarta.validation.constraints.NotBlank;
import java.time.LocalDate;

/**
 * {@code date} is an optional testing aid: it lets a caller backdate a login so the
 * "3 consecutive days" mission can be verified without waiting 3 real days. When null,
 * today's date is used. In production this field would be removed or gated behind a test profile.
 */
public record LoginRequest(
        @NotBlank(message = "must not be blank") String username,
        LocalDate date) {}
