package com.example.demo.repository;

import com.example.demo.entity.LoginRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.List;

public interface LoginRecordRepository extends JpaRepository<LoginRecord, Long> {

    List<LoginRecord> findByUserIdOrderByLoginDateDesc(Long userId);

    boolean existsByUserIdAndLoginDate(Long userId, LocalDate loginDate);
}
