package com.belkizozmus.aidbarchitect.repository;

import com.belkizozmus.aidbarchitect.entity.SavedSchema;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SavedSchemaRepository extends JpaRepository<SavedSchema, Long> {
    List<SavedSchema> findAllByOrderByCreatedAtDesc();
}