import type { ProviderUsage } from "./chat-memory";
import type { RoleId, StoryId } from "./game-data";

export type ServerRequestTelemetry = {
  kind: "chat" | "compaction";
  storyId: StoryId;
  storyVersionId: string;
  roleId: RoleId;
  model: string;
  demo: boolean;
  serverMs: number;
  providerMs: number;
  retrievalMs: number;
  requestBytes: number;
  inputBudget: number;
  estimatedUnboundedTokens: number;
  estimatedSentTokens: number;
  compactedMemoryTokens: number;
  historyMessages: number;
  retrievedSourceCount: number;
  rawCompactedTokens?: number;
  summaryTokens?: number;
};

export type TelemetryEvent = ServerRequestTelemetry & {
  id: string;
  recordedAt: string;
  roundTripMs: number;
  responseBytes: number;
  success: boolean;
  usage: ProviderUsage;
  error?: string;
};

export const MAX_TELEMETRY_EVENTS = 500;

export function percentile(values: number[], fraction: number) {
  if (!values.length) return 0;
  const sorted = [...values].sort((left, right) => left - right);
  return sorted[Math.min(sorted.length - 1, Math.max(0, Math.ceil(sorted.length * fraction) - 1))];
}

export function summarizeTelemetry(events: TelemetryEvent[]) {
  const successful = events.filter((event) => event.success);
  const usage = successful.reduce((total, event) => ({
    promptTokens: total.promptTokens + event.usage.promptTokens,
    completionTokens: total.completionTokens + event.usage.completionTokens,
    totalTokens: total.totalTokens + event.usage.totalTokens,
    cacheHitTokens: total.cacheHitTokens + event.usage.cacheHitTokens,
    cacheMissTokens: total.cacheMissTokens + event.usage.cacheMissTokens,
    cacheWriteTokens: total.cacheWriteTokens + (event.usage.cacheWriteTokens ?? 0),
  }), { promptTokens: 0, completionTokens: 0, totalTokens: 0, cacheHitTokens: 0, cacheMissTokens: 0, cacheWriteTokens: 0 });
  const cacheInput = usage.cacheHitTokens + usage.cacheMissTokens;
  const compactions = successful.filter((event) => event.kind === "compaction" && event.rawCompactedTokens);
  const compactedRaw = compactions.reduce((sum, event) => sum + (event.rawCompactedTokens ?? 0), 0);
  const compactedSummary = compactions.reduce((sum, event) => sum + (event.summaryTokens ?? 0), 0);
  return {
    requests: events.length,
    successfulRequests: successful.length,
    failedRequests: events.length - successful.length,
    usage,
    cacheHitRate: cacheInput ? usage.cacheHitTokens / cacheInput : 0,
    averagePromptTokens: successful.length ? usage.promptTokens / successful.length : 0,
    estimatedContextTokensAvoided: successful.reduce((sum, event) => sum + Math.max(0, event.estimatedUnboundedTokens - event.estimatedSentTokens), 0),
    roundTripP50: percentile(successful.map((event) => event.roundTripMs), 0.5),
    roundTripP95: percentile(successful.map((event) => event.roundTripMs), 0.95),
    providerP50: percentile(successful.map((event) => event.providerMs), 0.5),
    compactionCount: compactions.length,
    memoryCompressionRatio: compactedRaw ? compactedSummary / compactedRaw : 0,
  };
}
