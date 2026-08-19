package com.example.demo.dto;

import com.example.demo.enums.EventType;
import java.time.LocalDateTime;

public record MissionEvent(
        EventType eventType,
        Long userId,
        Long gameId,
        int score,
        LocalDateTime timestamp) {

    public static MissionEvent of(EventType eventType, Long userId, Long gameId, int score) {
        return new MissionEvent(eventType, userId, gameId, score, LocalDateTime.now());
    }
}
