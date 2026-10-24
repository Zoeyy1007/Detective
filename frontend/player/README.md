# Detective Player

The root route automatically creates or resumes a guest identity through a secure backend cookie. Guests can play immediately, then create an email/password account without losing their game sessions because the backend upgrades the same internal user ID. Existing accounts can sign in, and the secondary creator-login link opens the separate story workshop.

Independent React + TypeScript player for the Java platform API.

```powershell
npm install
npm run dev
```

Start PostgreSQL and the Java backend first. The browser uses `NEXT_PUBLIC_BACKEND_API_URL`; the thin same-origin chat proxy uses `BACKEND_API_URL`. Both default to `http://localhost:8080`.

Evidence, facts, status, events, interview messages, and summaries live in PostgreSQL. The player lists those sessions from the backend, so registered users can rediscover progress on another device. Conversations are restored from the server; browser transcript copies are caches. Workspace preferences and notes are cached per game. Earlier browser-only saves remain in local storage but are not automatically imported into another game. Investigator notes, layout preferences, and performance metrics remain device-local.

The player generates a UUID for each submitted dialogue turn and persists an unresolved turn locally.
Retries reuse that UUID, allowing the backend to replay completed results without another model call.
On reload, the player checks the backend turn-status endpoint before deciding whether the saved question
is still processing, failed and retryable, or already completed.

The library loads published cases from `GET /api/stories`; no frontend rebuild is required after publication.
Opening a case creates or resumes an owned game and fetches `GET /api/games/{gameId}/story`, preserving
the game's original version. Evidence titles and bodies come only from the discovered-evidence endpoint.
The player bundle contains no generated story catalogue, keyword unlock rules, private prompts, or solutions.
