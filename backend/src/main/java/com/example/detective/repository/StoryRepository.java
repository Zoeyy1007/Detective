package com.example.detective.repository;

import com.example.detective.model.Story;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StoryRepository extends JpaRepository<Story, UUID> {
    Optional<Story> findBySlug(String slug);

    List<Story> findAllByOrderByCaseNumberAsc();

    List<Story> findAllByOrderByUpdatedAtDesc();

    boolean existsBySlug(String slug);

    boolean existsByCode(String code);
}
