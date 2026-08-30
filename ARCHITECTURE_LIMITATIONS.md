# Architecture Limitations and Performance Notes

This document reflects design phases 1–6 as of August 27, 2026.

## Authority boundaries

Java and PostgreSQL are authoritative for story versions, private prompts, evidence bodies, solutions, game state, discovered facts/evidence, events, interview history, summaries, rule execution, and creator saves. The player keeps only compatibility caches and device-local UI data.

The creator never edits a published version. It creates a new draft, validates the full aggregate document on save, then publishes that snapshot.

## Security

Authentication and ownership are not implemented. A game UUID currently acts as a bearer identifier, and creator routes are unauthenticated. CORS is browser policy, not access control. Add authenticated player ownership and creator roles before exposing the APIs publicly.

Model credentials now live only in the Java runtime configuration. The ignored legacy `frontend/player/.env` may still contain stale developer values, but no player code reads LLM variables; remove or rotate stale keys during environment cleanup.

## Conversation and model behavior

- Model responses are non-streaming.
- Provider calls have connect/request timeouts but no retry or circuit-breaker policy.
- The Case Assistant uses lexical evidence selection and bounded witness exchanges; embeddings are intentionally not added.
- Conversation summaries are deterministic bounded digests in the first implementation; game facts remain separate so compaction cannot erase state.
- Browser transcript caches are last-writer-wins across tabs, though the server transcript remains authoritative after reload.

## Rule engine

Rules execute once per game session by default, recorded in `state_json`, and may cascade until no new rule fires. Unsupported creator conditions/actions are rejected. The schema does not yet expose repeatable rules, cooldowns, temporal windows, or a visual graph editor.

## Creator scope

Phase 6 provides practical form and JSON editors, not the final visual logic graph. File uploads, asset storage, collaborative editing, audit history, approval workflows, and merge/conflict handling remain future work.

## Deployment

The frontends can build independently, but a hosted frontend needs a separately deployed Java/PostgreSQL service and a public backend URL. The local `http://localhost:8080` default is intentionally unsuitable for a hosted deployment.
