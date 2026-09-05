import type { RoleId } from "./game-data";

export type ProviderUsage = {
  promptTokens: number;
  completionTokens: number;
  totalTokens: number;
  cacheHitTokens: number;
  cacheMissTokens: number;
  cacheWriteTokens: number;
};

export type UsageBucket = ProviderUsage & { requests: number };

export type UsageMetrics = {
  chat: UsageBucket;
  compaction: UsageBucket;
  byRole: Partial<Record<RoleId, UsageBucket>>;
};

export const EMPTY_USAGE: ProviderUsage = {
  promptTokens: 0,
  completionTokens: 0,
  totalTokens: 0,
  cacheHitTokens: 0,
  cacheMissTokens: 0,
  cacheWriteTokens: 0,
};

const emptyBucket = (): UsageBucket => ({ ...EMPTY_USAGE, requests: 0 });

export function freshUsageMetrics(): UsageMetrics {
  return { chat: emptyBucket(), compaction: emptyBucket(), byRole: {} };
}

export function addUsageMetrics(current: UsageMetrics, roleId: RoleId, usage: ProviderUsage, kind: "chat" | "compaction") {
  const add = (bucket: UsageBucket | undefined): UsageBucket => ({
    requests: (bucket?.requests ?? 0) + 1,
    promptTokens: (bucket?.promptTokens ?? 0) + usage.promptTokens,
    completionTokens: (bucket?.completionTokens ?? 0) + usage.completionTokens,
    totalTokens: (bucket?.totalTokens ?? 0) + usage.totalTokens,
    cacheHitTokens: (bucket?.cacheHitTokens ?? 0) + usage.cacheHitTokens,
    cacheMissTokens: (bucket?.cacheMissTokens ?? 0) + usage.cacheMissTokens,
    cacheWriteTokens: (bucket?.cacheWriteTokens ?? 0) + (usage.cacheWriteTokens ?? 0),
  });

  return {
    ...current,
    [kind]: add(current[kind]),
    byRole: { ...current.byRole, [roleId]: add(current.byRole[roleId]) },
  };
}
