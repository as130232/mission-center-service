package com.example.demo.repository;

import com.example.demo.entity.GamesPlayRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GamesPlayRecordRepository extends JpaRepository<GamesPlayRecord, Long> {

    long countByUserId(Long userId);

    @Query("SELECT COALESCE(SUM(r.score), 0) FROM GamesPlayRecord r WHERE r.userId = :userId")
    int sumScoreByUserId(@Param("userId") Long userId);
}
