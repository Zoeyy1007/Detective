import type { StoryDocument, TimelineDocument } from './creator-api';

export type CharacterDeletionImpact = {
  historicalEventNames: string[];
  evidenceNumbers: string[];
  timelineEntryCount: number;
  blocked: boolean;
};

export function characterDeletionImpact(document: StoryDocument, characterKey: string): CharacterDeletionImpact {
  const historicalEventNames = document.events
    .filter((event) => event.characterKeys.includes(characterKey)
      || event.knowledge.some((item) => item.characterKey === characterKey))
    .map((event) => event.title.trim() || 'Untitled historical event');
  const evidenceNumbers = document.evidence.flatMap((item, index) =>
    item.relatedCharacterKeys.includes(characterKey) ? [`Evidence-${String(index + 1).padStart(2, '0')}`] : []);
  const timelineEntryCount = document.timeline.filter((item) => item.characterKeys.includes(characterKey)
    || item.knowledge.some((knowledge) => knowledge.characterKey === characterKey)).length;

  return {
    historicalEventNames,
    evidenceNumbers,
    timelineEntryCount,
    blocked: historicalEventNames.length > 0 || evidenceNumbers.length > 0,
  };
}

export function removeCharacterFromDocument(document: StoryDocument, characterKey: string): StoryDocument {
  const impact = characterDeletionImpact(document, characterKey);
  if (impact.blocked) throw new Error('Character still has related historical events or evidence.');

  return {
    ...document,
    characters: document.characters.filter((character) => character.key !== characterKey),
    facts: document.facts.map((fact) => ({
      ...fact,
      relatedCharacterKeys: fact.relatedCharacterKeys.filter((key) => key !== characterKey),
    })),
    timeline: document.timeline.flatMap((item) => removeCharacterFromTimelineItem(item, characterKey)),
    relationships: document.relationships.filter((relationship) =>
      relationship.knowerCharacterKey !== characterKey && relationship.knownCharacterKey !== characterKey),
  };
}

function removeCharacterFromTimelineItem(item: TimelineDocument, characterKey: string): TimelineDocument[] {
  const characterKeys = item.characterKeys.filter((key) => key !== characterKey);
  if (item.characterKeys.includes(characterKey) && characterKeys.length === 0) return [];

  return [{
    ...item,
    characterKeys,
    knowledge: item.knowledge.filter((knowledge) => knowledge.characterKey !== characterKey),
  }];
}
