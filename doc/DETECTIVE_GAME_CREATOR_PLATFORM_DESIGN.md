# Detective Game Platform Design Plan

## 1. Goal

Refactor the current detective game into a platform with two parts:

- **Player app:** React + TypeScript + Vite
- **Backend:** Java + Spring Boot
- **Creator dashboard:** React + TypeScript

Creators should be able to build their own detective stories without requiring Java code changes.

The backend should provide a generic game engine, while each story is stored as data.

Core rule:

> Creating a new story should not require adding new Java classes or recompiling the backend.

---

## 2. High-Level Architecture

```text
                ┌─────────────────────┐
                │   Creator Dashboard │
                │ React + TypeScript  │
                └──────────┬──────────┘
                           │
                           │ REST API
                           ▼
┌──────────────────────────────────────────────┐
│             Java Spring Boot Backend         │
│                                              │
│  Story Management                           │
│  Game Session Engine                        │
│  Rule / Trigger Engine                      │
│  LLM Integration                            │
│  Conversation Memory                        │
│  Persistence                                │
└───────────┬──────────────────────┬───────────┘
            │                      │
            │                      │
            ▼                      ▼
      PostgreSQL               LLM Provider
            ▲
            │
            │ REST API
            │
┌───────────┴──────────┐
│     Player App       │
│ React + TypeScript   │
└──────────────────────┘
```

---

## 3. Repository Structure

```text
detective-game/
├── frontend/
│   ├── player/
│   └── creator/
│
├── backend/
│   └── src/main/java/com/example/detective/
│       ├── controller/
│       ├── service/
│       ├── repository/
│       ├── model/
│       ├── dto/
│       ├── game/
│       ├── llm/
│       ├── config/
│       └── exception/
│
├── docs/
└── README.md
```

The frontend may also be one React app with separate player and creator routes if that is easier initially.

---

## 4. Backend Responsibilities

The Java backend should be the source of truth for:

- Story definitions
- Characters
- Timeline events
- Facts
- Evidence
- Rules
- Game sessions
- Discovered facts/evidence
- Conversation history
- LLM prompts
- Trigger evaluation
- Game progression

The frontend should only:

- Render the UI
- Collect user input
- Display game state
- Display creator tools
- Call backend APIs

Do not keep important hidden story logic in React.

---

## 5. Core Story Concepts

Use a small set of generic concepts.

### Story

The overall detective case.

### Character

A suspect, witness, victim, investigator, or other person.

### Timeline Event

Something that happened at a specific time.

Example:

```text
Alice visits locksmith at 9:05 PM
```

### Fact

An atomic piece of story truth.

Example:

```text
alice_copied_key
```

Meaning:

```text
Alice copied the victim's house key.
```

### Evidence

Something visible to the player.

Examples:

```text
Locksmith receipt
Security photo
Police report
Key mold
```

### Game Event

Something that happens during gameplay.

Example:

```text
Police search Alice's house
```

### Rule

A condition that causes one or more actions.

Example:

```text
IF
    fact alice_copied_key discovered
AND
    locksmith_receipt discovered

THEN
    trigger police search
    unlock key mold
```

---

## 6. Creator Dashboard

The creator dashboard should provide several simple editors.

### Story Editor

Creators enter:

- Title
- Description
- Intro
- Ending / solution

---

### Character Editor

Each character can have:

- Name
- Public description
- Personality
- Hidden background
- Facts they know
- Facts they may reveal

---

### Multi-Person Timeline

Use one horizontal timeline per character.

Example:

```text
TIME        8 PM       9 PM       10 PM      11 PM
---------------------------------------------------

Alice       Home ------ Locksmith ---- Bar --------

Bob         Office -------- Crime Scene -----------

Victim      Dinner -------- Home ----- Murder -----
```

Each timeline item becomes a `timeline_event`.

---

### Evidence Editor

Creators can create evidence one by one.

Each evidence item may have:

- Title
- Description
- Type
- Image/file
- Related facts
- Whether it is visible initially

---

### Story Logic Graph

Allow creators to visually connect:

```text
Fact
Evidence
Event
State
```

Example:

```text
[Alice copied key]
        |
       AND
        |
[Locksmith receipt]
        |
        v
[Police search Alice's home]
        |
        v
[Unlock key mold]
```

The graph should save generic rules to the database.

The Java backend should not contain story-specific methods such as:

```text
unlockEvidence3()
```

---

## 7. Java Backend Design

Use a conventional Spring Boot structure.

```text
controller/
service/
repository/
model/
dto/
game/
llm/
```

### Controllers

Examples:

```text
StoryController
CreatorController
GameController
ChatController
EvidenceController
```

Controllers should be thin.

---

### Services

Examples:

```text
StoryService
GameSessionService
ChatService
EvidenceService
CreatorService
```

Services contain application logic.

---

### Repositories

Use Spring Data JPA.

Examples:

```text
StoryRepository
CharacterRepository
FactRepository
EvidenceRepository
GameSessionRepository
MessageRepository
```

---

### Game Engine

Keep generic game rules in:

```text
game/
├── RuleEngine.java
├── ConditionEvaluator.java
├── ActionExecutor.java
├── GameState.java
└── GameEvent.java
```

The engine reads creator-defined rules and evaluates them.

Example flow:

```text
new fact discovered
      |
      v
RuleEngine checks affected rules
      |
      v
conditions satisfied?
      |
      v
execute actions
      |
      +--> unlock evidence
      +--> trigger event
      +--> change state
```

---

## 8. LLM Design

Create a generic interface:

```java
public interface LlmClient {
    LlmResponse generate(LlmRequest request);
}
```

Keep provider-specific code inside:

```text
llm/
```

Possible implementations:

```text
OpenAiLlmClient
MockLlmClient
```

Do not let controllers or game rules depend directly on a specific provider.

---

## 9. Conversation Processing

When the player talks to a character:

```text
Player message
      |
      v
ChatController
      |
      v
ChatService
      |
      +--> load character
      +--> load relevant facts
      +--> load conversation summary
      +--> load recent messages
      +--> build prompt
      |
      v
LLM
      |
      v
structured response
      |
      +--> character reply
      +--> discovered fact IDs
      |
      v
RuleEngine
      |
      v
updated game state
```

The LLM should return structured information.

Example:

```json
{
  "reply": "Fine. I copied the key two weeks ago.",
  "facts": [
    "alice_copied_key"
  ]
}
```

The Java backend then validates and records the fact.

---

## 10. SQL Tables

Keep the first version relatively small.

### Story Authoring Tables

```text
users
stories
story_versions
characters
locations
timeline_events
facts
character_facts
evidence
evidence_facts
rules
rule_actions
```

---

### Runtime Tables

```text
game_sessions
session_facts
session_evidence
session_events
conversations
messages
conversation_summaries
```

---

## 11. Important Table Relationships

```text
stories
   |
   v
story_versions
   |
   +--> characters
   +--> facts
   +--> evidence
   +--> timeline_events
   +--> rules
```

Characters know facts through:

```text
character_facts
```

Evidence can support facts through:

```text
evidence_facts
```

---

## 12. Example Rule Storage

Use normal SQL columns for common metadata and `JSONB` for flexible conditions.

Example `rules` row:

```text
id
story_version_id
name
condition_json
enabled
```

Example condition:

```json
{
  "type": "AND",
  "conditions": [
    {
      "type": "FACT_DISCOVERED",
      "factId": 17
    },
    {
      "type": "EVIDENCE_DISCOVERED",
      "evidenceId": 31
    }
  ]
}
```

Actions can be stored in `rule_actions`.

Example:

```text
rule_id = 12
action_type = UNLOCK_EVIDENCE
target_id = 44
```

---

## 13. Token Usage Optimization

Do not send the whole story to the LLM every turn.

Build each prompt from only relevant context.

Recommended prompt contents:

```text
Character identity/personality
+
facts this character knows
+
currently relevant discovered evidence
+
conversation summary
+
last few messages
+
latest player message
```

Avoid:

```text
entire story
+ all characters
+ all evidence
+ full timeline
+ entire conversation history
```

---

## 14. Character Knowledge Filtering

Use `character_facts`.

Example:

```text
Alice knows:
- alice_copied_key
- alice_argument_with_victim
- bob_was_at_bar
```

When talking to Alice, only retrieve facts Alice is allowed to know.

This reduces token usage and helps prevent the LLM from leaking information.

---

## 15. Conversation Memory

Store full conversation history in SQL.

Do not send all previous messages every turn.

Instead use:

```text
conversation summary
+
recent 6-12 messages
```

Example:

```text
SUMMARY

Alice originally claimed she stayed at the bar all evening.
The player showed the locksmith receipt.
Alice admitted visiting the locksmith but has not explained why.

RECENT

Player: What did you duplicate?
Alice: Why does that matter?
```

Periodically update the summary.

Important facts should still be stored separately in `session_facts`, so summarization cannot accidentally erase game state.

---

## 16. Context Retrieval

Start with structured relationships instead of full RAG.

Use:

```text
current character
      |
      v
character_facts
      |
      v
related evidence
      |
      v
related timeline events
```

This story graph already tells the backend what is relevant.

Embeddings/vector search can be added later if semantic retrieval becomes necessary.

Do not add it in the first version unless needed.

---

## 17. API Examples

### Start Game

```http
POST /api/games
```

### Get Game State

```http
GET /api/games/{gameId}
```

### Talk to Character

```http
POST /api/games/{gameId}/characters/{characterId}/messages
```

### Get Evidence

```http
GET /api/games/{gameId}/evidence
```

### Creator: Create Story

```http
POST /api/creator/stories
```

### Creator: Add Character

```http
POST /api/creator/stories/{storyId}/characters
```

### Creator: Add Evidence

```http
POST /api/creator/stories/{storyId}/evidence
```

### Creator: Add Rule

```http
POST /api/creator/stories/{storyId}/rules
```

---

## 18. Migration From Current TypeScript Backend Logic

Do not rewrite everything at once.

### Phase 1

Separate the current repository into:

```text
frontend/
backend/
```

Keep the existing React UI working.

---

### Phase 2

Create Spring Boot backend.

Implement:

```text
GET /api/health
POST /api/games
GET /api/games/{id}
```

Connect React to Spring.

---

### Phase 3

Move game session state to Java.

Move:

```text
game progress
evidence state
discovered facts
events
```

---

### Phase 4

Move LLM calls to Java.

Remove:

```text
LLM API key
LLM request code
character prompts
```

from the frontend.

---

### Phase 5

Replace story-specific logic with generic rules.

Remove code such as:

```text
if message contains "key"
unlock evidence 3
```

Replace it with:

```text
facts
rules
actions
RuleEngine
```

---

### Phase 6

Add creator dashboard.

Start with:

```text
story editor
character editor
evidence editor
timeline editor
basic rule editor
```

The visual graph can be improved later.

---

## 19. Initial Technology Stack

### Frontend

```text
React
TypeScript
Vite
```

### Backend

```text
Java 21+
Spring Boot
Spring Web
Spring Data JPA
Spring Validation
PostgreSQL
Jackson
JUnit 5
Mockito
```

### LLM

Use one provider first behind `LlmClient`.

Do not add multiple providers until needed.

---

## 20. Things Not Needed Yet

Avoid adding unnecessary complexity in the first version:

```text
Kafka
Redis
Microservices
Kubernetes
Multiple databases
Vector database
Complex event sourcing
```

A single Spring Boot application + PostgreSQL + React frontend is enough.

---

## 21. Final Architecture Rule

Java should know things like:

```text
Fact
Evidence
Rule
Condition
Action
Character
Timeline Event
Game Session
```

Java should not know things like:

```text
Alice copied the key
Bob lied about the bar
Evidence 3 unlocks after talking about locksmith
```

Those belong to creator-defined story data.

That separation is what allows the platform to support many different detective stories without continuously rewriting the backend.
