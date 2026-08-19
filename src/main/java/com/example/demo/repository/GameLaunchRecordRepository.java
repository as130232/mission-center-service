package com.example.demo.repository;

import com.example.demo.entity.GameLaunchRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GameLaunchRecordRepository extends JpaRepository<GameLaunchRecord, Long> {

    @Query("SELECT COUNT(DISTINCT r.gameId) FROM GameLaunchRecord r WHERE r.userId = :userId")
    long countDistinctGamesByUserId(@Param("userId") Long userId);

    boolean existsByUserIdAndGameId(Long userId, Long gameId);
}
