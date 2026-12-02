package com.astroluxeon.usccourseplanner.repository;

import com.astroluxeon.usccourseplanner.model.Tag;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TagRepository extends JpaRepository<Tag, Long> {
    // Provides database access for course tags.

    Optional<Tag> findByName(String name);
}
