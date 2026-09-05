# Architecture Limitations and Performance Notes

This document reflects design phases 1–7 as of September 4, 2026.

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
- Failed-turn retries intentionally use the latest authorized context and replace the player message's stored input-context snapshot. A normalized attempt ledger retains each attempt's context revision, lifecycle timestamps, provider response ID, and safe failure/correlation fields.
- Game context revisions advance only for prompt-relevant state or conversation changes. Audit-only events do not invalidate an in-flight response.
- Conversation GETs are read-only and return 404 for a character whose conversation has not been created by a message or import.
- Structured response bookkeeping is fail-closed for unauthorized fact/source identifiers. Natural-language correctness still depends on prompt isolation and model behavior and cannot be mechanically guaranteed.
- Explicit confession resolution is additionally gated by structured `CONFESS` intent and an author-configured server-side game-state condition; absent or invalid conditions cannot solve a case.
- Retrieval is lexical and size-bounded. A deterministic character budget removes whole optional retrieval/history records in priority order while retaining security policy, story/persona, disclosure constraints, normalized knowledge, current evidence, and the current player message. Requests are rejected if mandatory context alone exceeds the configured budget. The character budget is conservative and deterministic but is not a model-specific tokenizer.
- Provider requests use a stable prompt cache key per prompt version, story version, dialogue mode, and character, plus a separate hashed player safety identifier. PostgreSQL-owned context remains authoritative; provider response chaining is not used.
- Cached-input and cache-write token counts are persisted and exposed. Provider and retrieval latency are emitted for newly completed turns; replayed responses report zero because those operations were not repeated.
- Game creation, game commands, and dialogue turns use separate client UUID namespaces for idempotency. Server attempt UUIDs and failure correlation UUIDs are generated independently. Reusing an idempotency UUID with a different payload is rejected.
- Browser transcript caches are last-writer-wins across tabs, though the server transcript remains authoritative after reload.

## Rule engine

Rules execute once per game session by default, recorded in `state_json`, and may cascade until no new rule fires. Unsupported creator conditions/actions are rejected. The schema does not yet expose repeatable rules, cooldowns, temporal windows, or a visual graph editor.

## Creator scope

Phase 6 provides practical form and JSON editors, not the final visual logic graph. File uploads, asset storage, collaborative editing, audit history, approval workflows, and merge/conflict handling remain future work.

## Deployment

The frontends can build independently, but a hosted frontend needs a separately deployed Java/PostgreSQL service and a public backend URL. The local `http://localhost:8080` default is intentionally unsuitable for a hosted deployment.
