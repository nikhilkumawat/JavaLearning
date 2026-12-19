# HLD: Generic Workflow Orchestration System (AWS Step Functions)

![HLD: Workflow Orchestration System](./workflow-orchestrator-infographic.svg)

**Package:** `com.example.workfloworchestrator`  
**Reference Code:** `WorkflowOrchestratorDemo.java`  
**Tests:** `src/test/java/com/example/workfloworchestrator/WorkflowOrchestratorDemoTest.java`

## Problem
Design a fault-tolerant workflow orchestrator that runs multi-step business workflows with branching, retries, timeouts, and full audit history.

## Core architecture
1. **Workflow Definition Store (DSL / JSON)**
   - Stores versioned DAG / state-machine definitions (`TASK`, `CHOICE`, `PARALLEL`, `WAIT`, `SUCCEED`, `FAIL`).
2. **Execution Engine (Orchestrator)**
   - Reads the current step and appends every state change to an **event-sourced history log** (durable DB).
   - Never loses progress on server crash: replay the history log to resume from the exact step.
3. **Task Queue & Worker Fleet**
   - Engine pushes task jobs (with idempotency key + timeout) to a durable queue (Kafka / SQS).
   - Stateless workers pull tasks, run business logic, send heartbeats, and report success/failure back.
4. **Timer Service**
   - Handles `WAIT` states, retry backoff schedules, and heartbeat timeouts.

## Reliability rules
- **Idempotency keys:** every task attempt carries `(executionId, stepName, attempt)` so duplicate execution stays safe.
- **Retries with exponential backoff + jitter:** handle transient errors cleanly; route permanent failures to a fallback step or DLQ.
- **Standard vs Express workflows:**
  - *Standard:* durable, long-running (up to 1 year), exact-once state transitions.
  - *Express:* high-throughput, short-running (seconds/minutes), lower storage cost.
- **Cycle guard:** cap max state transitions (implemented in `WorkflowOrchestratorDemo`) to stop infinite loops.
