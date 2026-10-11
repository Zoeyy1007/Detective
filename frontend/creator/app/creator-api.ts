export type StoryListItem = {
  id: string; title: string; sample: boolean; owned: boolean;
  versionId: string; versionNumber: number; versionStatus: 'DRAFT' | 'PUBLISHED' | 'ARCHIVED'; updatedAt: string;
};

export type VersionDocument = {
  id: string; versionNumber: number; status: 'DRAFT' | 'PUBLISHED' | 'ARCHIVED';
  introMarkdown: string | null; settingMarkdown: string | null; socialNormsMarkdown: string | null;
  worldRulesMarkdown: string | null; initialPublicFactsMarkdown: string | null; researchNotesMarkdown: string | null;
  dateline: string | null; locationLabel: string | null; victimName: string | null;
  incidentLocation: string | null; incidentWindow: string | null;
  timelineStartDate: string | null; publishedAt: string | null;
};

export type CharacterDocument = {
  id?: string; key: string; name: string; initials: string; type: string; relationshipLabel: string | null; publicDescription: string;
  dialogueAvailable: boolean | null;
  personality: string; hiddenBackground: string; openingMessage: string; promptMarkdown: string;
  timelineMarkdown: string; demoReply: string; sortOrder: number; knownFactKeys: string[]; revealableFactKeys: string[];
  factRevealConditions: Record<string, RevealCondition>;
  priorStatementEvidenceKey: string | null;
};
export type FactDocument = {
  id?: string; key: string; title: string; description: string | null; publiclyKnown: boolean; relatedCharacterKeys: string[];
};
export type EvidenceCategory = 'TESTIMONY' | 'RECORD';
export type TestimonyDiscovery = {
  characterKey: string;
  unlockMode: 'FIRST_SUBSTANTIVE_REPLY' | 'DISCLOSURE';
  disclosureCondition: {
    type: 'ANY' | 'ALL'; factKeys: string[]; eventKeys: string[];
  } | null;
};
export type RecordSearch = {
  system: string; subjects: string[]; locations: string[]; timeHints: string[];
  aliases: string[]; searchSynopsis: string;
};
export type EvidenceDocument = {
  id?: string; key: string; title: string; description: string; type: string; contentMarkdown: string;
  fileUrl: string; initialVisible: boolean; sortOrder: number; relatedFactKeys: string[]; relatedCharacterKeys: string[];
  category?: EvidenceCategory; testimony?: TestimonyDiscovery | null; recordSearch?: RecordSearch | null;
};
export type TimelineDocument = {
  id?: string; key: string; title: string; description: string; locationLabel: string;
  occurredAt: string; endAt: string; displayTime: string; sortOrder: number; characterKeys: string[];
  publiclyKnown: boolean; knowledge: EventKnowledgeDocument[];
};
export type EventDocument = {
  id?: string; key: string; date: string; time: string | null; title: string; description: string | null;
  sortOrder: number; characterKeys: string[]; publiclyKnown: boolean; knowledge: EventKnowledgeDocument[];
};
export type RevealCondition = Record<string, unknown>;
export type EventKnowledgeDocument = {
  characterKey: string; concealed: boolean; coverStory: string | null; revealCondition: RevealCondition;
};
export type RelationshipEventDocument = { eventKey: string; interpretation: string | null };
export type RelationshipDocument = {
  id?: string; knowerCharacterKey: string; knownCharacterKey: string;
  knows: boolean;
  relationshipLabel: string | null; viewOfCharacter: string | null;
  relatedFactKeys: string[];
  relatedEvents: RelationshipEventDocument[];
};
export type ActionDocument = {
  id?: string; actionOrder: number; actionType: string; targetType: string;
  targetKey: string; configuration: Record<string, unknown>;
};
export type RuleDocument = {
  id?: string; key: string; name: string; condition: Record<string, unknown>;
  enabled: boolean; evaluationOrder: number; actions: ActionDocument[];
};
export type StoryDocument = {
  id: string; title: string; description: string; sample: boolean; owned: boolean;
  version: VersionDocument; characters: CharacterDocument[]; facts: FactDocument[];
  evidence: EvidenceDocument[]; timeline: TimelineDocument[]; events: EventDocument[];
  relationships: RelationshipDocument[]; rules: RuleDocument[];
};

const baseUrl = (process.env.NEXT_PUBLIC_BACKEND_API_URL || 'http://localhost:8080').replace(/\/+$/, '');
const tokenKey = 'detective-auth-token';

export type AuthUser = {
  userId: string; email: string; displayName: string; creatorActivated: boolean; backstageAdmin: boolean;
};

export type BackstageUser = {
  id: string; email: string; displayName: string; creatorActivated: boolean;
  backstageAdmin: boolean; accountEnabled: boolean; createdAt: string;
};

export type BackstageMetrics = {
  summary: {
    games: number; dialogueCalls: number; failedAttempts: number;
    promptTokens: number; completionTokens: number; cachedInputTokens: number;
    cacheWriteTokens: number; averageAttemptMs: number | null; averageProviderMs: number | null;
  };
  games: Array<{
    gameId: string; storyTitle: string; playerEmail: string; status: string; startedAt: string;
    dialogueCalls: number; failedAttempts: number; promptTokens: number;
    completionTokens: number; cachedInputTokens: number;
    averageAttemptMs: number | null; averageProviderMs: number | null;
  }>;
  dialogues: Array<{
    turnId: string; gameId: string; storyTitle: string; playerEmail: string; characterName: string;
    status: string; model: string | null; startedAt: string; promptTokens: number;
    completionTokens: number; cachedInputTokens: number; attemptMs: number | null;
    providerMs: number | null; retrievalMs: number | null;
  }>;
};

export function getAuthToken() {
  return typeof window === 'undefined' ? null : window.localStorage.getItem(tokenKey);
}

export function clearAuthToken() {
  if (typeof window !== 'undefined') window.localStorage.removeItem(tokenKey);
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const token = getAuthToken();
  const response = await fetch(`${baseUrl}${path}`, {
    ...init,
    headers: {
      ...(init?.body ? { 'Content-Type': 'application/json' } : {}),
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...init?.headers,
    },
  });
  if (response.status === 401) clearAuthToken();
  const text = await response.text();
  const body = (text ? JSON.parse(text) : undefined) as T & { message?: string; error?: string };
  if (!response.ok) throw new Error(body.message || body.error || `Creator API returned HTTP ${response.status}.`);
  return body;
}

export async function login(email: string, password: string): Promise<AuthUser> {
  const response = await fetch(`${baseUrl}/api/auth/login`, {
    method: 'POST', headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ email, password, portal: 'CREATOR' }),
  });
  const body = await response.json() as AuthUser & { token?: string; message?: string; error?: string };
  if (!response.ok || !body.token) throw new Error(body.message || body.error || 'Could not sign in.');
  window.localStorage.setItem(tokenKey, body.token);
  return body;
}

export const currentUser = () => request<AuthUser>('/api/auth/me');

export async function logout() {
  try { await request<void>('/api/auth/logout', { method: 'POST' }); } catch { /* clear locally */ }
  clearAuthToken();
}

export const creatorApi = {
  list: () => request<StoryListItem[]>('/api/creator/stories'),
  get: (id: string) => request<StoryDocument>(`/api/creator/stories/${id}`),
  create: (story: { title: string }) =>
    request<StoryDocument>('/api/creator/stories', { method: 'POST', body: JSON.stringify(story) }),
  save: (story: StoryDocument) => request<StoryDocument>(`/api/creator/stories/${story.id}`, {
    method: 'PUT',
    body: JSON.stringify({
      title: story.title, description: story.description, version: story.version, characters: story.characters,
      facts: story.facts, evidence: story.evidence, timeline: story.timeline, events: story.events,
      relationships: story.relationships, rules: story.rules,
    }),
  }),
  draft: (id: string) => request<StoryDocument>(`/api/creator/stories/${id}/drafts`, { method: 'POST' }),
  publish: (id: string) => request<StoryDocument>(`/api/creator/stories/${id}/publish`, { method: 'POST' }),
};

export const backstageApi = {
  users: (query = '') => request<BackstageUser[]>(`/api/backstage/users?query=${encodeURIComponent(query)}`),
  setCreatorAccess: (id: string, activated: boolean) => request<BackstageUser>(`/api/backstage/users/${id}/creator-access`, {
    method: 'PATCH', body: JSON.stringify({ activated }),
  }),
  metrics: () => request<BackstageMetrics>('/api/backstage/metrics'),
};
