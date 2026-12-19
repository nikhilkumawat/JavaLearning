# Extensible Business Rule Engine Notes (ThoughtSpot LLD)

![Extensible Business Rule Engine](./rule-engine-infographic.svg)

**Package:** `com.example.ruleengine`  
**Code:** `Fact.java`, `Rule.java`, `RuleEngine.java`  
**Tests:** `src/test/java/com/example/ruleengine/RuleEngineTest.java`

## Problem
Design a business rule engine where you can add new rules **without editing** the core engine code (Open/Closed Principle).

## How to solve it
1. **Represent input as an immutable `Fact`.**
   Store attributes in a read-only map with typed lookup `fact.get(key, type)`.
2. **Define a clean `Rule` interface.**
   - `name()`: unique rule identifier.
   - `priority()`: higher number runs first.
   - `matches(Fact)`: returns `true` when the rule applies.
   - `execute(Fact, actionLog)`: runs the rule action.
3. **Compose conditions cleanly.**
   Use `Rule.and(...)`, `Rule.or(...)`, and `Rule.not(...)` to combine predicates without nested `if/else` blocks.
4. **Support two evaluation modes in `RuleEngine`.**
   - `ALL_MATCHES`: run every matching rule in priority order.
   - `FIRST_MATCH`: stop after the highest-priority matching rule.
5. **Return an immutable `EvaluationResult`.**
   Record all matched rule names and executed actions for auditing and testing.

## Extension ideas
- Load rules dynamically from JSON/YAML expressions.
- Add rule versioning, dry-run mode, and cycle detection when rules mutate facts.
