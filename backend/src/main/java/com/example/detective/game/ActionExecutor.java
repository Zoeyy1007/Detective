package com.example.detective.game;

import com.example.detective.model.Evidence;
import com.example.detective.model.Fact;
import com.example.detective.model.GameSession;
import com.example.detective.model.RuleAction;
import com.example.detective.model.RuleDefinition;
import com.example.detective.model.SessionEvidence;
import com.example.detective.model.SessionFact;
import com.example.detective.repository.EvidenceRepository;
import com.example.detective.repository.FactRepository;
import com.example.detective.repository.SessionEvidenceRepository;
import com.example.detective.repository.SessionFactRepository;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class ActionExecutor {
    private final EvidenceRepository evidenceRepository;
    private final FactRepository factRepository;
    private final SessionEvidenceRepository sessionEvidenceRepository;
    private final SessionFactRepository sessionFactRepository;
    private final GameEventRecorder eventRecorder;

    public ActionExecutor(
            EvidenceRepository evidenceRepository,
            FactRepository factRepository,
            SessionEvidenceRepository sessionEvidenceRepository,
            SessionFactRepository sessionFactRepository,
            GameEventRecorder eventRecorder
    ) {
        this.evidenceRepository = evidenceRepository;
        this.factRepository = factRepository;
        this.sessionEvidenceRepository = sessionEvidenceRepository;
        this.sessionFactRepository = sessionFactRepository;
        this.eventRecorder = eventRecorder;
    }

    public ActionResult execute(GameSession session, RuleDefinition rule, RuleAction action, Instant now) {
        return switch (action.getActionType()) {
            case "UNLOCK_EVIDENCE" -> unlockEvidence(session, rule, action, now);
            case "DISCOVER_FACT" -> discoverFact(session, rule, action, now);
            case "TRIGGER_EVENT" -> triggerEvent(session, rule, action, now);
            case "SET_STATE" -> setState(session, action);
            case "MARK_SOLVED" -> markSolved(session, rule, now);
            case "UNLOCK_ARCHIVE" -> unlockArchive(session);
            default -> ActionResult.none();
        };
    }

    private ActionResult unlockEvidence(GameSession session, RuleDefinition rule, RuleAction action, Instant now) {
        Evidence evidence = resolveEvidence(session, action).orElseThrow(() -> new IllegalStateException(
                "Rule " + rule.getKey() + " has an invalid evidence target."
        ));
        if (sessionEvidenceRepository.existsByGameSession_IdAndEvidence_Id(session.getId(), evidence.getId())) {
            return ActionResult.none();
        }
        sessionEvidenceRepository.save(new SessionEvidence(session, evidence, "RULE", rule.getKey(), now));
        eventRecorder.record(session, "EVIDENCE_UNLOCKED", Map.of(
                "evidenceId", evidence.getKey(), "ruleId", rule.getKey()
        ), now);
        return new ActionResult(true, evidence.getKey(), null);
    }

    private ActionResult discoverFact(GameSession session, RuleDefinition rule, RuleAction action, Instant now) {
        Fact fact = resolveFact(session, action).orElseThrow(() -> new IllegalStateException(
                "Rule " + rule.getKey() + " has an invalid fact target."
        ));
        if (sessionFactRepository.existsByGameSession_IdAndFact_Id(session.getId(), fact.getId())) {
            return ActionResult.none();
        }
        sessionFactRepository.save(new SessionFact(session, fact, "RULE", rule.getKey(), now));
        eventRecorder.record(session, "FACT_DISCOVERED", Map.of(
                "factId", fact.getKey(), "ruleId", rule.getKey()
        ), now);
        return new ActionResult(true, null, fact.getKey());
    }

    private ActionResult triggerEvent(GameSession session, RuleDefinition rule, RuleAction action, Instant now) {
        String eventType = text(action.getConfiguration().get("eventType"));
        if (eventType.isBlank()) {
            return ActionResult.none();
        }
        eventRecorder.record(session, eventType, Map.of("ruleId", rule.getKey()), now);
        return new ActionResult(true, null, null);
    }

    private ActionResult setState(GameSession session, RuleAction action) {
        String key = text(action.getConfiguration().get("key"));
        if (key.isBlank()) {
            return ActionResult.none();
        }
        session.setStateValue(key, action.getConfiguration().get("value"));
        return new ActionResult(true, null, null);
    }

    private ActionResult markSolved(GameSession session, RuleDefinition rule, Instant now) {
        if (session.isSolved()) {
            return ActionResult.none();
        }
        session.markSolved(now);
        eventRecorder.record(session, "CASE_SOLVED", Map.of("ruleId", rule.getKey()), now);
        return new ActionResult(true, null, null);
    }

    private ActionResult unlockArchive(GameSession session) {
        if (session.isArchiveUnlocked()) {
            return ActionResult.none();
        }
        session.unlockArchive();
        return new ActionResult(true, null, null);
    }

    private Optional<Evidence> resolveEvidence(GameSession session, RuleAction action) {
        Optional<Evidence> byId = action.getTargetId() == null
                ? Optional.empty()
                : evidenceRepository.findById(action.getTargetId());
        String key = text(action.getConfiguration().get("evidenceKey"));
        return byId.or(() -> key.isBlank() ? Optional.empty()
                : evidenceRepository.findByStoryVersion_IdAndKey(session.getStoryVersion().getId(), key))
                .filter(item -> item.getStoryVersion().getId().equals(session.getStoryVersion().getId()));
    }

    private Optional<Fact> resolveFact(GameSession session, RuleAction action) {
        Optional<Fact> byId = action.getTargetId() == null
                ? Optional.empty()
                : factRepository.findById(action.getTargetId());
        String key = text(action.getConfiguration().get("factKey"));
        return byId.or(() -> key.isBlank() ? Optional.empty()
                : factRepository.findByStoryVersion_IdAndKey(session.getStoryVersion().getId(), key))
                .filter(item -> item.getStoryVersion().getId().equals(session.getStoryVersion().getId()));
    }

    private String text(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }

    public record ActionResult(boolean changed, String evidenceKey, String factKey) {
        public static ActionResult none() {
            return new ActionResult(false, null, null);
        }
    }
}
