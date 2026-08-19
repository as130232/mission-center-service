package com.example.demo.entity;

import com.example.demo.enums.MissionStatus;
import com.example.demo.enums.MissionType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;

@Getter
@NoArgsConstructor
@Entity
@Table(name = "missions",
       uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "mission_type"}))
public class Mission {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private MissionType missionType;

    @Column(nullable = false)
    private int progress = 0;

    @Column(nullable = false)
    private int target;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MissionStatus status = MissionStatus.IN_PROGRESS;

    private LocalDateTime completedAt;

    @Column(nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    public Mission(Long userId, MissionType type, int target) {
        this.userId = userId;
        this.missionType = type;
        this.target = target;
    }

    public void updateProgress(int newProgress) {
        this.progress = Math.min(newProgress, target);
        this.updatedAt = LocalDateTime.now();
        if (this.progress >= this.target && this.status == MissionStatus.IN_PROGRESS) {
            this.status = MissionStatus.COMPLETED;
            this.completedAt = LocalDateTime.now();
        }
    }

    public boolean isCompleted() {
        return this.status == MissionStatus.COMPLETED;
    }
}
