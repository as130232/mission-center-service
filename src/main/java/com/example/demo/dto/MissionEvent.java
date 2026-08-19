package com.example.demo.dto;

import com.example.demo.enums.EventType;
import java.time.LocalDateTime;

public record MissionEvent(
        EventType eventType,
        String username,
        Long userId,
        Long gameId,
        int score,
        LocalDateTime timestamp) {

    public static MissionEvent of(EventType eventType, String username, Long userId, Long gameId, int score) {
        return new MissionEvent(eventType, username, userId, gameId, score, LocalDateTime.now());
    }
}
