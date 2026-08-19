package com.example.demo.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;

@Getter
@NoArgsConstructor
@Entity
@Table(name = "game_launch_record")
public class GameLaunchRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private Long gameId;

    @Column(nullable = false, updatable = false)
    private LocalDateTime launchedAt = LocalDateTime.now();

    public GameLaunchRecord(Long userId, Long gameId) {
        this.userId = userId;
        this.gameId = gameId;
    }
}
