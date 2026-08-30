import { generatedStoryData } from "./generated-story-data";

export type StoryId = "the-silent-return" | "the-meridian-echo";
export type RoleId = string;

export type Role = {
  id: RoleId;
  name: string;
  short: string;
  relation: string;
  opening: string;
};

export type EvidenceRule = {
  id: string;
  title: string;
  group: "Scene" | "Identity" | "Forensics" | "Digital" | "Records" | "Statements";
  initial?: boolean;
  keywords?: string[];
  roleUnlock?: RoleId;
};

export type Story = {
  id: StoryId;
  number: number;
  code: string;
  title: string;
  dateline: string;
  locationLabel: string;
  victimName: string;
  location: string;
  window: string;
  initialRoleId: RoleId;
  roles: Role[];
  evidence: EvidenceRule[];
};

const storyRecord = generatedStoryData as unknown as Record<StoryId, Story>;

export const stories = Object.values(storyRecord).sort((left, right) => left.number - right.number);
export const defaultStoryId: StoryId = "the-silent-return";

export function isStoryId(value: unknown): value is StoryId {
  return typeof value === "string" && value in storyRecord;
}

export function getStory(storyId: unknown): Story {
  return storyRecord[isStoryId(storyId) ? storyId : defaultStoryId];
}

export function initialEvidenceFor(storyId: StoryId) {
  return getStory(storyId).evidence.filter((item) => item.initial).map((item) => item.id);
}

export function findTriggeredEvidence(storyId: StoryId, text: string, discovered: string[], roleId?: RoleId) {
  const normalized = text.toLowerCase();
  return getStory(storyId).evidence
    .filter((item) => !discovered.includes(item.id))
    .filter((item) => (roleId && item.roleUnlock === roleId) || item.keywords?.some((keyword) => normalized.includes(keyword)))
    .map((item) => item.id);
}
