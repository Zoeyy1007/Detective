import assert from 'node:assert/strict';
import test from 'node:test';
import type { StoryDocument } from './creator-api.ts';
import { characterDeletionImpact, removeCharacterFromDocument } from './character-deletion.ts';

const story = (): StoryDocument => ({
  id: 'story-1', title: 'Case', description: '', sample: false, owned: true,
  version: {
    id: 'version-1', versionNumber: 1, status: 'DRAFT', introMarkdown: null, settingMarkdown: null,
    socialNormsMarkdown: null, worldRulesMarkdown: null, initialPublicFactsMarkdown: null,
    researchNotesMarkdown: null, dateline: null, locationLabel: null, victimName: null,
    incidentLocation: null, incidentWindow: null, timelineStartDate: null, publishedAt: null,
  },
  characters: [
    { id: '1', key: 'person-1', name: 'Alex', initials: 'A', type: 'WITNESS', relationshipLabel: null,
      dialogueAvailable: true, publicDescription: '', personality: '', hiddenBackground: '', openingMessage: '',
      promptMarkdown: '', timelineMarkdown: '', demoReply: '', sortOrder: 0, knownFactKeys: [],
      revealableFactKeys: [], factRevealConditions: {}, priorStatementEvidenceKey: null },
    { id: '2', key: 'person-2', name: 'Blair', initials: 'B', type: 'SUSPECT', relationshipLabel: null,
      dialogueAvailable: true, publicDescription: '', personality: '', hiddenBackground: '', openingMessage: '',
      promptMarkdown: '', timelineMarkdown: '', demoReply: '', sortOrder: 1, knownFactKeys: [],
      revealableFactKeys: [], factRevealConditions: {}, priorStatementEvidenceKey: null },
  ],
  facts: [{ key: 'fact-1', title: 'Fact', description: null, publiclyKnown: true, relatedCharacterKeys: ['person-1'] }],
  evidence: [], events: [], states: [], rules: [],
  timeline: [{ id: 'timeline-1', key: 'timeline-1', title: 'Shared trip', description: '', locationLabel: '',
    occurredAt: '2026-01-01T10:00:00Z', endAt: '2026-01-01T11:00:00Z', displayTime: '', sortOrder: 0,
    characterKeys: ['person-1', 'person-2'], publiclyKnown: false,
    knowledge: [{ characterKey: 'person-1', concealed: false, coverStory: null, revealCondition: {} }] }],
  relationships: [{ knowerCharacterKey: 'person-1', knownCharacterKey: 'person-2', knows: true,
    relationshipLabel: null, viewOfCharacter: null, relatedFactKeys: [], relatedEvents: [] }],
});

test('lists historical event names and display evidence numbers that block deletion', () => {
  const document = story();
  document.events = [
    { key: 'event-1', date: '2026-01-01', time: null, title: 'The first warning', description: null,
      sortOrder: 0, characterKeys: ['person-1'], publiclyKnown: false, knowledge: [] },
    { key: 'event-2', date: '2026-01-02', time: null, title: 'The concealed meeting', description: null,
      sortOrder: 1, characterKeys: ['person-2'], publiclyKnown: false,
      knowledge: [{ characterKey: 'person-1', concealed: true, coverStory: 'Nothing', revealCondition: {} }] },
  ];
  document.evidence = [
    { key: '10', title: 'Unrelated', description: '', type: 'DOCUMENT', contentMarkdown: '', fileUrl: '',
      initialVisible: false, sortOrder: 0, relatedFactKeys: [], relatedCharacterKeys: [] },
    { key: '20', title: 'Related', description: '', type: 'DOCUMENT', contentMarkdown: '', fileUrl: '',
      initialVisible: false, sortOrder: 1, relatedFactKeys: [], relatedCharacterKeys: ['person-1'] },
  ];

  assert.deepEqual(characterDeletionImpact(document, 'person-1'), {
    historicalEventNames: ['The first warning', 'The concealed meeting'],
    evidenceNumbers: ['Evidence-02'],
    timelineEntryCount: 1,
    blocked: true,
  });
  assert.throws(() => removeCharacterFromDocument(document, 'person-1'), /still has related/);
});

test('removes the character, their fact links, relationships, and timeline presence', () => {
  const result = removeCharacterFromDocument(story(), 'person-1');

  assert.deepEqual(result.characters.map((item) => item.key), ['person-2']);
  assert.deepEqual(result.facts[0].relatedCharacterKeys, []);
  assert.deepEqual(result.relationships, []);
  assert.deepEqual(result.timeline[0].characterKeys, ['person-2']);
  assert.deepEqual(result.timeline[0].knowledge, []);
});

test('deletes timeline entries that only belonged to the removed character', () => {
  const document = story();
  document.timeline[0].characterKeys = ['person-1'];

  assert.deepEqual(removeCharacterFromDocument(document, 'person-1').timeline, []);
});
