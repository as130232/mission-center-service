package com.example.demo.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;

/**
 * Dedup marker for consumed MQ events. RocketMQ delivers at-least-once, so the play consumer
 * records each processed event id here (in the same transaction as the work) and skips duplicates.
 */
@Getter
@NoArgsConstructor
@Entity
@Table(name = "processed_event")
public class ProcessedEvent {

    @Id
    @Column(length = 36)
    private String eventId;

    @Column(nullable = false, updatable = false)
    private LocalDateTime processedAt = LocalDateTime.now();

    public ProcessedEvent(String eventId) {
        this.eventId = eventId;
    }
}
