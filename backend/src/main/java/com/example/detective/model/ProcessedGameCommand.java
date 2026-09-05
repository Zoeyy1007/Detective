package com.example.detective.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "processed_game_commands")
public class ProcessedGameCommand extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "game_session_id", nullable = false)
    private GameSession gameSession;

    @Column(name = "command_id", nullable = false)
    private UUID commandId;

    @Column(nullable = false, length = 80)
    private String action;

    @Column(name = "character_id", length = 160)
    private String characterId;

    protected ProcessedGameCommand() {
    }

    public ProcessedGameCommand(GameSession gameSession, UUID commandId, String action, String characterId) {
        this.gameSession = gameSession;
        this.commandId = commandId;
        this.action = action;
        this.characterId = characterId;
    }

    public String getAction() {
        return action;
    }

    public String getCharacterId() {
        return characterId;
    }
}
