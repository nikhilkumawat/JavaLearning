package com.example.ruleengine;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/**
 * Extensible contract for a single business rule.
 * Add new rules by implementing this interface—no changes to {@link RuleEngine} required.
 */
public interface Rule {

    String name();

    default int priority() {
        return 0;
    }

    boolean matches(Fact fact);

    void execute(Fact fact, List<String> actionLog);

    static Rule of(String name, int priority, Predicate<Fact> condition, BiConsumer<Fact, List<String>> action) {
        return new Rule() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public int priority() {
                return priority;
            }

            @Override
            public boolean matches(Fact fact) {
                return condition.test(fact);
            }

            @Override
            public void execute(Fact fact, List<String> actionLog) {
                action.accept(fact, actionLog);
            }
        };
    }

    static Predicate<Fact> and(Predicate<Fact> left, Predicate<Fact> right) {
        return left.and(right);
    }

    static Predicate<Fact> or(Predicate<Fact> left, Predicate<Fact> right) {
        return left.or(right);
    }

    static Predicate<Fact> not(Predicate<Fact> condition) {
        return condition.negate();
    }
}
