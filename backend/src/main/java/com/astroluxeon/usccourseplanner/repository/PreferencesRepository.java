package com.astroluxeon.usccourseplanner.repository;

import com.astroluxeon.usccourseplanner.model.Preferences;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface PreferencesRepository extends JpaRepository<Preferences, UUID> {
    // Provides database access for student scheduling preferences, keyed by user id.
}
