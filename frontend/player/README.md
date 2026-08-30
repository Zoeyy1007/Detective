# Detective Player

The root route is the player email/password login. Authentication is handled by the Java backend with a database-backed bearer session; after login, game sessions and progress are owned by that user. The secondary creator-login link opens the separate story workshop.

Independent React + TypeScript player for the Java platform API.

```powershell
npm install
npm run dev
```

Start PostgreSQL and the Java backend first. The browser uses `NEXT_PUBLIC_BACKEND_API_URL`; the thin same-origin chat proxy uses `BACKEND_API_URL`. Both default to `http://localhost:8080`.

Evidence, facts, status, events, interview messages, and summaries live in PostgreSQL. Existing device-local interviews are imported once when a Java session has no conversations. Browser transcript copies are compatibility caches, not authority. Investigator notes, layout preferences, and performance metrics remain device-local.

The source story packages live under `backend/src/main/resources/story-packages`. `npm run prepare:case` emits only client-safe menu metadata. Prompts, evidence bodies, demo replies, and solution data remain in Java/PostgreSQL.
