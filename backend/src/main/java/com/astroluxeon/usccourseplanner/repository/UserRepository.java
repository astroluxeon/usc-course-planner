package com.astroluxeon.usccourseplanner.repository;

import com.astroluxeon.usccourseplanner.model.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {
    // Provides database access for student accounts.
}
