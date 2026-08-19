package com.example.demo.repository;

import com.example.demo.entity.Mission;
import com.example.demo.enums.MissionType;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface MissionRepository extends JpaRepository<Mission, Long> {

    Optional<Mission> findByUserIdAndMissionType(Long userId, MissionType missionType);

    List<Mission> findByUserId(Long userId);
}
