package com.astroluxeon.usccourseplanner.repository;

import com.astroluxeon.usccourseplanner.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {
    // Provides database access for student accounts. Emails are stored normalized (trimmed, lowercase).

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    /** Serializes uploads even before this user has their first academic record. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :userId")
    Optional<User> findForAcademicRecordUpdate(UUID userId);
}
