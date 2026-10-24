export type StoryId = string;
export type RoleId = string;

export type Role = {
  id: RoleId;
  name: string;
  short: string;
  relation: string;
  opening: string;
};

export type EvidenceFile = {
  id: string;
  title: string;
  group: string;
};

export type StorySummary = {
  id: string;
  slug: StoryId;
  number: number;
  code: string;
  title: string;
  description: string | null;
  locationLabel: string | null;
  victimName: string | null;
  incidentLocation: string | null;
  incidentWindow: string | null;
  characterCount: number;
  totalEvidence: number;
  initialEvidenceCount: number;
};

export type StoryDetail = {
  id: string;
  slug: StoryId;
  number: number;
  code: string;
  title: string;
  description: string | null;
  versionId: string;
  version: number;
  introMarkdown: string | null;
  dateline: string | null;
  locationLabel: string | null;
  victimName: string | null;
  incidentLocation: string | null;
  incidentWindow: string | null;
  initialCharacterKey: string | null;
  characters: Array<{
    id: string;
    key: string;
    name: string;
    initials: string | null;
    type: string;
    publicDescription: string | null;
    openingMessage: string | null;
    sortOrder: number;
  }>;
  totalEvidence: number;
};

export type Story = {
  id: StoryId;
  number: number;
  code: string;
  title: string;
  versionId: string;
  version: number;
  introMarkdown: string;
  dateline: string;
  locationLabel: string;
  victimName: string;
  location: string;
  window: string;
  initialRoleId: RoleId;
  roles: Role[];
  totalEvidence: number;
};

export function toStory(detail: StoryDetail): Story {
  if (!detail.characters.length) throw new Error("This case has no available characters.");
  const roles = detail.characters.map((character) => ({
    id: character.key,
    name: character.name,
    short: character.initials || character.name.slice(0, 2).toUpperCase(),
    relation: character.publicDescription || character.type,
    opening: character.openingMessage || "",
  }));
  return {
    id: detail.slug,
    number: detail.number,
    code: detail.code,
    title: detail.title,
    versionId: detail.versionId,
    version: detail.version,
    introMarkdown: detail.introMarkdown || "",
    dateline: detail.dateline || detail.code,
    locationLabel: detail.locationLabel || "",
    victimName: detail.victimName || "",
    location: detail.incidentLocation || "",
    window: detail.incidentWindow || "",
    initialRoleId: roles.find((role) => role.id === detail.initialCharacterKey)?.id || roles[0].id,
    roles,
    totalEvidence: detail.totalEvidence,
  };
}
