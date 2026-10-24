import { toStory, type StoryId, type StoryDetail, type StorySummary } from "./game-data";

export type GameEvent = {
  id: string;
  key: string;
  type: string;
  payload: Record<string, unknown>;
  occurredAt: string;
};

export type GameState = {
  id: string;
  storyId: StoryId;
  storyVersionId: string;
  storyVersion: number;
  status: "ACTIVE" | "SOLVED" | "ABANDONED";
  caseSolved: boolean;
  archiveUnlocked: boolean;
  unlockThreshold: number;
  totalEvidence: number;
  unlockedEvidence: string[];
  discoveredFacts: string[];
  events: GameEvent[];
  newlyUnlocked: string[];
  startedAt: string;
  completedAt?: string | null;
  updatedAt: string;
};

export type DiscoveredEvidence = {
  id: string;
  evidenceId: string;
  title: string;
  description?: string | null;
  type?: string | null;
  category: 'TESTIMONY' | 'RECORD';
  contentMarkdown?: string | null;
  fileUrl?: string | null;
  sourceType?: string | null;
  sourceKey?: string | null;
  discoveredAt: string;
};

export type GameCommand = {
  commandId?: string;
  action: "OPEN_CHARACTER" | "UNLOCK_ARCHIVE" | "ABANDON_GAME";
  characterId?: string;
};

export type ConversationMessage = {
  id: string;
  role: "PLAYER" | "CHARACTER" | "SYSTEM";
  content: string;
  presentedEvidenceKey?: string | null;
  structuredResponse: Record<string, unknown>;
  model?: string | null;
  promptTokens?: number | null;
  completionTokens?: number | null;
  createdAt: string;
};

export type Conversation = {
  id: string;
  characterId: string;
  characterName: string;
  status: string;
  messages: ConversationMessage[];
  summary: Record<string, unknown>;
};

export type ChatResult = {
  turnId: string;
  clientTurnId: string;
  replayed: boolean;
  reply: string;
  demo: boolean;
  solved: boolean;
  shouldCompact: boolean;
  usage: { promptTokens: number; completionTokens: number; totalTokens: number; cacheHitTokens: number; cacheMissTokens: number; cacheWriteTokens: number };
  providerMs: number;
  retrievalMs: number;
  retrievedEvidenceIds: string[];
  conversation: Conversation;
  gameState: GameState;
};

export type DialogueTurnStatus = {
  turnId: string;
  clientTurnId: string;
  status: "PENDING" | "COMPLETED" | "FAILED";
  attemptCount: number;
  failureCode?: string | null;
  failureMessage?: string | null;
  errorId?: string | null;
  processingStartedAt: string;
  completedAt?: string | null;
  failedAt?: string | null;
  attempts: Array<{
    attemptId: string;
    attemptNumber: number;
    expectedContextRevision: number;
    status: "PENDING" | "COMPLETED" | "FAILED";
    failureCode?: string | null;
    failureMessage?: string | null;
    errorId?: string | null;
    providerResponseId?: string | null;
    processingStartedAt: string;
    completedAt?: string | null;
    failedAt?: string | null;
  }>;
};

export class GameApiError extends Error {
  constructor(
    message: string,
    readonly status: number,
    readonly code?: string,
    readonly turnId?: string,
    readonly errorId?: string,
  ) {
    super(message);
  }
}

const backendUrl = (
  process.env.BACKEND_API_URL
  || process.env.NEXT_PUBLIC_BACKEND_API_URL
  || "http://localhost:8080"
).replace(/\/+$/, "");
let csrfTokenPromise: Promise<string> | null = null;

export type AuthUser = {
  userId: string;
  email: string | null;
  displayName: string;
  guest: boolean;
  creatorActivated: boolean;
};

export async function getCsrfToken() {
  csrfTokenPromise ??= fetch(`${backendUrl}/api/auth/csrf`, {
    credentials: "include",
  }).then(async (response) => {
    if (!response.ok) throw new GameApiError("Could not initialize browser security.", response.status);
    const body = await response.json() as { token: string };
    return body.token;
  }).catch((error) => {
    csrfTokenPromise = null;
    throw error;
  });
  return csrfTokenPromise;
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const method = (init?.method || "GET").toUpperCase();
  const suppliedHeaders = new Headers(init?.headers);
  const csrfToken = method === "GET" || method === "HEAD" || method === "OPTIONS" || suppliedHeaders.has("X-XSRF-TOKEN")
    ? null
    : await getCsrfToken();
  const response = await fetch(`${backendUrl}${path}`, {
    ...init,
    credentials: "include",
    headers: {
      ...(init?.body ? { "Content-Type": "application/json" } : {}),
      ...(csrfToken ? { "X-XSRF-TOKEN": csrfToken } : {}),
      ...init?.headers,
    },
  });
  const text = await response.text();
  let data: T & {
    message?: string;
    error?: string;
    code?: string;
    turnId?: string;
    errorId?: string;
  };
  try {
    data = (text ? JSON.parse(text) : {}) as typeof data;
  } catch {
    throw new GameApiError(
      "The game service returned an invalid response.",
      response.ok ? 502 : response.status,
      "INVALID_UPSTREAM_RESPONSE",
    );
  }
  if (!response.ok) {
    throw new GameApiError(
      data.message || data.error || `Game service returned HTTP ${response.status}.`,
      response.status,
      data.code,
      data.turnId,
      data.errorId,
    );
  }
  return data;
}

export async function login(email: string, password: string): Promise<AuthUser> {
  return request<AuthUser>("/api/auth/login", {
    method: "POST",
    body: JSON.stringify({ email, password, portal: "PLAYER" }),
  });
}

export async function register(email: string, displayName: string, password: string): Promise<AuthUser> {
  return request<AuthUser>("/api/auth/register", {
    method: "POST",
    body: JSON.stringify({ email, displayName, password }),
  });
}

export const currentUser = () => request<AuthUser>("/api/auth/me");

export async function ensureVisitor(): Promise<AuthUser> {
  try {
    return await currentUser();
  } catch (error) {
    if (!(error instanceof GameApiError) || error.status !== 401) throw error;
    return request<AuthUser>("/api/auth/visitor", { method: "POST" });
  }
}

export async function logout() {
  await request<void>("/api/auth/logout", { method: "POST" });
}

export async function requestPasswordReset(email: string) {
  return request<void>("/api/auth/password/forgot", {
    method: "POST",
    body: JSON.stringify({ email }),
  });
}

export async function resetPassword(token: string, password: string) {
  return request<void>("/api/auth/password/reset", {
    method: "POST",
    body: JSON.stringify({ token, password }),
  });
}

export async function createGame(storyId: StoryId) {
  const storageKey = `detective-create-request:${storyId}`;
  const existing = typeof window === "undefined" ? null : window.localStorage.getItem(storageKey);
  const clientRequestId = existing || crypto.randomUUID();
  if (typeof window !== "undefined") window.localStorage.setItem(storageKey, clientRequestId);
  const game = await request<GameState>("/api/games", {
    method: "POST",
    body: JSON.stringify({ storyId, clientRequestId }),
  });
  if (typeof window !== "undefined") window.localStorage.removeItem(storageKey);
  return game;
}

export function listGames() {
  return request<GameState[]>("/api/games");
}

export function listStories() {
  return request<StorySummary[]>("/api/stories");
}

export async function getPublishedStory(storyId: StoryId) {
  return toStory(await request<StoryDetail>(`/api/stories/${encodeURIComponent(storyId)}`));
}

export async function getGameStory(gameId: string) {
  return toStory(await request<StoryDetail>(`/api/games/${encodeURIComponent(gameId)}/story`));
}

export async function loadPlayableCase(storyId: StoryId | null, preferredGameId?: string | null) {
  const games = await listGames();
  const preferred = games.find((game) => game.id === preferredGameId && game.status !== "ABANDONED"
    && (!storyId || game.storyId === storyId));
  const slug = storyId || preferred?.storyId || (await listStories())[0]?.slug;
  if (!slug) throw new Error("No published cases are available yet.");
  const game = preferred
    || games.find((candidate) => candidate.storyId === slug && candidate.status !== "ABANDONED")
    || await createGame(slug);
  const [story, evidence, conversations] = await Promise.all([
    getGameStory(game.id), getDiscoveredEvidence(game.id), getConversations(game.id),
  ]);
  return { story, game, evidence, conversations };
}

export function getGame(gameId: string) {
  return request<GameState>(`/api/games/${encodeURIComponent(gameId)}`);
}

export function applyGameCommand(gameId: string, command: GameCommand) {
  return request<GameState>(`/api/games/${encodeURIComponent(gameId)}/commands`, {
    method: "POST",
    body: JSON.stringify({ ...command, commandId: command.commandId || crypto.randomUUID() }),
  });
}

export function getDiscoveredEvidence(gameId: string) {
  return request<DiscoveredEvidence[]>(`/api/games/${encodeURIComponent(gameId)}/evidence`);
}

export function getConversations(gameId: string) {
  return request<Conversation[]>(`/api/games/${encodeURIComponent(gameId)}/conversations`);
}

export function getDialogueTurnStatus(gameId: string, clientTurnId: string) {
  return request<DialogueTurnStatus>(
    `/api/games/${encodeURIComponent(gameId)}/turns/${encodeURIComponent(clientTurnId)}`,
  );
}

export function importConversations(gameId: string, conversations: Array<{
  characterId: string;
  messages: Array<{ role: "user" | "assistant"; content: string }>;
}>) {
  return request<Conversation[]>(`/api/games/${encodeURIComponent(gameId)}/conversations/import`, {
    method: "POST",
    body: JSON.stringify({ conversations }),
  });
}

export function sendCharacterMessage(
  gameId: string,
  characterId: string,
  message: string,
  clientTurnId: string,
  presentedEvidenceKey?: string | null,
  forwardedHeaders?: HeadersInit,
) {
  return request<ChatResult>(`/api/games/${encodeURIComponent(gameId)}/characters/${encodeURIComponent(characterId)}/messages`, {
    method: "POST",
    headers: forwardedHeaders,
    body: JSON.stringify({ message, presentedEvidenceKey, clientTurnId }),
  });
}
