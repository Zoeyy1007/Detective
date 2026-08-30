'use client';

import type { CharacterDocument, EventKnowledgeDocument } from './creator-api';

type Props = {
  groupId: string;
  characters: CharacterDocument[];
  publiclyKnown: boolean;
  knowledge: EventKnowledgeDocument[];
  onPubliclyKnown: (value: boolean) => void;
  onKnowledge: (value: EventKnowledgeDocument[]) => void;
};

export function EventKnowledgeEditor({ groupId, characters, publiclyKnown, knowledge, onPubliclyKnown, onKnowledge }: Props) {
  function toggleKnown(characterKey: string) {
    const existing = knowledge.find((item) => item.characterKey === characterKey);
    onKnowledge(existing
      ? knowledge.filter((item) => item.characterKey !== characterKey)
      : [...knowledge, { characterKey, concealed: false, coverStory: null }]);
  }

  function updateKnowledge(characterKey: string, patch: Partial<EventKnowledgeDocument>) {
    onKnowledge(knowledge.map((item) => item.characterKey === characterKey ? { ...item, ...patch } : item));
  }

  return <div className="event-knowledge-editor">
    <fieldset className="event-public-field">
      <legend>Publicly known</legend>
      <p>Public events are searchable by the case assistant from the beginning.</p>
      <div className="timeline-choice-row">
        <label className={!publiclyKnown ? 'selected' : ''}><input type="radio" name={`public-${groupId}`} checked={!publiclyKnown} onChange={() => onPubliclyKnown(false)} />No</label>
        <label className={publiclyKnown ? 'selected' : ''}><input type="radio" name={`public-${groupId}`} checked={publiclyKnown} onChange={() => onPubliclyKnown(true)} />Yes</label>
      </div>
    </fieldset>

    <div className="participant-field event-known-by"><span>Known by</span><p>Select characters who know this event occurred. This is separate from the people involved in it.</p><div>{characters.map((character) => {
      const selected = knowledge.some((item) => item.characterKey === character.key);
      return <label key={character.key} className={selected ? 'selected' : ''}><input type="checkbox" checked={selected} onChange={() => toggleKnown(character.key)} /><b>{character.initials || character.name.slice(0, 2).toUpperCase()}</b><span>{character.name || character.key}</span></label>;
    })}</div></div>

    {knowledge.length > 0 && <div className="event-knowledge-list">{knowledge.map((item) => {
      const character = characters.find((candidate) => candidate.key === item.characterKey);
      return <fieldset className="event-knowledge-card" key={item.characterKey}>
        <legend>{character?.name || item.characterKey}</legend>
        <div className="event-knowledge-card-row"><div><b>Will conceal or lie?</b><small>Until the game records this event as discovered.</small></div><div className="timeline-choice-row">
          <label className={!item.concealed ? 'selected' : ''}><input type="radio" name={`conceal-${groupId}-${item.characterKey}`} checked={!item.concealed} onChange={() => updateKnowledge(item.characterKey, { concealed: false, coverStory: null })} />No</label>
          <label className={item.concealed ? 'selected' : ''}><input type="radio" name={`conceal-${groupId}-${item.characterKey}`} checked={item.concealed} onChange={() => updateKnowledge(item.characterKey, { concealed: true })} />Yes</label>
        </div></div>
        {item.concealed && <label className="field"><span>Excuse or cover story</span><textarea required rows={3} value={item.coverStory || ''} onChange={(event) => updateKnowledge(item.characterKey, { coverStory: event.target.value })} placeholder={`What will ${character?.name || 'this character'} claim happened instead?`} /></label>}
      </fieldset>;
    })}</div>}
  </div>;
}
