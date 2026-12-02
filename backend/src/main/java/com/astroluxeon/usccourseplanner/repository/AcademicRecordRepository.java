package com.astroluxeon.usccourseplanner.repository;

import com.astroluxeon.usccourseplanner.model.AcademicRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface AcademicRecordRepository extends JpaRepository<AcademicRecord, Long> {
    // Provides database access for student academic records (one per user).

    Optional<AcademicRecord> findByUserId(UUID userId);
}
