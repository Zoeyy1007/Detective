package com.example.detective.game;

import com.example.detective.model.GameSession;
import com.example.detective.model.RuleAction;
import com.example.detective.model.RuleDefinition;
import com.example.detective.repository.RuleActionRepository;
import com.example.detective.repository.RuleRepository;
import com.example.detective.repository.SessionEventRepository;
import com.example.detective.repository.SessionEvidenceRepository;
import com.example.detective.repository.SessionFactRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class RuleEngine {
    private final RuleRepository ruleRepository;
    private final RuleActionRepository actionRepository;
    private final SessionFactRepository factRepository;
    private final SessionEvidenceRepository evidenceRepository;
    private final SessionEventRepository eventRepository;
    private final ConditionEvaluator conditionEvaluator;
    private final ActionExecutor actionExecutor;
    private final GameEventRecorder eventRecorder;

    public RuleEngine(
            RuleRepository ruleRepository,
            RuleActionRepository actionRepository,
            SessionFactRepository factRepository,
            SessionEvidenceRepository evidenceRepository,
            SessionEventRepository eventRepository,
            ConditionEvaluator conditionEvaluator,
            ActionExecutor actionExecutor,
            GameEventRecorder eventRecorder
    ) {
        this.ruleRepository = ruleRepository;
        this.actionRepository = actionRepository;
        this.factRepository = factRepository;
        this.evidenceRepository = evidenceRepository;
        this.eventRepository = eventRepository;
        this.conditionEvaluator = conditionEvaluator;
        this.actionExecutor = actionExecutor;
        this.eventRecorder = eventRecorder;
    }

    public RuleEvaluation evaluate(GameSession session, GameEvent event, Instant now) {
        List<String> evidence = new ArrayList<>();
        List<String> facts = new ArrayList<>();
        List<String> rules = new ArrayList<>();
        List<RuleDefinition> definitions = ruleRepository
                .findAllByStoryVersion_IdAndEnabledTrueOrderByEvaluationOrderAsc(session.getStoryVersion().getId());

        for (int pass = 0; pass <= definitions.size(); pass++) {
            boolean fired = false;
            GameState state = loadState(session);
            for (RuleDefinition rule : definitions) {
                if (session.hasExecutedRule(rule.getKey())
                        || !conditionEvaluator.matches(rule.getCondition(), state, event)) {
                    continue;
                }
                boolean changed = false;
                for (RuleAction action : actionRepository.findAllByRule_IdOrderByActionOrderAsc(rule.getId())) {
                    ActionExecutor.ActionResult result = actionExecutor.execute(session, rule, action, now);
                    changed |= result.changed();
                    if (result.evidenceKey() != null) evidence.add(result.evidenceKey());
                    if (result.factKey() != null) facts.add(result.factKey());
                }
                session.markRuleExecuted(rule.getKey());
                rules.add(rule.getKey());
                eventRecorder.record(session, "RULE_EXECUTED", java.util.Map.of(
                        "ruleId", rule.getKey(), "changed", changed
                ), now);
                fired = true;
            }
            if (!fired) break;
        }
        return new RuleEvaluation(List.copyOf(evidence), List.copyOf(facts), List.copyOf(rules));
    }

    private GameState loadState(GameSession session) {
        Set<String> facts = new HashSet<>();
        factRepository.findAllByGameSession_IdOrderByDiscoveredAtAsc(session.getId()).forEach(item -> {
            facts.add(item.getFact().getKey());
            facts.add(item.getFact().getId().toString());
        });
        Set<String> evidence = new HashSet<>();
        evidenceRepository.findAllByGameSession_IdOrderByDiscoveredAtAsc(session.getId()).forEach(item -> {
            evidence.add(item.getEvidence().getKey());
            evidence.add(item.getEvidence().getId().toString());
        });
        Set<String> events = new HashSet<>();
        eventRepository.findAllByGameSession_IdOrderByOccurredAtAsc(session.getId())
                .forEach(item -> events.add(item.getType()));
        return new GameState(session, Set.copyOf(facts), Set.copyOf(evidence), Set.copyOf(events));
    }

    public record RuleEvaluation(List<String> evidenceKeys, List<String> factKeys, List<String> ruleKeys) {
    }
}
