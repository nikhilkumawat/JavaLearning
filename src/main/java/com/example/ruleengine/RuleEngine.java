package com.example.ruleengine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Priority-ordered, extensible business rule engine supporting
 * {@link EvaluationMode#ALL_MATCHES} and {@link EvaluationMode#FIRST_MATCH}.
 */
public class RuleEngine {

    public enum EvaluationMode {
        ALL_MATCHES,
        FIRST_MATCH
    }

    public record EvaluationResult(List<String> matchedRules, List<String> actionsExecuted) {
    }

    private final List<Rule> rules = new ArrayList<>();
    private final EvaluationMode mode;

    public RuleEngine() {
        this(EvaluationMode.ALL_MATCHES);
    }

    public RuleEngine(EvaluationMode mode) {
        this.mode = Objects.requireNonNull(mode, "mode must not be null");
    }

    public RuleEngine register(Rule rule) {
        Objects.requireNonNull(rule, "rule must not be null");
        rules.add(rule);
        rules.sort(Comparator.comparingInt(Rule::priority).reversed()
                .thenComparing(Rule::name));
        return this;
    }

    public EvaluationResult evaluate(Fact fact) {
        Objects.requireNonNull(fact, "fact must not be null");
        List<String> matched = new ArrayList<>();
        List<String> actions = new ArrayList<>();

        for (Rule rule : rules) {
            if (rule.matches(fact)) {
                matched.add(rule.name());
                rule.execute(fact, actions);
                if (mode == EvaluationMode.FIRST_MATCH) {
                    break;
                }
            }
        }
        return new EvaluationResult(List.copyOf(matched), List.copyOf(actions));
    }

    public int ruleCount() {
        return rules.size();
    }
}
