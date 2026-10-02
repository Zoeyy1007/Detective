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
LLM_PROMPT_VERSION=dialogue-v1
LLM_REASONING_EFFORT=low
LLM_MAX_CONTEXT_CHARACTERS=120000
LLM_RECENT_MESSAGE_LIMIT=12
LLM_EVIDENCE_RESULT_LIMIT=5
LLM_BROAD_EVIDENCE_RESULT_LIMIT=12
LLM_INTERVIEW_RESULT_LIMIT=24
```

`LLM_API_KEY`, `LLM_MODEL`, and `LLM_BASE_URL` are supported aliases/overrides. Model credentials belong only in the backend environment. Increment `LLM_PROMPT_VERSION` whenever policy, story/persona rendering, or response instructions change materially so cache measurements remain attributable to one prompt contract.

The `system.testing@detective.local` account is the initial backstage administrator. Once
`SYSTEM_TESTING_PASSWORD` activates that account, its creator dashboard links to `/backstage`, where it
can grant or remove creator access and view metadata-only model usage. Backstage operations are enforced
by the separate `BACKSTAGE_ADMIN` server role; ordinary creators cannot call those APIs.

```text
GET   /api/backstage/users?query=
PATCH /api/backstage/users/{userId}/creator-access
GET   /api/backstage/metrics
```

## Player APIs

```text
GET  /api/health
POST /api/auth/register
POST /api/auth/login
POST /api/auth/visitor
GET  /api/auth/me
POST /api/auth/logout
POST /api/auth/password/forgot
POST /api/auth/password/reset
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

The visitor endpoint creates a guest identity and database-backed cookie session. Registration upgrades
the current guest in place when present, hashes new passwords with Argon2id, and rotates the session.
Existing BCrypt hashes remain accepted during migration. Registration never grants creator access; `creator_activated` must be managed
separately.

Game creation requires a client-generated UUID in `clientRequestId`, and commands require one in
`commandId`. Retrying the same creation or command ID with the same payload replays current server
state without repeating side effects; reusing an ID with a different payload is rejected.

Message requests require a client-generated UUID in `clientTurnId`. The backend commits a `PENDING`
turn before calling the model, then verifies the game context revision before completing it. Reusing
the same client ID replays a completed response, reports an active attempt, or retries a failed/expired
attempt. Only one turn may be pending in a game. `PENDING` attempts expire after
`LLM_TURN_LEASE_SECONDS`; each retry receives a separate server attempt UUID so a late response cannot
complete a newer attempt.

A retry deliberately recompiles against the latest authorized game state. The persisted player-message
input context is replaced with that retry snapshot. Turn status includes an ordered `attempts` ledger;
each attempt retains its server UUID, context revision, status, timestamps, provider response ID, and
safe failure/correlation fields.
The single-character conversation GET is read-only and returns 404 until a conversation has been created
by a message or import; use the conversation-list endpoint to load all existing transcripts.

The dialogue response schema rejects bookkeeping references to facts or sources outside the authorized
prompt context. This validation protects persisted facts and citations; it cannot prove that every
natural-language statement in a model reply is true. Before rendering, the prompt budgeter removes whole
low-priority interview, retrieved-evidence, previously presented evidence, history, and memory records.
It never removes platform/mode policy, story/persona instructions, normalized facts/events, disclosure
constraints, current presented evidence, or the current player message. If that mandatory context still
exceeds `LLM_MAX_CONTEXT_CHARACTERS`, the request is rejected before a provider call.

OpenAI requests use implicit prompt caching with a stable `prompt_cache_key` derived from the prompt
version, immutable story version, dialogue mode, and character. `safety_identifier` is independently
derived from a hashed stable player identifier; game IDs are never used for provider safety identity.
Responses persist cached-input and cache-write token counts so completed idempotent turns report accurate
usage when replayed. PostgreSQL remains the conversation source of truth; requests do not use
`previous_response_id`.

Game sessions currently treat `SOLVED` and `ABANDONED` as terminal for interviews.

An LLM reply can solve a case by confession only when all three checks pass: the responding character is
the configured culprit, the structured intent is `CONFESS`, and the story's backend-evaluated
`solution.confessionCondition` matches the current game state. The reply must also contain a non-denied,
first-person admission matching configured action and victim terms. Missing or unsupported confession
conditions fail closed.

Dialogue failures return stable codes: `MODEL_OUTPUT_INVALID`, `LLM_PROVIDER_ERROR`, and
`COMPLETION_ERROR`. Persistence conflicts use `DATA_CONFLICT`, malformed/invalid requests use
`INVALID_REQUEST`, and unhandled failures use `INTERNAL_ERROR`. Internal exception text is logged only on
the server; public failures include an `errorId` correlation UUID. Failed turn status exposes the same
safe message and correlation UUID. Provider calls are not automatically retried; the client retries a
failed turn with the same `clientTurnId`. In `ChatResponse`, `shouldCompact` means that conversation memory
was compacted while completing that turn, not that the client should compact its own transcript.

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

Guests, players, and creators share the `users` table. Every identity can play; `creator_activated` controls access to creator endpoints. Login sets a revocable opaque `HttpOnly` cookie whose SHA-256 hash is stored in `auth_sessions`. CSRF tokens protect state-changing browser requests.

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

The database integration tests use Testcontainers and require Docker. They start a fresh PostgreSQL
container and Spring context for each test class, including checks against the real Flyway schema.
Provider-contract tests use a localhost HTTP server and never contact an external model.

Live dialogue behavior evaluation is opt-in because it consumes model tokens and can be
non-deterministic:

```bash
RUN_LLM_EVALS=true OPENAI_API_KEY=... OPENAI_MODEL=... sh mvnw test \
  -Dtest=DialogueBehaviorEvalTest
```
