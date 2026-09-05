package com.example.detective.repository;

import com.example.detective.model.DialogueTurnAttempt;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DialogueTurnAttemptRepository extends JpaRepository<DialogueTurnAttempt, UUID> {
    Optional<DialogueTurnAttempt> findByAttemptId(UUID attemptId);

    List<DialogueTurnAttempt> findAllByDialogueTurn_IdOrderByAttemptNumberAsc(UUID dialogueTurnId);
}
