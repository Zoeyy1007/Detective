# Detective backend

Java 21, Spring Boot, and PostgreSQL backend for the detective-game platform.

## Implemented platform layers

- Flyway-managed authoring and runtime schema.
- Generic seeding of both original story packages and their explicit unlock triggers.
- Transactional game sessions with pessimistic locking.
- Java-owned model calls behind `LlmClient`, with an OpenAI Responses API implementation and data-driven demo fallback.
- PostgreSQL conversations, messages, bounded recent context, and periodic summaries.
- Durable dialogue turns with client idempotency, expiring processing attempts, and one pending turn per game.
- Generic conditions for boolean, command, message, fact, evidence, event, status, and state checks.
- Generic actions for evidence, facts, events, state, solution, and archive changes.
- Draft-scoped creator APIs with immutable published snapshots and reference validation.

The original manifests do not define normalized atomic facts or timeline events, so those tables are initially empty for the seeded stories. No narrative relationships were inferred. Creators can add normalized records to new draft versions.

## Configuration

```text
DB_URL=jdbc:postgresql://localhost:5432/detective
DB_USER=detective
DB_PASSWORD=detective_dev
OPENAI_API_KEY=
OPENAI_MODEL=gpt-5.6-luna
LLM_TURN_LEASE_SECONDS=120
LLM_COMPACTION_THRESHOLD=16
LLM_MESSAGES_TO_KEEP=8
```

`LLM_API_KEY`, `LLM_MODEL`, and `LLM_BASE_URL` are supported aliases/overrides. Model credentials belong only in the backend environment.

## Player APIs

```text
GET  /api/health
GET  /api/stories
GET  /api/stories/{slug}
POST /api/games
GET  /api/games/{gameId}
POST /api/games/{gameId}/commands
GET  /api/games/{gameId}/evidence
GET  /api/games/{gameId}/conversations
POST /api/games/{gameId}/conversations/import
GET  /api/games/{gameId}/turns/{clientTurnId}
GET  /api/games/{gameId}/characters/{characterId}/messages
POST /api/games/{gameId}/characters/{characterId}/messages
```

Message requests require a client-generated UUID in `clientTurnId`. The backend commits a `PENDING`
turn before calling the model, then verifies the game context revision before completing it. Reusing
the same client ID replays a completed response, reports an active attempt, or retries a failed/expired
attempt. Only one turn may be pending in a game. `PENDING` attempts expire after
`LLM_TURN_LEASE_SECONDS`; each retry receives a separate server attempt UUID so a late response cannot
complete a newer attempt.

The dialogue response schema rejects bookkeeping references to facts or sources outside the authorized
prompt context. This validation protects persisted facts and citations; it cannot prove that every
natural-language statement in a model reply is true. Evidence and interview excerpts are size-bounded,
and aggregate prompts exceeding the fixed safety limit are rejected before a provider call.

Game sessions currently treat `SOLVED` and `ABANDONED` as terminal for interviews.

Direct game commands are limited to `OPEN_CHARACTER`, `UNLOCK_ARCHIVE`, and `ABANDON_GAME`. Interview messages must use the character-message endpoint; clients cannot directly submit a solved result.

Supported rule conditions: `ALWAYS`, `AND`, `OR`, `NOT`, `COMMAND_IS`, `CHARACTER_OPENED`, `MESSAGE_CONTAINS_ANY`, `MESSAGE_CONTAINS_ALL`, `FACT_DISCOVERED`, `EVIDENCE_DISCOVERED`, `EVENT_OCCURRED`, `GAME_STATUS`, and `STATE_EQUALS`.

Supported rule actions: `UNLOCK_EVIDENCE`, `DISCOVER_FACT`, `TRIGGER_EVENT`, `SET_STATE`, `MARK_SOLVED`, and `UNLOCK_ARCHIVE`.

## Creator APIs

```text
GET  /api/creator/stories
POST /api/creator/stories
GET  /api/creator/stories/{storyId}
PUT  /api/creator/stories/{storyId}
POST /api/creator/stories/{storyId}/drafts
POST /api/creator/stories/{storyId}/publish
```

The aggregate document endpoint validates duplicate keys, cross-record references, supported condition trees, action targets, initial characters, and publish readiness.

Creator story creation accepts a name only; duplicate names are allowed and the story UUID is authoritative. Internal slug/code values are generated solely for compatibility with the player API. Timeline entries persist a version-level start day, start/end instants, location label, optional description, and a many-to-many involvement relationship. Each entry must include at least one character and last at least one minute.

Precise timeline entries and earlier date-based events share the normalized `events` and `event_characters` tables. An event-kind discriminator keeps them in separate creator views. Earlier events require a date, allow an optional time, and require at least one involved character. `event_character_knowledge` separately records who knows an event, whether that person conceals it, and the required personal cover story. Public events and public facts are available at game start; private event knowledge is supplied only to the matching character persona until the event is recorded as discovered. Game-state transition edges may reference either event kind.

## Login and ownership

Players and creators share the `users` table. Every account can play; `creator_activated` controls access to creator endpoints. Passwords are BCrypt hashes and login returns a revocable opaque token whose SHA-256 hash is stored in `auth_sessions`.

Set `SYSTEM_TESTING_PASSWORD` before starting the backend. Flyway assigns the two bundled sample stories and any legacy unowned stories to `system.testing@detective.local`; the configured password activates that creator login. New stories automatically store the authenticated creator in `stories.created_by_user_id`, and new game sessions store the authenticated player in `game_sessions.player_user_id`.

Creator-authored timeline and historical entries both live in `events`. `session_events` has a different purpose: it records facts about what happened during an individual player's game session.

Character roles are constrained to witness, suspect, victim, or other. A story version can contain at most one victim, and an other role requires a specific relationship label. Creator facts are public knowledge with backend-generated stable keys, creator-visible sequence numbers, optional descriptions, and relational links to any number of characters. Evidence supports the same relational character links. These links are supplied automatically to the matching persona context; public facts are also present when a game starts.

Game-state authoring is normalized across state, transition-edge, and evidence-unlock tables. State 1 is the single beginning state. Each non-root state has one incoming transition conditioned on a timeline event, and each state can have at most ten children. Saves reject invalid references, duplicate deterministic transitions, cycles, and unreachable nodes. Runtime event-discovery advancement is intentionally separate from this creator authoring model.

## Run and test

```powershell
docker compose up -d postgres
.\mvnw.cmd spring-boot:run
.\mvnw.cmd test
```
