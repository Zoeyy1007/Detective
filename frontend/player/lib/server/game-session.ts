import type { GameCommand, GameState } from "../game-api";

function backendUrl() {
  return (process.env.BACKEND_API_URL || process.env.NEXT_PUBLIC_BACKEND_API_URL || "http://localhost:8080").replace(/\/+$/, "");
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await fetch(`${backendUrl()}${path}`, {
    ...init,
    headers: init?.body ? { "Content-Type": "application/json", ...init.headers } : init?.headers,
  });
  const data = await response.json() as T & { message?: string; error?: string };
  if (!response.ok) {
    throw new Error(data.message || data.error || `Game service returned HTTP ${response.status}.`);
  }
  return data;
}

export function loadGameSession(gameId: string) {
  return request<GameState>(`/api/games/${encodeURIComponent(gameId)}`);
}

export function updateGameSession(gameId: string, command: GameCommand) {
  return request<GameState>(`/api/games/${encodeURIComponent(gameId)}/commands`, {
    method: "POST",
    body: JSON.stringify(command),
  });
}
