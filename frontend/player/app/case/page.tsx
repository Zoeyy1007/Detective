"use client";

import { CSSProperties, FormEvent, KeyboardEvent, PointerEvent as ReactPointerEvent, ReactNode, useCallback, useEffect, useRef, useState } from "react";
import Link from "next/link";
import { addUsageMetrics, freshUsageMetrics, type ProviderUsage, type UsageMetrics } from "../../lib/chat-memory";
import { applyGameCommand, createGame, ensureVisitor, GameApiError, getConversations, getCsrfToken, getDialogueTurnStatus, getDiscoveredEvidence, getGame, importConversations, listGames, type Conversation, type GameState } from "../../lib/game-api";
import { defaultStoryId, getStory, initialEvidenceFor, isStoryId, type Role, type RoleId, type Story, type StoryId } from "../../lib/game-data";
import { MAX_TELEMETRY_EVENTS, summarizeTelemetry, type ServerRequestTelemetry, type TelemetryEvent } from "../../lib/telemetry";
import { EvidencePicker } from "./evidence-picker";

type Message = {
  id: string;
  sender: "player" | "agent" | "system";
  text: string;
  time: string;
  presentedEvidenceKey?: string;
  presentedEvidenceTitle?: string;
};
type Conversations = Record<string, Message[]>;
type RecentTab = { kind: "role" | "evidence"; id: string };
type PendingTurn = {
  clientTurnId: string;
  gameId: string;
  roleId: RoleId;
  message: string;
  presentedEvidenceKey: string | null;
};
const ACTIVE_STORY_KEY = "detective-active-story";
const LEGACY_STORY_ONE_KEY = "greywick-case-gr01";
const saveKey = (storyId: StoryId) => `detective-save-${storyId}`;
const gameKey = (storyId: StoryId) => `detective-game-${storyId}`;
const metricsKey = (storyId: StoryId) => `detective-metrics-${storyId}`;
const PLAYER_NOTE_ID = "player-note";
const EMPTY_MESSAGES: Message[] = [];
const DEFAULT_NOTE = `# Investigator's Note

## Working theory

- **Suspect:**
- **Motive:**
- **Evidence:**

## Contradictions

Write freely here. This note supports **Markdown**.`;

const makeId = () => crypto.randomUUID();
const monotonicMilliseconds = () => performance.now();
const now = () => new Intl.DateTimeFormat("en", { hour: "2-digit", minute: "2-digit" }).format(new Date());

function freshConversations(story: Story): Conversations {
  return Object.fromEntries(story.roles.map((role) => [role.id, [{ id: `opening-${role.id}`, sender: "agent", text: role.opening, time: "OPEN" }]]));
}

type SavedCase = Partial<{
  storyId: StoryId;
  selectedRole: RoleId;
  conversations: Conversations;
  recents: RecentTab[];
  selectedEvidence: string | null;
  activeView: "chat" | "file";
  draft: string;
  noteContent: string;
  noteMode: "edit" | "preview";
  filePaneWidth: number;
  earlySolveReleased: number;
  achievementDismissed: boolean;
  usageMetrics: UsageMetrics;
  pendingTurn: PendingTurn | null;
}>;

function parseSave(value: string | null): SavedCase | null {
  if (!value) return null;
  try {
    const parsed = JSON.parse(value);
    return parsed && typeof parsed === "object" ? parsed as SavedCase : null;
  } catch {
    return null;
  }
}

function parseTelemetry(value: string | null): TelemetryEvent[] {
  if (!value) return [];
  try {
    const parsed = JSON.parse(value);
    return Array.isArray(parsed) ? parsed.slice(-MAX_TELEMETRY_EVENTS) as TelemetryEvent[] : [];
  } catch {
    return [];
  }
}

function mergeConversations(story: Story, current: SavedCase | null, legacy: SavedCase | null): Conversations {
  const defaults = freshConversations(story);
  return Object.fromEntries(story.roles.map((role) => {
    const currentThread = current?.conversations?.[role.id];
    const legacyThread = legacy?.conversations?.[role.id];
    const thread = (legacyThread?.length ?? 0) > (currentThread?.length ?? 0) ? legacyThread : currentThread;
    return [role.id, Array.isArray(thread) ? thread : defaults[role.id]];
  }));
}

function conversationsFromServer(story: Story, server: Conversation[]): Conversations {
  const defaults = freshConversations(story);
  const evidenceTitles = new Map(story.evidence.map((item) => [item.id, item.title]));
  for (const conversation of server) {
    if (!defaults[conversation.characterId]) continue;
    defaults[conversation.characterId] = conversation.messages.map((message) => ({
      id: message.id,
      sender: message.role === "PLAYER" ? "player" : message.role === "SYSTEM" ? "system" : "agent",
      text: message.content,
      time: new Intl.DateTimeFormat("en", { hour: "2-digit", minute: "2-digit" }).format(new Date(message.createdAt)),
      presentedEvidenceKey: message.presentedEvidenceKey || undefined,
      presentedEvidenceTitle: message.presentedEvidenceKey
        ? evidenceTitles.get(message.presentedEvidenceKey) || message.presentedEvidenceKey
        : undefined,
    }));
  }
  return defaults;
}

function preferPlayerText(current: unknown, legacy: unknown, fallback: string) {
  const currentText = typeof current === "string" ? current : "";
  const legacyText = typeof legacy === "string" ? legacy : "";
  if (!currentText || currentText === fallback) return legacyText || fallback;
  return currentText;
}

function preferUsageMetrics(current: SavedCase | null, legacy: SavedCase | null) {
  const requests = (metrics?: UsageMetrics) => (metrics?.chat?.requests ?? 0) + (metrics?.compaction?.requests ?? 0);
  return requests(legacy?.usageMetrics) > requests(current?.usageMetrics)
    ? legacy?.usageMetrics
    : current?.usageMetrics ?? legacy?.usageMetrics;
}

function addRecent(items: RecentTab[], next: RecentTab) {
  return [next, ...items.filter((item) => !(item.kind === next.kind && item.id === next.id))].slice(0, 7);
}

export default function Home() {
  const defaultStory = getStory(defaultStoryId);
  const [selectedStoryId, setSelectedStoryId] = useState<StoryId>(defaultStoryId);
  const [selectedRole, setSelectedRole] = useState<RoleId>(defaultStory.initialRoleId);
  const [conversations, setConversations] = useState<Conversations>(() => freshConversations(defaultStory));
  const [discovered, setDiscovered] = useState<string[]>(() => initialEvidenceFor(defaultStoryId));
  const [selectedEvidence, setSelectedEvidence] = useState<string | null>(null);
  const [selectedPresentationKey, setSelectedPresentationKey] = useState<string | null>(null);
  const [recents, setRecents] = useState<RecentTab[]>([
    { kind: "role", id: defaultStory.initialRoleId },
    { kind: "role", id: "case-assistant" },
  ]);
  const [query, setQuery] = useState("");
  const [draft, setDraft] = useState("");
  const [sending, setSending] = useState(false);
  const [toast, setToast] = useState<string | null>(null);
  const [compact, setCompact] = useState(false);
  const [activeView, setActiveView] = useState<"chat" | "file">("chat");
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [hydrated, setHydrated] = useState(false);
  const [demoMode, setDemoMode] = useState(false);
  const [noteContent, setNoteContent] = useState(DEFAULT_NOTE);
  const [noteMode, setNoteMode] = useState<"edit" | "preview">("edit");
  const [filePaneWidth, setFilePaneWidth] = useState(440);
  const [caseSolved, setCaseSolved] = useState(false);
  const [archiveUnlocked, setArchiveUnlocked] = useState(false);
  const [earlySolveReleased, setEarlySolveReleased] = useState(0);
  const [achievementDismissed, setAchievementDismissed] = useState(false);
  const [gameId, setGameId] = useState<string | null>(null);
  const [evidenceContents, setEvidenceContents] = useState<Record<string, string>>({});
  const [usageMetrics, setUsageMetrics] = useState<UsageMetrics>(freshUsageMetrics);
  const [telemetryEvents, setTelemetryEvents] = useState<TelemetryEvent[]>([]);
  const [metricsOpen, setMetricsOpen] = useState(false);
  const messagesEnd = useRef<HTMLDivElement>(null);
  const workbench = useRef<HTMLElement>(null);
  const [pendingTurn, setPendingTurn] = useState<PendingTurn | null>(null);

  const story = getStory(selectedStoryId);
  const roles = story.roles;
  const evidenceRules = story.evidence;
  const archiveUnlockThreshold = Math.ceil(evidenceRules.length * 0.6);
  const role = roles.find((item) => item.id === selectedRole) ?? roles[0];
  const roleMessages = conversations[selectedRole] ?? EMPTY_MESSAGES;
  const availablePresentationEvidence = evidenceRules
    .filter((item) => discovered.includes(item.id))
    .map((item) => ({ key: item.id, title: item.title }));
  const previouslyPresentedKeys = new Set(roleMessages
    .map((message) => message.presentedEvidenceKey)
    .filter((key): key is string => Boolean(key)));
  const selectedRule = selectedEvidence ? evidenceRules.find((item) => item.id === selectedEvidence) : undefined;
  const selectedFile = selectedEvidence === PLAYER_NOTE_ID
    ? { id: PLAYER_NOTE_ID, title: "Investigator Note.md", group: "Player note", content: noteContent, editable: true }
    : selectedRule
      ? { ...selectedRule, content: evidenceContents[selectedRule.id] ?? "Loading authorized evidence…", editable: false }
      : undefined;
  const metricsSummary = summarizeTelemetry(telemetryEvents);

  const applyProgress = useCallback((data: GameState, notify = true) => {
    if (data.storyId !== selectedStoryId) return;
    const activeEvidence = getStory(selectedStoryId).evidence;
    setDiscovered(data.unlockedEvidence);
    setArchiveUnlocked(data.archiveUnlocked);
    setCaseSolved((current) => {
      if (data.caseSolved && !current) {
        setEarlySolveReleased(activeEvidence.length - data.unlockedEvidence.length);
        setAchievementDismissed(false);
      }
      return data.caseSolved;
    });
    if (notify && data.newlyUnlocked?.length) {
      const first = activeEvidence.find((item) => item.id === data.newlyUnlocked![0]);
      setToast(data.newlyUnlocked.length === 1 ? `New evidence found: ${first?.title}` : `${data.newlyUnlocked.length} new evidence files found`);
    }
  }, [selectedStoryId]);

  useEffect(() => {
    const media = window.matchMedia("(max-width: 900px)");
    const update = () => setCompact(media.matches);
    update();
    media.addEventListener("change", update);

    const hydrationTimer = window.setTimeout(() => { void (async () => {
      await ensureVisitor();
      const requestedStoryId = new URLSearchParams(window.location.search).get("story");
      const activeStoryId = localStorage.getItem(ACTIVE_STORY_KEY);
      const hydratedStory = getStory(isStoryId(requestedStoryId) ? requestedStoryId : isStoryId(activeStoryId) ? activeStoryId : defaultStoryId);
      const hydratedInitialEvidence = initialEvidenceFor(hydratedStory.id);
      setSelectedStoryId(hydratedStory.id);
      setSelectedRole(hydratedStory.initialRoleId);
      setConversations(freshConversations(hydratedStory));
      setDiscovered(hydratedInitialEvidence);
      setRecents([{ kind: "role", id: hydratedStory.initialRoleId }, { kind: "role", id: "case-assistant" }]);
      setTelemetryEvents(parseTelemetry(localStorage.getItem(metricsKey(hydratedStory.id))));
      const currentState = parseSave(localStorage.getItem(saveKey(hydratedStory.id)));
      const legacyState = hydratedStory.id === "the-silent-return" ? parseSave(localStorage.getItem(LEGACY_STORY_ONE_KEY)) : null;
      const state = currentState ?? legacyState;
      if (state) {
        try {
          if (state.selectedRole && hydratedStory.roles.some((item) => item.id === state.selectedRole)) setSelectedRole(state.selectedRole);
          setConversations(mergeConversations(hydratedStory, currentState, legacyState));
          if (state.recents) setRecents(state.recents);
          if (state.selectedEvidence && (state.selectedEvidence === PLAYER_NOTE_ID || hydratedStory.evidence.some((item) => item.id === state.selectedEvidence))) setSelectedEvidence(state.selectedEvidence);
          if (state.activeView === "chat" || state.activeView === "file") setActiveView(state.activeView);
          setDraft(typeof currentState?.draft === "string" ? currentState.draft : preferPlayerText(undefined, legacyState?.draft, ""));
          setNoteContent(preferPlayerText(currentState?.noteContent, legacyState?.noteContent, DEFAULT_NOTE));
          if (state.noteMode === "edit" || state.noteMode === "preview") setNoteMode(state.noteMode);
          if (typeof state.filePaneWidth === "number" && Number.isFinite(state.filePaneWidth)) setFilePaneWidth(Math.max(280, state.filePaneWidth));
          setEarlySolveReleased(typeof state.earlySolveReleased === "number" ? state.earlySolveReleased : 0);
          setAchievementDismissed(Boolean(state.achievementDismissed));
          if (state.pendingTurn?.clientTurnId && state.pendingTurn.message) {
            setPendingTurn(state.pendingTurn);
            if (!currentState?.draft) setDraft(state.pendingTurn.message);
          }
          const restoredUsage = preferUsageMetrics(currentState, legacyState);
          if (restoredUsage && typeof restoredUsage === "object") setUsageMetrics(restoredUsage);
        } catch { /* Start a clean local case if saved state is invalid. */ }
      }
      setHydrated(true);
    })().catch(() => window.location.replace("/")); }, 0);
    return () => {
      window.clearTimeout(hydrationTimer);
      media.removeEventListener("change", update);
    };
  }, []);

  useEffect(() => {
    if (!hydrated) return;
    localStorage.setItem(metricsKey(story.id), JSON.stringify(telemetryEvents.slice(-MAX_TELEMETRY_EVENTS)));
  }, [hydrated, story.id, telemetryEvents]);

  useEffect(() => {
    if (!hydrated || gameId) return;
    let cancelled = false;
    void (async () => {
      const savedGameId = localStorage.getItem(gameKey(story.id));
      let game: GameState | null = null;
      if (savedGameId) {
        try {
          game = await getGame(savedGameId);
          if (game.storyId !== story.id) {
            localStorage.removeItem(gameKey(story.id));
            game = null;
          }
        } catch (error) {
          if (!(error instanceof GameApiError) || error.status !== 404) throw error;
          localStorage.removeItem(gameKey(story.id));
        }
      }
      if (!game) {
        game = (await listGames()).find((candidate) => (
          candidate.storyId === story.id && candidate.status !== "ABANDONED"
        )) ?? null;
      }
      game ??= await createGame(story.id);
      if (cancelled) return;
      localStorage.setItem(gameKey(story.id), game.id);
      applyProgress(game, false);
      let persistedConversations = await getConversations(game.id);
      if (!persistedConversations.length) {
        persistedConversations = await importConversations(game.id, Object.entries(conversations).map(([characterId, messages]) => ({
          characterId,
          messages: messages.filter((message) => message.sender !== "system").map((message) => ({
            role: message.sender === "player" ? "user" as const : "assistant" as const,
            content: message.text,
          })),
        })));
      }
      if (!cancelled) {
        if (pendingTurn?.gameId === game.id) {
          try {
            const turn = await getDialogueTurnStatus(game.id, pendingTurn.clientTurnId);
            if (turn.status === "COMPLETED") {
              setPendingTurn(null);
            } else if (turn.status === "FAILED") {
              setDraft(pendingTurn.message);
            } else {
              setToast("Your previous question is still being processed.");
            }
          } catch (error) {
            if (error instanceof GameApiError && error.status === 404) {
              setPendingTurn(null);
            } else {
              setToast(`Turn status unavailable: ${error instanceof Error ? error.message : "Unknown error"}`);
            }
          }
        }
        setGameId(game.id);
        setConversations(conversationsFromServer(story, persistedConversations));
      }
    })().catch((error) => setToast(`Archive locked: ${error instanceof Error ? error.message : "Game session could not be initialized."}`));
    return () => { cancelled = true; };
  }, [hydrated, gameId, story, conversations, applyProgress, pendingTurn]);

  useEffect(() => {
    if (!hydrated || !gameId || !selectedRule || evidenceContents[selectedRule.id]) return;
    void getDiscoveredEvidence(gameId).then((items) => {
      setEvidenceContents((current) => ({
        ...current,
        ...Object.fromEntries(items.map((item) => [item.evidenceId, item.contentMarkdown || ""])),
      }));
    }).catch((error) => setToast(`Archive locked: ${error instanceof Error ? error.message : "Evidence could not be loaded."}`));
  }, [hydrated, gameId, selectedRule, evidenceContents]);

  useEffect(() => {
    if (!hydrated) return;
    const save = () => localStorage.setItem(saveKey(story.id), JSON.stringify({
      version: 7,
      storyId: story.id,
      savedAt: new Date().toISOString(),
      selectedRole,
      conversations,
      recents,
      selectedEvidence,
      activeView,
      draft,
      noteContent,
      noteMode,
      filePaneWidth,
      earlySolveReleased,
      achievementDismissed,
      usageMetrics,
      pendingTurn,
    }));
    const saveWhenHidden = () => { if (document.visibilityState === "hidden") save(); };
    localStorage.setItem(ACTIVE_STORY_KEY, story.id);
    save();
    window.addEventListener("beforeunload", save);
    document.addEventListener("visibilitychange", saveWhenHidden);
    return () => {
      window.removeEventListener("beforeunload", save);
      document.removeEventListener("visibilitychange", saveWhenHidden);
    };
  }, [hydrated, story.id, selectedRole, conversations, recents, selectedEvidence, activeView, draft, noteContent, noteMode, filePaneWidth, earlySolveReleased, achievementDismissed, usageMetrics, pendingTurn]);

  useEffect(() => {
    messagesEnd.current?.scrollIntoView({ behavior: "smooth" });
  }, [roleMessages, selectedRole]);

  useEffect(() => {
    if (!toast) return;
    const timer = window.setTimeout(() => setToast(null), 3600);
    return () => window.clearTimeout(timer);
  }, [toast]);

  const normalizedQuery = query.trim().toLowerCase();
  const visibleEvidence = evidenceRules.filter((item) => discovered.includes(item.id) && (!normalizedQuery || item.title.toLowerCase().includes(normalizedQuery) || item.group.toLowerCase().includes(normalizedQuery)));

  async function unlockArchive() {
    if (archiveUnlocked || !gameId) return;
    const eligibleForRelease = caseSolved || discovered.length >= archiveUnlockThreshold;
    if (eligibleForRelease && !window.confirm("Unlock would release all the evidence files. Are you sure you want to proceed?")) return;
    try {
      const data = await applyGameCommand(gameId, { action: "UNLOCK_ARCHIVE" });
      const released = data.unlockedEvidence.length - discovered.length;
      applyProgress(data, false);
      if (!data.archiveUnlocked) {
        setToast(`Archive locked: You can unlock all evidence after you find ${data.unlockThreshold} of ${evidenceRules.length} evidence files. You currently have ${data.unlockedEvidence.length}.`);
      } else {
        setToast(`Archive unlocked: ${released} sealed evidence ${released === 1 ? "file is" : "files are"} now available.`);
      }
    } catch (error) {
      setToast(`Archive locked: ${error instanceof Error ? error.message : "Archive status could not be verified."}`);
    }
  }

  function openRole(id: RoleId) {
    if (id !== selectedRole) setSelectedPresentationKey(null);
    setSelectedRole(id);
    setActiveView("chat");
    setDrawerOpen(false);
    setRecents((current) => addRecent(current, { kind: "role", id }));
    if (!gameId) return;
    void applyGameCommand(gameId, { action: "OPEN_CHARACTER", characterId: id })
      .then((data) => applyProgress(data))
      .catch((error) => setToast(`Archive locked: ${error instanceof Error ? error.message : "Interview progress could not be verified."}`));
  }

  function openEvidence(id: string) {
    setSelectedEvidence(id);
    if (id === PLAYER_NOTE_ID) setNoteMode("edit");
    setRecents((current) => addRecent(current, { kind: "evidence", id }));
    setDrawerOpen(false);
    if (compact) setActiveView("file");
  }

  function beginResize(event: ReactPointerEvent<HTMLDivElement>) {
    if (compact) return;
    event.preventDefault();
    const startX = event.clientX;
    const startWidth = filePaneWidth;
    document.body.classList.add("resizing-pane");

    const move = (pointerEvent: PointerEvent) => {
      const totalWidth = workbench.current?.getBoundingClientRect().width ?? window.innerWidth;
      const railWidth = window.innerWidth <= 1120 ? 220 : 238;
      const maximum = Math.max(280, totalWidth - railWidth - 366);
      setFilePaneWidth(Math.min(maximum, Math.max(280, startWidth - (pointerEvent.clientX - startX))));
    };
    const stop = () => {
      document.body.classList.remove("resizing-pane");
      window.removeEventListener("pointermove", move);
      window.removeEventListener("pointerup", stop);
    };
    window.addEventListener("pointermove", move);
    window.addEventListener("pointerup", stop, { once: true });
  }

  function resizeWithKeyboard(event: KeyboardEvent<HTMLDivElement>) {
    if (event.key !== "ArrowLeft" && event.key !== "ArrowRight") return;
    event.preventDefault();
    setFilePaneWidth((width) => Math.max(280, width + (event.key === "ArrowLeft" ? 24 : -24)));
  }

  function openRecent(tab: RecentTab) {
    if (tab.kind === "role") openRole(tab.id as RoleId);
    else openEvidence(tab.id);
  }

  function recordUsage(roleId: RoleId, usage: ProviderUsage | undefined, kind: "chat" | "compaction") {
    if (!usage || usage.totalTokens <= 0) return;
    setUsageMetrics((current) => addUsageMetrics(current, roleId, usage, kind));
  }

  async function measuredPost<T extends { telemetry?: ServerRequestTelemetry; usage?: ProviderUsage; replayed?: boolean; error?: string }>(
    path: string,
    payload: Record<string, unknown>,
    kind: "chat" | "compaction",
    roleId: RoleId,
  ) {
    const requestBody = JSON.stringify(payload);
    const started = monotonicMilliseconds();
    try {
      const csrfToken = await getCsrfToken();
      const response = await fetch(path, {
        method: "POST",
        credentials: "include",
        headers: {
          "Content-Type": "application/json",
          "X-XSRF-TOKEN": csrfToken,
        },
        body: requestBody,
      });
      const responseText = await response.text();
      const data = JSON.parse(responseText) as T;
      const server = data.telemetry;
      const usage = data.replayed
        ? { promptTokens: 0, completionTokens: 0, totalTokens: 0, cacheHitTokens: 0, cacheMissTokens: 0, cacheWriteTokens: 0 }
        : data.usage ?? { promptTokens: 0, completionTokens: 0, totalTokens: 0, cacheHitTokens: 0, cacheMissTokens: 0, cacheWriteTokens: 0 };
      const event: TelemetryEvent = {
        kind,
        storyId: story.id,
        storyVersionId: server?.storyVersionId ?? "unknown",
        roleId,
        model: server?.model ?? "unknown",
        demo: server?.demo ?? false,
        serverMs: server?.serverMs ?? 0,
        providerMs: server?.providerMs ?? 0,
        retrievalMs: server?.retrievalMs ?? 0,
        requestBytes: server?.requestBytes ?? new TextEncoder().encode(requestBody).byteLength,
        inputBudget: server?.inputBudget ?? 0,
        estimatedUnboundedTokens: server?.estimatedUnboundedTokens ?? 0,
        estimatedSentTokens: server?.estimatedSentTokens ?? 0,
        compactedMemoryTokens: server?.compactedMemoryTokens ?? 0,
        historyMessages: server?.historyMessages ?? 0,
        retrievedSourceCount: server?.retrievedSourceCount ?? 0,
        rawCompactedTokens: server?.rawCompactedTokens,
        summaryTokens: server?.summaryTokens,
        id: makeId(),
        recordedAt: new Date().toISOString(),
        roundTripMs: monotonicMilliseconds() - started,
        responseBytes: new TextEncoder().encode(responseText).byteLength,
        success: response.ok,
        usage,
        error: response.ok ? undefined : data.error || `HTTP ${response.status}`,
      };
      setTelemetryEvents((current) => [...current, event].slice(-MAX_TELEMETRY_EVENTS));
      return { response, data };
    } catch (error) {
      const event: TelemetryEvent = {
        kind,
        storyId: story.id,
        storyVersionId: "unknown",
        roleId,
        model: "unavailable",
        demo: false,
        serverMs: 0,
        providerMs: 0,
        retrievalMs: 0,
        requestBytes: new TextEncoder().encode(requestBody).byteLength,
        inputBudget: 0,
        estimatedUnboundedTokens: 0,
        estimatedSentTokens: 0,
        compactedMemoryTokens: 0,
        historyMessages: 0,
        retrievedSourceCount: 0,
        id: makeId(),
        recordedAt: new Date().toISOString(),
        roundTripMs: monotonicMilliseconds() - started,
        responseBytes: 0,
        success: false,
        usage: { promptTokens: 0, completionTokens: 0, totalTokens: 0, cacheHitTokens: 0, cacheMissTokens: 0, cacheWriteTokens: 0 },
        error: error instanceof Error ? error.message : "Request failed before a response was received.",
      };
      setTelemetryEvents((current) => [...current, event].slice(-MAX_TELEMETRY_EVENTS));
      throw error;
    }
  }

  function exportMetrics() {
    const payload = JSON.stringify({ schemaVersion: 1, exportedAt: new Date().toISOString(), storyId: story.id, storyCode: story.code, summary: summarizeTelemetry(telemetryEvents), events: telemetryEvents }, null, 2);
    const url = URL.createObjectURL(new Blob([payload], { type: "application/json" }));
    const link = document.createElement("a");
    link.href = url;
    link.download = `detective-metrics-${story.id}-${new Date().toISOString().slice(0, 10)}.json`;
    link.click();
    URL.revokeObjectURL(url);
  }

  function clearMetrics() {
    if (!window.confirm(`Clear ${telemetryEvents.length} performance measurements for case ${story.code}? This does not affect game progress.`)) return;
    setTelemetryEvents([]);
    localStorage.removeItem(metricsKey(story.id));
  }

  async function submit(event: FormEvent) {
    event.preventDefault();
    const message = draft.trim();
    if (!message || sending || !gameId) return;

    const roleId = selectedRole;
    const presentedEvidenceKey = selectedPresentationKey;
    const retry = pendingTurn;
    const clientTurnId = retry
      && retry.gameId === gameId
      && retry.roleId === roleId
      && retry.message === message
      && retry.presentedEvidenceKey === presentedEvidenceKey
      ? retry.clientTurnId
      : crypto.randomUUID();
    setPendingTurn({ clientTurnId, gameId, roleId, message, presentedEvidenceKey });
    const presentedEvidenceTitle = presentedEvidenceKey
      ? evidenceRules.find((item) => item.id === presentedEvidenceKey)?.title || presentedEvidenceKey
      : undefined;
    const userMessage: Message = {
      id: makeId(), sender: "player", text: message, time: now(),
      presentedEvidenceKey: presentedEvidenceKey || undefined, presentedEvidenceTitle,
    };
    setConversations((current) => ({ ...current, [roleId]: [...current[roleId], userMessage] }));
    setDraft("");
    setSending(true);

    try {
      const { response, data } = await measuredPost<Partial<GameState> & {
        reply?: string;
        error?: string;
        code?: string;
        demo?: boolean;
        solved?: boolean;
        replayed?: boolean;
        usage?: ProviderUsage;
        retrievedEvidenceIds?: string[];
        telemetry?: ServerRequestTelemetry;
      }>(
        "/api/chat",
        {
          roleId,
          message,
          gameId,
          presentedEvidenceKey,
          clientTurnId,
        },
        "chat",
        roleId,
      );
      if (!response.ok || !data.reply) {
        const retryMessage = data.code === "STALE_CONTEXT"
          ? "The case changed while the reply was being generated. Your question was saved; send it again to retry."
          : data.code === "TURN_IN_FLIGHT" || data.code === "GAME_TURN_IN_FLIGHT"
            ? "That question is still being processed. Wait a moment, then retry."
            : data.error || "No response received.";
        throw new Error(retryMessage);
      }
      setPendingTurn(null);
      setSelectedPresentationKey(null);
      setDemoMode(Boolean(data.demo));
      const agentMessage: Message = { id: makeId(), sender: "agent", text: data.reply, time: now() };
      const newlySolved = Boolean(data.caseSolved && !caseSolved);
      const released = newlySolved ? evidenceRules.length - (data.unlockedEvidence?.length ?? discovered.length) : 0;
      const solvedMessage: Message | null = newlySolved
        ? { id: makeId(), sender: "system", text: `CASE SOLVED — A first-person confession has been verified. You may now unlock the remaining ${released} sealed evidence ${released === 1 ? "file" : "files"} from the archive button.`, time: now() }
        : null;
      setConversations((current) => ({ ...current, [roleId]: [...current[roleId], agentMessage, ...(solvedMessage ? [solvedMessage] : [])] }));
      if (data.id === gameId && data.unlockedEvidence && typeof data.caseSolved === "boolean" && typeof data.archiveUnlocked === "boolean" && typeof data.unlockThreshold === "number") {
        applyProgress(data as GameState);
      }
      if (!data.replayed) recordUsage(roleId, data.usage, "chat");
    } catch (error) {
      const systemMessage: Message = { id: makeId(), sender: "system", text: error instanceof Error ? error.message : "The interview channel is unavailable.", time: now() };
      setConversations((current) => ({
        ...current,
        [roleId]: [...current[roleId].filter((item) => item.id !== userMessage.id), systemMessage],
      }));
      setDraft(message);
    } finally {
      setSending(false);
    }
  }

  async function resetCase() {
    if (!window.confirm(`Reset every interview, discovered file, and your investigator note for case ${story.code}?`)) return;
    try {
      if (gameId) await applyGameCommand(gameId, { action: "ABANDON_GAME" });
      const replacement = await createGame(story.id);
      localStorage.setItem(gameKey(story.id), replacement.id);
      setGameId(replacement.id);
      applyProgress(replacement, false);
    } catch (error) {
      setToast(`Archive locked: ${error instanceof Error ? error.message : "The case could not be reset."}`);
      return;
    }
    setConversations(freshConversations(story));
    setPendingTurn(null);
    setSelectedRole(story.initialRoleId);
    setSelectedEvidence(null);
    setSelectedPresentationKey(null);
    setRecents([{ kind: "role", id: story.initialRoleId }, { kind: "role", id: "case-assistant" }]);
    setActiveView("chat");
    setNoteContent(DEFAULT_NOTE);
    setNoteMode("edit");
    setFilePaneWidth(440);
    setEarlySolveReleased(0);
    setAchievementDismissed(false);
    setEvidenceContents({});
    setUsageMetrics(freshUsageMetrics());
    localStorage.removeItem(saveKey(story.id));
    if (story.id === "the-silent-return") localStorage.removeItem(LEGACY_STORY_ONE_KEY);
  }

  return (
    <main className="workspace-shell">
      <header className="titlebar">
        <div className="window-mark" aria-hidden="true"><span /><span /><span /></div>
        <div className="case-title"><span>{story.locationLabel.toUpperCase()} /</span> {story.title.toUpperCase()}</div>
        <Link className="case-menu-link" href="/" aria-label="Return to case library">&#8592; CASES</Link>
        <button className="metrics-button" onClick={() => setMetricsOpen(true)}><span>PERF</span> {telemetryEvents.length}</button>
        <button className="mobile-evidence" onClick={() => setDrawerOpen((value) => !value)}>Files <b>{discovered.length}</b></button>
        {caseSolved
          ? <button className="case-status solved" onClick={() => setAchievementDismissed(false)} title="View case achievement"><i /> CASE SOLVED {archiveUnlocked ? "· ARCHIVE RELEASED" : "· ARCHIVE READY"}</button>
          : <div className="case-status"><i /> {demoMode ? "DEMO AGENTS · AUTO-SAVED" : "CASE ACTIVE · AUTO-SAVED"}</div>}
        <button className={`archive-unlock-button ${archiveUnlocked ? "unlocked" : caseSolved || discovered.length >= archiveUnlockThreshold ? "ready" : ""}`} onClick={unlockArchive} disabled={archiveUnlocked} title={archiveUnlocked ? "All evidence is available" : caseSolved ? "Unlock all remaining evidence" : `Unlock after finding ${archiveUnlockThreshold} of ${evidenceRules.length} evidence files`}>
          <span aria-hidden="true">{archiveUnlocked ? "✓" : "⌁"}</span> {archiveUnlocked ? "ARCHIVE OPEN" : "UNLOCK ARCHIVE"}
        </button>
      </header>

      <nav className="tabstrip" aria-label="Recent conversations and files">
        {recents.map((tab) => {
          const recentRole = tab.kind === "role" ? roles.find((item) => item.id === tab.id) : undefined;
          const recentFile = tab.kind === "evidence"
            ? tab.id === PLAYER_NOTE_ID
              ? { title: "Investigator Note.md", group: "Player note" }
              : evidenceRules.find((item) => item.id === tab.id)
            : undefined;
          const active = tab.kind === "role" ? activeView === "chat" && tab.id === selectedRole : tab.id === selectedEvidence && (!compact || activeView === "file");
          return (
            <button className={active ? "tab active" : "tab"} key={`${tab.kind}-${tab.id}`} onClick={() => openRecent(tab)}>
              <span className={`tab-dot ${tab.kind}`}>{recentRole?.short ?? "≡"}</span>
              <span className="tab-label"><b>{recentRole?.name ?? recentFile?.title}</b><small>{recentRole?.relation ?? recentFile?.group}</small></span>
            </button>
          );
        })}
        <button className="new-tab" aria-label="Open case assistant" onClick={() => openRole("case-assistant")}>＋</button>
      </nav>

      <section className="workbench" ref={workbench} style={{ "--file-pane-width": `${filePaneWidth}px` } as CSSProperties}>
        <aside className={`evidence-rail ${drawerOpen ? "drawer-open" : ""}`}>
          <div className="rail-heading"><span>{archiveUnlocked ? "RELEASED ARCHIVE" : "FOUND EVIDENCE"}</span><b>{discovered.length}</b></div>
          <label className="search"><span>⌕</span><input aria-label="Filter evidence" value={query} onChange={(event) => setQuery(event.target.value)} placeholder="Filter case files…" /></label>
          <div className="folder-label">CASE {story.code} / DISCOVERED</div>
          <div className="evidence-list">
            {visibleEvidence.map((item) => (
              <button className={item.id === selectedEvidence ? "selected" : ""} key={item.id} onClick={() => openEvidence(item.id)}>
                <span className="file-icon">≡</span><span><b>{item.title}</b><small>{item.group}</small></span>
              </button>
            ))}
          </div>
          <div className="player-note-section">
            <div className="folder-label">PLAYER FILE</div>
            <button className={`player-note-button ${selectedEvidence === PLAYER_NOTE_ID ? "selected" : ""}`} onClick={() => openEvidence(PLAYER_NOTE_ID)}>
              <span className="file-icon note-icon">✎</span><span><b>Investigator Note.md</b><small>Markdown · auto-saved</small></span>
            </button>
          </div>
          <div className="rail-footer"><span>{story.code}</span><span>{discovered.length} / {evidenceRules.length} FOUND</span></div>
        </aside>

        {compact && activeView === "file" && selectedFile ? (
          <DocumentViewer caseCode={story.code} title={selectedFile.title} group={selectedFile.group} content={selectedFile.content} editable={selectedFile.editable} mode={noteMode} onMode={setNoteMode} onContent={setNoteContent} onClose={() => setActiveView("chat")} />
        ) : (
          <ConversationPanel dateline={story.dateline} role={role} rolesList={roles} messages={roleMessages} draft={draft} sending={sending} evidence={availablePresentationEvidence} selectedEvidenceKey={selectedPresentationKey} previouslyPresentedKeys={previouslyPresentedKeys} onEvidence={setSelectedPresentationKey} onDraft={setDraft} onSubmit={submit} onRole={openRole} messagesEnd={messagesEnd} />
        )}

        <div className="pane-resizer" role="slider" aria-label="Resize interview and file panes" aria-orientation="vertical" aria-valuemin={280} aria-valuemax={900} aria-valuenow={Math.round(filePaneWidth)} tabIndex={0} onPointerDown={beginResize} onKeyDown={resizeWithKeyboard} onDoubleClick={() => setFilePaneWidth(440)}><span /></div>

        {!compact && (selectedFile ? (
          <DocumentViewer caseCode={story.code} title={selectedFile.title} group={selectedFile.group} content={selectedFile.content} editable={selectedFile.editable} mode={noteMode} onMode={setNoteMode} onContent={setNoteContent} onClose={() => setSelectedEvidence(null)} />
        ) : (
          <aside className="case-note">
            <p>CASE NOTE / {story.code}</p>
            <h2>Pin a file beside the interview.</h2>
            <span>Open discovered evidence from the left rail. Records stay visible while you question a witness, so contradictions are easier to catch.</span>
            <div className="note-rule" />
            <dl><div><dt>Victim</dt><dd>{story.victimName}</dd></div><div><dt>Location</dt><dd>{story.location}</dd></div><div><dt>Window</dt><dd>{story.window}</dd></div></dl>
            <button className="reset-button" onClick={resetCase}>Reset local case</button>
          </aside>
        ))}
      </section>

      {drawerOpen && <button className="drawer-scrim" aria-label="Close evidence drawer" onClick={() => setDrawerOpen(false)} />}
      {toast && <div className="evidence-toast" role="status"><span>{toast.startsWith("Archive") ? "⌁" : "＋"}</span><div><small>{toast.startsWith("Archive locked:") ? "ARCHIVE LOCKED" : toast.startsWith("Archive unlocked:") ? "ARCHIVE RELEASED" : "NEW EVIDENCE FOUND"}</small><b>{toast.replace(/^(New evidence found|Archive locked|Archive unlocked):\s*/, "")}</b></div></div>}
      {metricsOpen && <div className="metrics-overlay" role="dialog" aria-modal="true" aria-labelledby="metrics-title">
        <section className="metrics-panel">
          <header><div><p>LOCAL PERFORMANCE MONITOR / {story.code}</p><h2 id="metrics-title">Request telemetry</h2></div><button aria-label="Close performance monitor" onClick={() => setMetricsOpen(false)}>×</button></header>
          <div className="metrics-summary">
            <article><span>REQUESTS</span><b>{metricsSummary.requests}</b><small>{metricsSummary.failedRequests ? `${metricsSummary.failedRequests} failed` : "No failures"}</small></article>
            <article><span>ROUND TRIP P50</span><b>{Math.round(metricsSummary.roundTripP50)} ms</b><small>P95 {Math.round(metricsSummary.roundTripP95)} ms</small></article>
            <article><span>AVG PROMPT</span><b>{Math.round(metricsSummary.averagePromptTokens).toLocaleString()}</b><small>provider tokens</small></article>
            <article><span>CACHE HIT RATE</span><b>{(metricsSummary.cacheHitRate * 100).toFixed(1)}%</b><small>{metricsSummary.usage.cacheHitTokens.toLocaleString()} cached / {metricsSummary.usage.cacheWriteTokens.toLocaleString()} written</small></article>
            <article><span>CONTEXT AVOIDED</span><b>{metricsSummary.estimatedContextTokensAvoided.toLocaleString()}</b><small>estimated tokens</small></article>
            <article><span>MEMORY RATIO</span><b>{metricsSummary.compactionCount ? `${(metricsSummary.memoryCompressionRatio * 100).toFixed(1)}%` : "—"}</b><small>{metricsSummary.compactionCount} compactions</small></article>
          </div>
          <div className="metrics-explanation">Measurements contain timing, counts, model identifiers, and token totals only. Conversation and evidence text are not copied into telemetry.</div>
          <div className="metrics-table-wrap">
            <table>
              <thead><tr><th>Time</th><th>Role</th><th>Kind</th><th>Model</th><th>Prompt</th><th>Cache</th><th>Provider</th><th>Retrieval</th><th>Total</th><th>Payload</th></tr></thead>
              <tbody>{telemetryEvents.length ? [...telemetryEvents].reverse().slice(0, 100).map((event) => {
                const cacheInput = event.usage.cacheHitTokens + event.usage.cacheMissTokens;
                return <tr className={event.success ? "" : "failed"} key={event.id} title={event.error}>
                  <td>{new Date(event.recordedAt).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit", second: "2-digit" })}</td>
                  <td>{roles.find((item) => item.id === event.roleId)?.short ?? event.roleId}</td>
                  <td>{event.kind}</td>
                  <td>{event.model}</td>
                  <td>{event.usage.promptTokens.toLocaleString()}</td>
                  <td>{cacheInput ? `${Math.round(event.usage.cacheHitTokens / cacheInput * 100)}%` : "—"}</td>
                  <td>{Math.round(event.providerMs)} ms</td>
                  <td>{Math.round(event.retrievalMs)} ms</td>
                  <td>{Math.round(event.roundTripMs)} ms</td>
                  <td>{Math.round((event.requestBytes + event.responseBytes) / 1024)} KB</td>
                </tr>;
              }) : <tr><td colSpan={10} className="metrics-empty">No measurements yet. Send a message to begin recording.</td></tr>}</tbody>
            </table>
          </div>
          <footer><span>Retains the latest {MAX_TELEMETRY_EVENTS} events for this story.</span><div><button className="danger" onClick={clearMetrics} disabled={!telemetryEvents.length}>Clear</button><button onClick={exportMetrics} disabled={!telemetryEvents.length}>Export JSON</button><button className="primary" onClick={() => setMetricsOpen(false)}>Done</button></div></footer>
        </section>
      </div>}
      {caseSolved && !achievementDismissed && <div className="achievement-overlay" role="dialog" aria-modal="true" aria-labelledby="achievement-title">
        <section className="achievement-card">
          <div className="achievement-seal" aria-hidden="true">✓</div>
          <p>ACHIEVEMENT UNLOCKED</p>
          <h2 id="achievement-title">{earlySolveReleased > 0 ? "Early Resolution" : "Case Closed"}</h2>
          <span>A verified first-person confession closed case {story.code}{earlySolveReleased > 0 ? ` with ${earlySolveReleased} evidence files still sealed` : ""}. You may choose when to release the complete archive.</span>
          <dl><div><dt>Resolution</dt><dd>Confession verified</dd></div><div><dt>Archive</dt><dd>{archiveUnlocked ? `${evidenceRules.length} / ${evidenceRules.length} released` : "Eligible to unlock"}</dd></div></dl>
          <button onClick={() => setAchievementDismissed(true)}>{archiveUnlocked ? "Review released archive" : "Continue investigation"}</button>
        </section>
      </div>}
    </main>
  );
}

function ConversationPanel({ dateline, role, rolesList, messages, draft, sending, evidence, selectedEvidenceKey, previouslyPresentedKeys, onEvidence, onDraft, onSubmit, onRole, messagesEnd }: {
  dateline: string; role: Role; rolesList: Role[]; messages: Message[]; draft: string; sending: boolean;
  evidence: Array<{ key: string; title: string }>; selectedEvidenceKey: string | null;
  previouslyPresentedKeys: Set<string>; onEvidence: (key: string | null) => void;
  onDraft: (value: string) => void; onSubmit: (event: FormEvent) => void; onRole: (id: RoleId) => void; messagesEnd: React.RefObject<HTMLDivElement | null>;
}) {
  return (
    <section className="conversation">
      <div className="people-switcher" aria-label="Switch interview">
        {rolesList.map((item) => <button title={item.relation} className={item.id === role.id ? "active" : ""} key={item.id} onClick={() => onRole(item.id)}>{item.short}</button>)}
      </div>
      <div className="conversation-head">
        <div className="avatar">{role.short}</div>
        <div><p>{role.id === "case-assistant" ? "INVESTIGATION SUPPORT" : "ISOLATED INTERVIEW"}</p><h1>{role.name}</h1><span>{role.relation}</span></div>
        <div className="isolation-badge"><i /> {role.id === "case-assistant" ? "ALL INTERVIEW LOGS" : "PRIVATE THREAD"}</div>
      </div>
      <div className="messages" aria-live="polite">
        <div className="timestamp">{dateline.toUpperCase()}</div>
        {messages.map((message) => (
          <article className={`message ${message.sender}`} key={message.id}>
            <div className="message-author">{message.sender === "player" ? "YOU" : message.sender === "system" ? "SYSTEM" : role.name}<span>{message.time}</span></div>
            <p>{message.text}</p>
            {message.presentedEvidenceTitle && <small className="message-evidence">Presented: {message.presentedEvidenceTitle}</small>}
          </article>
        ))}
        {sending && <article className="message agent typing"><div className="message-author">{role.name}</div><p><i /><i /><i /></p></article>}
        <div ref={messagesEnd} />
      </div>
      <form className="composer" onSubmit={onSubmit}>
        <EvidencePicker options={evidence} value={selectedEvidenceKey} previouslyPresentedKeys={previouslyPresentedKeys} disabled={sending} onChange={onEvidence} />
        <textarea aria-label={`Message ${role.name}`} value={draft} onChange={(event) => onDraft(event.target.value)} onKeyDown={(event) => { if (event.key === "Enter" && !event.shiftKey) { event.preventDefault(); event.currentTarget.form?.requestSubmit(); } }} placeholder={role.id === "case-assistant" ? "Ask for a record, relationship lookup, or explanation…" : `Question ${role.name}…`} />
        <div className="composer-row"><span>↵ send · shift + ↵ new line</span><button type="submit" disabled={sending || !draft.trim()}>{sending ? "Waiting" : "Send"} <b>↑</b></button></div>
      </form>
    </section>
  );
}

function DocumentViewer({ caseCode, title, group, content, editable, mode, onMode, onContent, onClose }: {
  caseCode: string;
  title: string;
  group: string;
  content: string;
  editable: boolean;
  mode: "edit" | "preview";
  onMode: (mode: "edit" | "preview") => void;
  onContent: (content: string) => void;
  onClose: () => void;
}) {
  return (
    <aside className="file-pane">
      <header><div><p>{group.toUpperCase()} / MARKDOWN</p><h2>{title}</h2></div><button aria-label="Close document" onClick={onClose}>×</button></header>
      <div className="file-meta">
        {editable ? <div className="editor-tabs" role="tablist" aria-label="Note editor view"><button role="tab" aria-selected={mode === "edit"} className={mode === "edit" ? "active" : ""} onClick={() => onMode("edit")}>EDIT</button><button role="tab" aria-selected={mode === "preview"} className={mode === "preview" ? "active" : ""} onClick={() => onMode("preview")}>PREVIEW</button></div> : <span>RENDERED</span>}
        <span>{editable ? "AUTO-SAVED" : "READ ONLY"} · CASE {caseCode}</span>
      </div>
      {editable && mode === "edit"
        ? <textarea className="note-editor" aria-label="Investigator note in Markdown" value={content} onChange={(event) => onContent(event.target.value)} spellCheck />
        : <MarkdownDocument content={content} />}
    </aside>
  );
}

function inlineMarkdown(text: string): ReactNode[] {
  const tokens = text.split(/(`[^`]+`|\*\*[^*]+\*\*|__[^_]+__|\*[^*]+\*|_[^_]+_)/g);
  return tokens.filter(Boolean).map((token, index) => {
    if (token.startsWith("`") && token.endsWith("`")) return <code key={index}>{token.slice(1, -1)}</code>;
    if ((token.startsWith("**") && token.endsWith("**")) || (token.startsWith("__") && token.endsWith("__"))) return <strong key={index}>{token.slice(2, -2)}</strong>;
    if ((token.startsWith("*") && token.endsWith("*")) || (token.startsWith("_") && token.endsWith("_"))) return <em key={index}>{token.slice(1, -1)}</em>;
    return token;
  });
}

function isBlockStart(lines: string[], index: number) {
  const line = lines[index] ?? "";
  const next = lines[index + 1] ?? "";
  return !line.trim() || /^#{1,6}\s/.test(line) || /^```/.test(line) || /^>/.test(line) || /^\s*[-*+]\s+/.test(line) || /^\s*\d+\.\s+/.test(line) || /^\s*(---+|___+|\*\*\*+)\s*$/.test(line) || (line.includes("|") && /^\s*\|?\s*:?-{3,}/.test(next));
}

function MarkdownDocument({ content }: { content: string }) {
  const lines = content.replace(/\r\n/g, "\n").split("\n");
  const blocks: ReactNode[] = [];
  let index = 0;

  while (index < lines.length) {
    const line = lines[index];
    if (!line.trim()) { index += 1; continue; }

    const fence = line.match(/^```\s*(.*)$/);
    if (fence) {
      const code: string[] = [];
      index += 1;
      while (index < lines.length && !/^```/.test(lines[index])) code.push(lines[index++]);
      if (index < lines.length) index += 1;
      blocks.push(<pre className="markdown-code" key={blocks.length}><code data-language={fence[1] || undefined}>{code.join("\n")}</code></pre>);
      continue;
    }

    const heading = line.match(/^(#{1,6})\s+(.+)$/);
    if (heading) {
      const level = heading[1].length;
      const children = inlineMarkdown(heading[2]);
      if (level === 1) blocks.push(<h1 key={blocks.length}>{children}</h1>);
      else if (level === 2) blocks.push(<h2 key={blocks.length}>{children}</h2>);
      else if (level === 3) blocks.push(<h3 key={blocks.length}>{children}</h3>);
      else blocks.push(<h4 key={blocks.length}>{children}</h4>);
      index += 1;
      continue;
    }

    if (/^\s*(---+|___+|\*\*\*+)\s*$/.test(line)) {
      blocks.push(<hr key={blocks.length} />);
      index += 1;
      continue;
    }

    if (line.startsWith(">")) {
      const quote: string[] = [];
      while (index < lines.length && lines[index].startsWith(">")) quote.push(lines[index++].replace(/^> ?/, ""));
      blocks.push(<blockquote key={blocks.length}>{quote.map((part, partIndex) => part ? <p key={partIndex}>{inlineMarkdown(part)}</p> : <br key={partIndex} />)}</blockquote>);
      continue;
    }

    const unordered = /^\s*[-*+]\s+/.test(line);
    const ordered = /^\s*\d+\.\s+/.test(line);
    if (unordered || ordered) {
      const items: string[] = [];
      const pattern = unordered ? /^\s*[-*+]\s+/ : /^\s*\d+\.\s+/;
      while (index < lines.length && pattern.test(lines[index])) items.push(lines[index++].replace(pattern, ""));
      const listItems = items.map((item, itemIndex) => <li key={itemIndex}>{inlineMarkdown(item)}</li>);
      blocks.push(ordered ? <ol key={blocks.length}>{listItems}</ol> : <ul key={blocks.length}>{listItems}</ul>);
      continue;
    }

    if (line.includes("|") && /^\s*\|?\s*:?-{3,}/.test(lines[index + 1] ?? "")) {
      const cells = (row: string) => row.trim().replace(/^\||\|$/g, "").split("|").map((cell) => cell.trim());
      const headers = cells(line);
      index += 2;
      const rows: string[][] = [];
      while (index < lines.length && lines[index].includes("|") && lines[index].trim()) rows.push(cells(lines[index++]));
      blocks.push(<div className="markdown-table-wrap" key={blocks.length}><table><thead><tr>{headers.map((cell, cellIndex) => <th key={cellIndex}>{inlineMarkdown(cell)}</th>)}</tr></thead><tbody>{rows.map((row, rowIndex) => <tr key={rowIndex}>{row.map((cell, cellIndex) => <td key={cellIndex}>{inlineMarkdown(cell)}</td>)}</tr>)}</tbody></table></div>);
      continue;
    }

    const paragraph = [line.trim()];
    index += 1;
    while (index < lines.length && !isBlockStart(lines, index)) paragraph.push(lines[index++].trim());
    blocks.push(<p key={blocks.length}>{inlineMarkdown(paragraph.join(" "))}</p>);
  }

  return <div className="markdown-document">{blocks.length ? blocks : <p className="empty-note">Your note is empty. Switch to Edit to begin.</p>}</div>;
}
