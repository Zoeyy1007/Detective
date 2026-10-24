# Detective Game Platform

The original TypeScript game is now separated into two independent frontends and a Java platform backend, following [`doc/DETECTIVE_GAME_CREATOR_PLATFORM_DESIGN.md`](doc/DETECTIVE_GAME_CREATOR_PLATFORM_DESIGN.md).

## Repository layout

```text
frontend/
  player/   React + TypeScript player
  creator/  React + TypeScript creator dashboard

backend/    Java 21 + Spring Boot + PostgreSQL
docs/       Supporting architecture documents
doc/        Platform design plan
```

## Implemented design phases

Design phases 1–6 are implemented:

- PostgreSQL owns authored versions, runtime state, evidence, facts, events, and conversations.
- The Java backend owns LLM requests, prompt construction, structured fact validation, conversation summaries, and confession resolution.
- A generic JSON condition/action engine replaces story-specific unlock code.
- The player-aligned creator dashboard edits draft story versions, characters, facts, evidence, visual person-lane timelines, and rules.
- Published story versions are immutable; the creator clones them into a new draft before editing.

## Run locally

Start PostgreSQL and Java:

```powershell
docker compose up -d postgres
cd backend
$env:SYSTEM_TESTING_PASSWORD="choose-a-local-password"
.\mvnw.cmd spring-boot:run
```

Start each frontend in its own terminal:

```powershell
cd frontend/player
npm install
npm run dev
```

```powershell
cd frontend/creator
npm install
npm run dev
```

The backend defaults to `http://localhost:8080`. Set the Java-only `OPENAI_API_KEY` (or `LLM_API_KEY`) to enable live model replies. Without a key, authored demo replies keep local development usable.

The player application is at `http://localhost:3000`; visitors can play immediately using a cookie-backed guest identity. Registration upgrades that identity in place and preserves its games. The creator login is at `http://localhost:3001`. For the migrated development data, use `system.testing@detective.local` with the password supplied through `SYSTEM_TESTING_PASSWORD`. Existing BCrypt hashes remain valid, while new passwords use Argon2id. Creator access must be activated separately.

The player library loads published cases from the backend without a frontend rebuild. Resumed games use their original published story version, and the browser receives evidence metadata and content only for discovered files.

Password-reset mail is disabled by default. For local email testing, start the bundled Mailpit service and set `AUTH_EMAIL_ENABLED=true`; captured messages appear at `http://localhost:8025`. Set `AUTH_COOKIE_SECURE=true` when serving the application over HTTPS.

Guests, players, and creators use one `users` table. Every identity may play, while `creator_activated` controls access to the workshop. Stories require `created_by_user_id`, game sessions require `player_user_id`, and revocable login tokens are represented by hashes in `auth_sessions`. Browser authentication uses HttpOnly cookies with CSRF protection.

## Validate

```powershell
cd backend
.\mvnw.cmd test

cd ..\frontend\player
npm run lint
npm test

cd ..\creator
npm run lint
npm run build
```

See [`backend/README.md`](backend/README.md) for API contracts and [`ARCHITECTURE_LIMITATIONS.md`](ARCHITECTURE_LIMITATIONS.md) for remaining production concerns.
