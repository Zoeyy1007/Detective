# Detective creator dashboard

Independent Vinext/React authoring client for the Java API. PostgreSQL is the source of truth; the creator does not persist story documents in browser storage.

```powershell
npm install
Copy-Item .env.example .env.local
npm run dev
```

Published versions are read-only. Use **Create editable draft**, save the draft, and publish after backend validation succeeds.

Creating a story requires only a name. Names may repeat; PostgreSQL assigns the unique story UUID and the backend generates compatibility identifiers that are not exposed in the creator UI.

The timeline editor starts from month, day, and year dropdowns and renders one draggable horizontal lane per character. Click a lane to create a timed location entry, choose exact 24-hour start/end times, and select every person participating in or affected by the activity. One shared event is rendered on every selected lane. Event widths and the ten-minute/hour grid share the same scale, with controls for 100%, 125%, and 150% zoom. Start/end times, the one-minute minimum duration, participant references, locations, visibility, and character knowledge are persisted and validated by the Java API.

The separate Events tab records earlier events that have a known date but may not have an exact time. These records are grouped by date, ordered by time when one is known, and do not appear on the precise visual timeline. Both timeline and earlier events distinguish people involved from people who know what happened. Visibility controls whether an event is searchable at game start, while each knowing character can independently conceal it with a required personal cover story. Both event kinds are available as discovery conditions in the Game state editor.

Characters can be witnesses, suspects, a single victim, or a custom relationship. Character and public-fact relationship keys are generated internally and are not author inputs. The Public facts tab is starting/searchable knowledge: creators enter a title, optional description, and related characters. Evidence also selects related characters from its own editor.

The Relationships tab shows a directed character-by-character matrix. Each off-diagonal cell says whether its row character knows its column character; opening a cell edits both directions independently. Labels and views must be safe to reveal. Secret detail is linked through an existing private fact, which keeps that character's fact reveal condition; event links are separate. Only known outgoing relationships enter the speaking character's dialogue context.

The creator app opens on an email/password login page. It sends the resulting bearer token to the Java API, lists the signed-in creator's stories plus bundled samples, and saves all authoring sections to the normalized PostgreSQL schema. Bundled samples are read-only unless the signed-in account owns them.

The Game state tab uses a custom fixed-level tree without React Flow. Every story begins with state 1. A creator can add up to ten children beneath each node, delete any non-root leaf, click any node to open its detail view, and select the evidence unlocked by that state. Each incoming transition requires an event-discovery condition, a character-and-keyword asked-about condition, or both; when both are configured they are alternatives. The tree supports horizontal and vertical panning when it grows beyond the viewport.
