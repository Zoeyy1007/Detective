# Architecture Limitations and Performance Notes

This document reflects design phases 1–6 as of September 4, 2026.

## Authority boundaries

Java and PostgreSQL are authoritative for story versions, private prompts, evidence bodies, solutions, game state, discovered facts/evidence, events, interview history, summaries, rule execution, and creator saves. The player keeps only compatibility caches and device-local UI data.

The creator never edits a published version. It creates a new draft, validates the full aggregate document on save, then publishes that snapshot.

## Security

Database-backed bearer authentication and player/creator ownership checks are implemented. CORS remains browser policy rather than an authorization mechanism, and production deployments still need secure cookie/token handling, TLS, rate limits, and operational secret rotation.

Model credentials now live only in the Java runtime configuration. The ignored legacy `frontend/player/.env` may still contain stale developer values, but no player code reads LLM variables; remove or rotate stale keys during environment cleanup.

## Conversation and model behavior

- Model responses are non-streaming.
- Provider calls have connect/request timeouts but no retry or circuit-breaker policy.
- The Case Assistant uses lexical evidence selection and bounded witness exchanges; embeddings are intentionally not added.
- Conversation summaries use bounded, source-aware memory entries for player messages, speaker statements, open questions, and discussed topics. Player messages remain unverified, and game facts remain separate so compaction cannot erase or create game state; legacy deterministic digests remain readable during migration.
- One dialogue turn may be pending per game. Pending attempts are leased rather than queued; another request receives a conflict and the browser retries with the same client turn UUID. Expired attempts can be retried with a new server attempt UUID.
- Game context revisions advance only for prompt-relevant state or conversation changes. Audit-only events do not invalidate an in-flight response.
- Structured response bookkeeping is fail-closed for unauthorized fact/source identifiers. Natural-language correctness still depends on prompt isolation and model behavior and cannot be mechanically guaranteed.
- Retrieval is lexical and size-bounded. Oversized aggregate prompts are rejected rather than silently dropping security policy sections.
- Browser transcript caches are last-writer-wins across tabs, though the server transcript remains authoritative after reload.

## Rule engine

Rules execute once per game session by default, recorded in `state_json`, and may cascade until no new rule fires. Unsupported creator conditions/actions are rejected. The schema does not yet expose repeatable rules, cooldowns, temporal windows, or a visual graph editor.

## Creator scope

Phase 6 provides practical form and JSON editors, not the final visual logic graph. File uploads, asset storage, collaborative editing, audit history, approval workflows, and merge/conflict handling remain future work.

## Deployment

The frontends can build independently, but a hosted frontend needs a separately deployed Java/PostgreSQL service and a public backend URL. The local `http://localhost:8080` default is intentionally unsuitable for a hosted deployment.
