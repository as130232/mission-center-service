package com.example.demo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record LaunchGameRequest(
        @NotBlank(message = "must not be blank") String username,
        @NotNull(message = "is required") @Positive(message = "must be positive") Long gameId) {}
