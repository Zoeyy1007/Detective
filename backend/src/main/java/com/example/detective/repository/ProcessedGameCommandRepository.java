package com.example.detective.repository;

import com.example.detective.model.ProcessedGameCommand;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessedGameCommandRepository extends JpaRepository<ProcessedGameCommand, UUID> {
    Optional<ProcessedGameCommand> findByGameSession_IdAndCommandId(UUID gameSessionId, UUID commandId);
}
