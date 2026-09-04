package com.example.detective.game;

import com.example.detective.model.GameSession;
import com.example.detective.model.RuleAction;
import com.example.detective.model.RuleDefinition;
import com.example.detective.repository.RuleActionRepository;
import com.example.detective.repository.RuleRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class RuleEngine {
    private final RuleRepository ruleRepository;
    private final RuleActionRepository actionRepository;
    private final GameStateSnapshotFactory stateFactory;
    private final ConditionEvaluator conditionEvaluator;
    private final ActionExecutor actionExecutor;
    private final GameEventRecorder eventRecorder;

    public RuleEngine(
            RuleRepository ruleRepository,
            RuleActionRepository actionRepository,
            GameStateSnapshotFactory stateFactory,
            ConditionEvaluator conditionEvaluator,
            ActionExecutor actionExecutor,
            GameEventRecorder eventRecorder
    ) {
        this.ruleRepository = ruleRepository;
        this.actionRepository = actionRepository;
        this.stateFactory = stateFactory;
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
            GameState state = stateFactory.load(session);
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

    public record RuleEvaluation(List<String> evidenceKeys, List<String> factKeys, List<String> ruleKeys) {
    }
}
