package com.astroluxeon.usccourseplanner.repository;

import com.astroluxeon.usccourseplanner.model.AcademicRecord;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AcademicRecordRepository extends JpaRepository<AcademicRecord, Long> {
    // Provides database access for student academic records.
}
