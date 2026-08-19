package com.example.demo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record LaunchGameRequest(
        @NotBlank String username,
        @NotNull @Positive Long gameId) {}
