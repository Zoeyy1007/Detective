'use client';

import { useEffect, useState } from 'react';
import type {
  CharacterDocument, EventDocument, FactDocument, RelationshipDocument, RelationshipEventDocument, TimelineDocument,
} from './creator-api';

type StoryEvent = EventDocument | TimelineDocument;

type Props = {
  characters: CharacterDocument[];
  relationships: RelationshipDocument[];
  facts: FactDocument[];
  events: StoryEvent[];
  readOnly: boolean;
  onChange: (relationships: RelationshipDocument[]) => void;
};

export function RelationshipMatrix({ characters, relationships, facts, events, readOnly, onChange }: Props) {
  const [selectedPair, setSelectedPair] = useState<[string, string] | null>(null);
  const first = characters.find((character) => character.key === selectedPair?.[0]);
  const second = characters.find((character) => character.key === selectedPair?.[1]);

  useEffect(() => {
    if (!selectedPair) return;
    const closeOnEscape = (event: KeyboardEvent) => { if (event.key === 'Escape') setSelectedPair(null); };
    window.addEventListener('keydown', closeOnEscape);
    return () => window.removeEventListener('keydown', closeOnEscape);
  }, [selectedPair]);

  function relationship(from: string, to: string) {
    return relationships.find((item) => item.knowerCharacterKey === from && item.knownCharacterKey === to);
  }

  function changeDirection(from: string, to: string, next: RelationshipDocument | null) {
    onChange([
      ...relationships.filter((item) => item.knowerCharacterKey !== from || item.knownCharacterKey !== to),
      ...(next ? [next] : []),
    ]);
  }

  return <div className="relationship-section">
    <div className="editor-heading"><p className="eyebrow">Cast connections</p><h2>Relationship matrix</h2><p>Read each cell from its row person to its column person. Click a pair to edit both directions.</p></div>
    {characters.length < 2 ? <p className="relationship-empty">Add at least two characters to define relationships.</p> :
      <div className="relationship-matrix-scroll"><table className="relationship-matrix">
        <thead><tr><th scope="col">Knower ↓ / Known person →</th>{characters.map((person) => <th key={person.key} scope="col">{person.name || 'Unnamed'}</th>)}</tr></thead>
        <tbody>{characters.map((from) => <tr key={from.key}><th scope="row">{from.name || 'Unnamed'}</th>{characters.map((to) => {
          if (from.key === to.key) return <td key={to.key} className="relationship-self" aria-label={`${from.name} is themselves`}>—</td>;
          const known = Boolean(relationship(from.key, to.key)?.knows);
          return <td key={to.key}><button type="button" className={known ? 'relationship-knows' : 'relationship-unknown'}
            aria-label={`${from.name || from.key} ${known ? 'knows' : 'does not know'} ${to.name || to.key}. Edit both directions.`}
            onClick={() => setSelectedPair([from.key, to.key])}>{known ? 'Knows' : 'Doesn’t know'}</button></td>;
        })}</tr>)}</tbody>
      </table></div>}
    {first && second && <div className="relationship-overlay" role="presentation" onMouseDown={(event) => { if (event.target === event.currentTarget) setSelectedPair(null); }}>
      <div className="relationship-dialog" role="dialog" aria-modal="true" aria-label={`${first.name} and ${second.name} relationship`}>
        <header><div><p className="eyebrow">Two perspectives</p><h3>{first.name} ↔ {second.name}</h3></div><button type="button" autoFocus aria-label="Close relationship editor" onClick={() => setSelectedPair(null)}>×</button></header>
        <div className="relationship-directions">
          <DirectionEditor from={first} to={second} value={relationship(first.key, second.key)} facts={facts} events={events} readOnly={readOnly} onChange={(next) => changeDirection(first.key, second.key, next)} />
          <DirectionEditor from={second} to={first} value={relationship(second.key, first.key)} facts={facts} events={events} readOnly={readOnly} onChange={(next) => changeDirection(second.key, first.key, next)} />
        </div>
        <footer><small>Use Save draft to store these changes.</small><button type="button" onClick={() => setSelectedPair(null)}>Done</button></footer>
      </div>
    </div>}
  </div>;
}

function DirectionEditor({ from, to, value, facts, events, readOnly, onChange }: {
  from: CharacterDocument; to: CharacterDocument; value?: RelationshipDocument;
  facts: FactDocument[];
  events: StoryEvent[]; readOnly: boolean; onChange: (value: RelationshipDocument | null) => void;
}) {
  const availableEvents = events.filter((event) => event.publiclyKnown
    || event.knowledge.some((item) => item.characterKey === from.key));
  const availableFacts = facts.filter((fact) => fact.publiclyKnown
    || from.knownFactKeys.includes(fact.key) || from.revealableFactKeys.includes(fact.key));

  function patch(changes: Partial<RelationshipDocument>) {
    if (!value) return;
    onChange({ ...value, ...changes });
  }

  function setKnows(knows: boolean) {
    if (knows) {
      onChange(value ? { ...value, knows: true } : {
        knowerCharacterKey: from.key, knownCharacterKey: to.key,
        knows: true, relationshipLabel: '', viewOfCharacter: '', relatedFactKeys: [], relatedEvents: [],
      });
    } else if (!value || ((!value.relationshipLabel && !value.viewOfCharacter
      && !value.relatedFactKeys.length && !value.relatedEvents.length)
      || window.confirm(`Mark this direction unknown and clear its relationship details and links?`))) {
      onChange({
        ...(value || { knowerCharacterKey: from.key, knownCharacterKey: to.key }),
        knows: false, relationshipLabel: '', viewOfCharacter: '', relatedFactKeys: [], relatedEvents: [],
      });
    }
  }

  function setFact(factKey: string, included: boolean) {
    if (!value) return;
    patch({ relatedFactKeys: included
      ? [...value.relatedFactKeys, factKey]
      : value.relatedFactKeys.filter((key) => key !== factKey) });
  }

  function setEvent(eventKey: string, included: boolean) {
    if (!value) return;
    patch({ relatedEvents: included
      ? [...value.relatedEvents, { eventKey, interpretation: '' }]
      : value.relatedEvents.filter((item) => item.eventKey !== eventKey) });
  }

  function setInterpretation(eventKey: string, interpretation: string) {
    if (!value) return;
    patch({ relatedEvents: value.relatedEvents.map((item): RelationshipEventDocument => item.eventKey === eventKey
      ? { ...item, interpretation } : item) });
  }

  return <section className="relationship-direction">
    <h4>{from.name || 'Unnamed'} → {to.name || 'Unnamed'}</h4>
    <label className="field"><span>Does {from.name || 'this person'} know {to.name || 'the other person'}?</span>
      <select value={value?.knows ? 'yes' : 'no'} disabled={readOnly} onChange={(event) => setKnows(event.target.value === 'yes')}>
        <option value="no">No</option><option value="yes">Yes</option>
      </select></label>
    {value?.knows && <>
      <p><small>Labels and views are always safe to reveal. Put secret details in a private fact below.</small></p>
      <label className="field"><span>{from.name} is {to.name}’s… · optional, public-safe</span>
        <input value={value.relationshipLabel || ''} disabled={readOnly} onChange={(event) => patch({ relationshipLabel: event.target.value })} placeholder="Teammate, cousin, rival…" /></label>
      <label className="field"><span>How does {from.name} think of {to.name}? · optional, public-safe</span>
        <textarea rows={3} value={value.viewOfCharacter || ''} disabled={readOnly} onChange={(event) => patch({ viewOfCharacter: event.target.value })} placeholder="I think they are selfish because…" /></label>
      <div className="relationship-event-picker"><b>Related facts · optional</b><p>Link a private fact for secret relationship detail. Its existing character reveal rule is reused.</p>
        {value.relatedFactKeys.length ? <div className="relationship-selected-list">{value.relatedFactKeys.map((key) => {
          const fact = facts.find((item) => item.key === key);
          return <div key={key} className="relationship-selected-item"><span>{fact?.title || key}{!availableFacts.some((item) => item.key === key) && <small> · No longer known to {from.name}</small>}</span><button type="button" disabled={readOnly} aria-label={`Remove related fact ${fact?.title || key}`} onClick={() => setFact(key, false)}>Remove</button></div>;
        })}</div> : <em>No related facts selected.</em>}
        {!readOnly && availableFacts.length > 0 && <details className="relationship-multiselect"><summary>Select facts ({value.relatedFactKeys.length} selected)</summary>
          <div className="relationship-multiselect-options">{availableFacts.map((fact) => <label key={fact.key} className="relationship-multiselect-option"><input type="checkbox" checked={value.relatedFactKeys.includes(fact.key)} onChange={(input) => setFact(fact.key, input.target.checked)} /><span>{fact.title || fact.key}</span><small>{fact.publiclyKnown ? 'Public fact' : 'Private fact'}</small></label>)}</div>
        </details>}
        {!availableFacts.length && <em>No facts available. Add a known or revealable fact to {from.name} in Characters first.</em>}
      </div>
      <div className="relationship-event-picker"><b>Related events · optional</b><p>Select events {from.name} knows. Add their interpretation if it explains this view.</p>
        {value.relatedEvents.length ? <div className="relationship-selected-list">{value.relatedEvents.map((link) => {
          const event = events.find((item) => item.key === link.eventKey);
          const eligible = availableEvents.some((item) => item.key === link.eventKey);
          return <div key={link.eventKey} className="relationship-selected-event"><div className="relationship-selected-item"><span>{event?.title || link.eventKey}{!eligible && <small> · No longer known to {from.name}</small>}</span><button type="button" disabled={readOnly} aria-label={`Remove related event ${event?.title || link.eventKey}`} onClick={() => setEvent(link.eventKey, false)}>Remove</button></div>
            <textarea aria-label={`${from.name}'s interpretation of ${event?.title || link.eventKey}`} rows={2} disabled={readOnly} value={link.interpretation || ''} onChange={(input) => setInterpretation(link.eventKey, input.target.value)} placeholder="What did this event mean to them?" /></div>;
        })}</div> : <em>No related events selected.</em>}
        {!readOnly && availableEvents.length > 0 && <details className="relationship-multiselect"><summary>Select events ({value.relatedEvents.length} selected)</summary>
          <div className="relationship-multiselect-options">{availableEvents.map((event) => <label key={event.key} className="relationship-multiselect-option"><input type="checkbox" checked={value.relatedEvents.some((item) => item.eventKey === event.key)} onChange={(input) => setEvent(event.key, input.target.checked)} /><span>{event.title || event.key}</span><small>{'date' in event ? 'Earlier event' : 'Timeline event'}</small></label>)}</div>
        </details>}
        {!availableEvents.length && <em>No events are currently known to {from.name}.</em>}
      </div>
    </>}
  </section>;
}
