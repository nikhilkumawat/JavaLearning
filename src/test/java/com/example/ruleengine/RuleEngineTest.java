package com.example.ruleengine;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RuleEngineTest {

    @Test
    void evaluatesRulesInPriorityOrderAllMatchesMode() {
        RuleEngine engine = new RuleEngine(RuleEngine.EvaluationMode.ALL_MATCHES);
        engine.register(Rule.of(
                "vip-discount", 100,
                Rule.and(f -> "VIP".equals(f.get("tier")), f -> f.get("amount", Integer.class) >= 500),
                (f, log) -> log.add("apply 20% discount")));
        engine.register(Rule.of(
                "free-shipping", 50,
                f -> f.get("amount", Integer.class) >= 100,
                (f, log) -> log.add("enable free shipping")));

        Fact order = new Fact(Map.of("tier", "VIP", "amount", 750));
        RuleEngine.EvaluationResult result = engine.evaluate(order);
        assertEquals(List.of("vip-discount", "free-shipping"), result.matchedRules());
        assertEquals(List.of("apply 20% discount", "enable free shipping"), result.actionsExecuted());
    }

    @Test
    void firstMatchModeStopsAtHighestPriorityRule() {
        RuleEngine engine = new RuleEngine(RuleEngine.EvaluationMode.FIRST_MATCH);
        engine.register(Rule.of("low", 1, f -> true, (f, log) -> log.add("low")));
        engine.register(Rule.of("high", 10, f -> true, (f, log) -> log.add("high")));

        RuleEngine.EvaluationResult result = engine.evaluate(new Fact(Map.of()));
        assertEquals(List.of("high"), result.matchedRules());
        assertEquals(List.of("high"), result.actionsExecuted());
    }
}
