'use client';

import { useCallback, useEffect, useMemo, useState } from 'react';
import Link from 'next/link';
import {
  creatorApi, logout, type AuthUser, type CharacterDocument, type EvidenceDocument,
  type EventDocument, type FactDocument, type StoryDocument, type StoryListItem,
} from './creator-api';
import { VisualTimeline } from './visual-timeline';
import { GameStateEditor } from './game-state-editor';
import { EventKnowledgeEditor } from './event-knowledge-editor';
import { RevealConditionEditor } from './reveal-condition-editor';
import { RelationshipMatrix } from './relationship-matrix';
import { nextEvidenceKey } from './evidence-key';
import { characterDeletionImpact, removeCharacterFromDocument } from './character-deletion';

type Tab = 'story' | 'characters' | 'relationships' | 'facts' | 'evidence' | 'timeline' | 'events' | 'state';
const tabs: Array<{ id: Tab; label: string; icon: string }> = [
  { id: 'story', label: 'Story', icon: '⌂' }, { id: 'characters', label: 'Characters', icon: '◎' },
  { id: 'relationships', label: 'Relationships', icon: '↔' },
  { id: 'facts', label: 'Facts', icon: '◆' }, { id: 'evidence', label: 'Evidence', icon: '▣' },
  { id: 'timeline', label: 'Timeline', icon: '↦' }, { id: 'events', label: 'Events', icon: '◷' },
  { id: 'state', label: 'Game state', icon: '⌘' },
];
const value = (text: string | null | undefined) => text ?? '';
const EVENT_MONTHS = Array.from({ length: 12 }, (_, index) => index + 1);
const EVENT_YEARS = Array.from({ length: new Date().getFullYear() - 1899 }, (_, index) => new Date().getFullYear() - index);
const padDatePart = (part: number) => String(part).padStart(2, '0');

export function CreatorDashboard({ user, onLogout }: { user: AuthUser; onLogout: () => void }) {
  const [stories, setStories] = useState<StoryListItem[]>([]);
  const [document, setDocument] = useState<StoryDocument | null>(null);
  const [selectedId, setSelectedId] = useState('');
  const [tab, setTab] = useState<Tab>('story');
  const [busy, setBusy] = useState(false);
  const [railHidden, setRailHidden] = useState(false);
  const [status, setStatus] = useState('Connecting to the Java authoring service…');
  const [saveError, setSaveError] = useState('');
  const [showNew, setShowNew] = useState(false);
  const [newStory, setNewStory] = useState({ title: '' });
  const [pendingCharacterKey, setPendingCharacterKey] = useState<string | null>(null);

  const refreshList = useCallback(async (preferred?: string) => {
    const list = await creatorApi.list();
    setStories(list);
    const next = preferred || selectedId || list[0]?.id || '';
    setSelectedId(next);
    if (next) setDocument(await creatorApi.get(next));
    setStatus(list.length ? 'All changes are stored in PostgreSQL.' : 'Create the first editable story draft.');
  }, [selectedId]);

  useEffect(() => {
    let cancelled = false;
    creatorApi.list().then(async (list) => {
      const first = list[0]?.id || '';
      const loaded = first ? await creatorApi.get(first) : null;
      if (cancelled) return;
      setStories(list); setSelectedId(first); setDocument(loaded);
      setStatus(list.length ? 'All changes are stored in PostgreSQL.' : 'Create the first editable story draft.');
    }).catch((error: Error) => { if (!cancelled) setStatus(error.message); });
    return () => { cancelled = true; };
  }, []);

  async function chooseStory(id: string) {
    setSelectedId(id); setBusy(true); setStatus('Loading story version…');
    try { setDocument(await creatorApi.get(id)); setStatus('Story loaded from PostgreSQL.'); }
    catch (error) { setStatus(error instanceof Error ? error.message : 'Could not load story.'); }
    finally { setBusy(false); }
  }

  function update(patch: Partial<StoryDocument>) { setDocument((current) => current ? { ...current, ...patch } : current); }
  function updateVersion(patch: Partial<StoryDocument['version']>) {
    setDocument((current) => current ? { ...current, version: { ...current.version, ...patch } } : current);
  }
  function updateItem<K extends 'characters' | 'facts' | 'evidence' | 'timeline' | 'events' | 'rules'>(
    collection: K, index: number, patch: Partial<StoryDocument[K][number]>,
  ) {
    setDocument((current) => current ? {
      ...current,
      [collection]: current[collection].map((item, itemIndex) => itemIndex === index ? { ...item, ...patch } : item),
    } : current);
  }
  function removeItem(collection: 'characters' | 'facts' | 'evidence' | 'timeline' | 'events' | 'rules', index: number) {
    if (collection === 'characters') {
      const characterKey = document?.characters[index]?.key;
      if (characterKey) setPendingCharacterKey(characterKey);
      return;
    }
    setDocument((current) => {
      if (!current) return current;
      return {
        ...current, [collection]: current[collection].filter((_, itemIndex) => itemIndex !== index),
      };
    });
  }

  function confirmCharacterRemoval() {
    if (!pendingCharacterKey) return;
    setDocument((current) => current ? removeCharacterFromDocument(current, pendingCharacterKey) : current);
    setPendingCharacterKey(null);
  }

  async function save() {
    if (!document) return; setBusy(true); setSaveError(''); setStatus('Validating and saving the draft…');
    try {
      const saved = await creatorApi.save(document);
      const omitted = omittedDraftContent(document, saved);
      if (omitted.length) {
        throw new Error(`The backend did not persist: ${omitted.join(', ')}. Your unsaved work is still open in this browser tab. Restart the Java backend and save again.`);
      }
      setDocument(saved); await refreshList(saved.id); setStatus('Draft saved to PostgreSQL.');
    } catch (error) {
      const message = error instanceof Error ? error.message : 'Could not save the draft.';
      setSaveError(message); setStatus(message);
    }
    finally { setBusy(false); }
  }
  async function makeDraft() {
    if (!document) return; setBusy(true);
    try { const draft = await creatorApi.draft(document.id); setDocument(draft); await refreshList(draft.id); setStatus(`Draft v${draft.version.versionNumber} is ready.`); }
    catch (error) { setStatus(error instanceof Error ? error.message : 'Could not create a draft.'); }
    finally { setBusy(false); }
  }
  async function publish() {
    if (!document) return; setBusy(true); setStatus('Validating the story package…');
    try { const published = await creatorApi.publish(document.id); setDocument(published); await refreshList(published.id); setStatus(`Version ${published.version.versionNumber} is published.`); }
    catch (error) { setStatus(error instanceof Error ? error.message : 'Could not publish this version.'); }
    finally { setBusy(false); }
  }
  async function createStory(event: React.FormEvent) {
    event.preventDefault(); setBusy(true);
    try {
      const created = await creatorApi.create(newStory); setShowNew(false);
      setNewStory({ title: '' });
      await refreshList(created.id); setStatus('New draft created. Add its story and game content.');
    } catch (error) { setStatus(error instanceof Error ? error.message : 'Could not create the story.'); }
    finally { setBusy(false); }
  }

  const counts = useMemo(() => document ? {
    characters: document.characters.length, facts: document.facts.length, evidence: document.evidence.length,
    timeline: document.timeline.length, events: document.events.length,
    relationships: document.relationships.length,
    state: document.states.length, rules: document.rules.length,
  } : null, [document]);
  const draft = document?.version.status === 'DRAFT';
  const pendingCharacter = document?.characters.find((character) => character.key === pendingCharacterKey) || null;
  const deletionImpact = document && pendingCharacterKey
    ? characterDeletionImpact(document, pendingCharacterKey)
    : null;

  return <main className={`creator-shell ${railHidden ? 'rail-hidden' : ''}`}>
    <aside className="project-rail" id="creator-story-rail">
      <div className="brand"><span className="brand-mark">G</span><div><strong>Greywick</strong><small>Story workshop</small></div></div>
      <button className="new-story" onClick={() => setShowNew((shown) => !shown)}>＋ New story</button>
      {showNew && <form className="new-form" onSubmit={createStory}>
        <input aria-label="New story name" placeholder="Story name" required value={newStory.title} onChange={(event) => setNewStory({ title: event.target.value })} />
        <button disabled={busy}>Create draft</button>
      </form>}
      <p className="rail-label">Stories</p>
      <nav className="story-list" aria-label="Stories">{stories.map((story) => <button key={story.id} className={story.id === selectedId ? 'active' : ''} onClick={() => chooseStory(story.id)}>
        <span>{story.sample ? 'S' : 'D'}</span><div><strong>{story.title}</strong><small>{story.sample ? 'sample story' : 'creator story'} · {story.versionStatus.toLowerCase()} · v{story.versionNumber}</small></div>
      </button>)}</nav>
      <div className="rail-foot"><span className="connection-dot" /> Java API + PostgreSQL</div>
    </aside>

    <section className="workspace">
      <header className="topbar"><div className="topbar-leading"><button type="button" className="rail-toggle-button" onClick={() => setRailHidden((hidden) => !hidden)} aria-expanded={!railHidden} aria-controls="creator-story-rail">{railHidden ? '→ Show stories' : '← Hide stories'}</button><div><p>Creator dashboard</p><h1>{document?.title || 'Detective story platform'}</h1></div></div><div className="top-actions">
        {document && <span className={`status-chip ${draft ? 'draft' : 'published'}`}>{document.version.status} · V{document.version.versionNumber}</span>}
        {document && document.owned && !draft && <button className="secondary" disabled={busy} onClick={makeDraft}>Create editable draft</button>}
        {document && document.owned && draft && <button className="secondary" disabled={busy} onClick={save}>Save draft</button>}
        {document && document.owned && draft && <button className="primary" disabled={busy} onClick={publish}>Publish version</button>}
        {user.backstageAdmin && <Link className="backstage-link" href="/backstage">Backstage</Link>}
        <button className="account-button" title={user.email} onClick={async () => { await logout(); onLogout(); }}>{user.displayName}<span>Sign out</span></button>
      </div></header>

      {document ? <>
        {saveError && <div className="save-error-banner" role="alert"><b>Draft not saved</b><span>{saveError}</span></div>}
        <nav className="editor-tabs" aria-label="Story editors">{tabs.map((item) => {
          const count = item.id === 'story' ? null : counts?.[item.id];
          return <button key={item.id} className={tab === item.id ? 'active' : ''} onClick={() => setTab(item.id)}><span>{item.icon}</span>{item.label}{count !== null && count !== undefined && <b>{count}</b>}</button>;
        })}</nav>
        <div className="content-grid"><section className="editor-panel">
          {!document.owned && <div className="read-only-banner">This sample belongs to the system testing user and is available as a read-only reference.</div>}
          {document.owned && !draft && <div className="read-only-banner">This is a published snapshot. Create a draft version before editing.</div>}
          {tab === 'relationships' && <RelationshipMatrix characters={document.characters} relationships={document.relationships} facts={document.facts} events={[...document.events, ...document.timeline]} readOnly={!document.owned || !draft || busy} onChange={(relationships) => update({ relationships })} />}
          <fieldset disabled={!document.owned || !draft || busy}>
            {tab === 'story' && <StoryEditor document={document} update={update} updateVersion={updateVersion} />}
            {tab === 'characters' && <CharactersEditor items={document.characters} facts={document.facts} evidence={document.evidence} update={(i, p) => updateItem('characters', i, p)} remove={(i) => removeItem('characters', i)} add={() => update({ characters: [...document.characters, freshCharacter(document.characters.length)] })} />}
            {tab === 'facts' && <FactsEditor items={document.facts} characters={document.characters} update={(i, p) => updateItem('facts', i, p)} remove={(i) => removeItem('facts', i)} add={() => update({ facts: [...document.facts, freshFact()] })} />}
            {tab === 'evidence' && <EvidenceEditor items={document.evidence} characters={document.characters} update={(i, p) => updateItem('evidence', i, p)} remove={(i) => removeItem('evidence', i)} add={() => update({ evidence: [...document.evidence, freshEvidence(nextEvidenceKey(document.evidence), document.evidence.length)] })} />}
            {tab === 'timeline' && <VisualTimeline key={`${document.id}-${document.version.id}`} items={document.timeline} characters={document.characters} evidence={document.evidence} facts={document.facts} timelineStartDate={document.version.timelineStartDate} onStartDate={(timelineStartDate) => updateVersion({ timelineStartDate })} update={(i, p) => updateItem('timeline', i, p)} remove={(i) => removeItem('timeline', i)} add={(item) => update({ timeline: [...document.timeline, item] })} />}
            {tab === 'events' && <EventsEditor items={document.events} characters={document.characters} evidence={document.evidence} facts={document.facts} update={(i, p) => updateItem('events', i, p)} remove={(i) => removeItem('events', i)} add={() => update({ events: [...document.events, freshEvent(document.events.length)] })} />}
            {tab === 'state' && <GameStateEditor key={`${document.id}-${document.version.id}`} states={document.states} timeline={document.timeline} events={document.events} characters={document.characters} evidence={document.evidence} onChange={(states) => update({ states })} />}
          </fieldset>
        </section></div>
      </> : <div className="empty-state"><div>⌁</div><h2>No story selected</h2><p>Create a draft to begin building a playable case.</p></div>}
      <footer className="statusbar" role="status"><span className={busy ? 'spinner' : 'connection-dot'} />{status}</footer>
    </section>
    {pendingCharacter && deletionImpact && <CharacterDeletionDialog
      characterName={pendingCharacter.name || 'this character'}
      impact={deletionImpact}
      close={() => setPendingCharacterKey(null)}
      confirm={confirmCharacterRemoval}
    />}
  </main>;
}

function CharacterDeletionDialog({ characterName, impact, close, confirm }: {
  characterName: string;
  impact: ReturnType<typeof characterDeletionImpact>;
  close: () => void;
  confirm: () => void;
}) {
  return <div className="character-delete-overlay" role="presentation">
    <section className="character-delete-dialog" role="dialog" aria-modal="true" aria-labelledby="character-delete-title">
      <header><div><p>CHARACTER DELETION CHECK</p><h2 id="character-delete-title">Remove {characterName}?</h2></div><button type="button" onClick={close} aria-label="Close character deletion check">×</button></header>
      {impact.blocked ? <div className="character-delete-content">
        <p className="character-delete-warning">The following historical events and evidence still contain information related to this person. Remove this character from those items before deleting the character.</p>
        {impact.historicalEventNames.length > 0 && <div><h3>Historical events</h3><ul>{impact.historicalEventNames.map((name, index) => <li key={`${name}-${index}`}>{name}</li>)}</ul></div>}
        {impact.evidenceNumbers.length > 0 && <div><h3>Evidence</h3><ul>{impact.evidenceNumbers.map((number) => <li key={number}>{number}</li>)}</ul></div>}
        <p>Removing this character also removes them from their timeline entries.</p>
      </div> : <div className="character-delete-content">
        <p>Removing this character also removes them from their timeline entries.</p>
        {impact.timelineEntryCount > 0 && <p className="character-delete-note">{impact.timelineEntryCount} timeline {impact.timelineEntryCount === 1 ? 'entry includes' : 'entries include'} this character. Shared entries will remain for the other characters.</p>}
      </div>}
      <footer><button type="button" onClick={close}>Cancel</button>{!impact.blocked && <button type="button" className="danger" onClick={confirm}>Remove character</button>}</footer>
    </section>
  </div>;
}

function StoryEditor({ document, update, updateVersion }: { document: StoryDocument; update: (p: Partial<StoryDocument>) => void; updateVersion: (p: Partial<StoryDocument['version']>) => void }) {
  return <EditorFrame eyebrow="Case file" title="Story foundation" description="Define the player introduction, shared rules, and facts everyone knows when the case begins. Blank world fields use a modern-day baseline; put notable crime-scene surroundings in Evidence.">
    <Field label="Story name"><input value={document.title} onChange={(e) => update({ title: e.target.value })} /></Field>
    <Field label="Description · optional"><textarea rows={3} value={value(document.description)} onChange={(e) => update({ description: e.target.value })} /></Field>
    <Field label="Player introduction (Markdown) · optional" hint="Opening text shown to the player. It is not automatically used as model context."><textarea rows={7} value={value(document.version.introMarkdown)} onChange={(e) => updateVersion({ introMarkdown: e.target.value })} /></Field>
    <div className="form-grid">
      <Field label="Social norms (Markdown) · optional" hint="Only note meaningful departures from present-day etiquette, status, taboos, or consequences."><textarea rows={6} value={value(document.version.socialNormsMarkdown)} onChange={(e) => updateVersion({ socialNormsMarkdown: e.target.value })} /></Field>
      <Field label="World rules (Markdown) · optional" hint="Only note meaningful departures from modern technology, medicine, forensics, law, or physical reality."><textarea rows={6} value={value(document.version.worldRulesMarkdown)} onChange={(e) => updateVersion({ worldRulesMarkdown: e.target.value })} /></Field>
      <Field label="Initial public facts (Markdown) · optional" hint="Case facts everyone knows when play begins. Do not include secrets, private knowledge, or the solution."><textarea rows={6} value={value(document.version.initialPublicFactsMarkdown)} onChange={(e) => updateVersion({ initialPublicFactsMarkdown: e.target.value })} /></Field>
      <Field label="Research notes (Markdown) · optional" hint="Private author notes that are not shown to players or added to dialogue context."><textarea rows={6} value={value(document.version.researchNotesMarkdown)} onChange={(e) => updateVersion({ researchNotesMarkdown: e.target.value })} /></Field>
    </div>
  </EditorFrame>;
}

function CharactersEditor({ items, facts, evidence, update, remove, add }: { items: CharacterDocument[]; facts: FactDocument[]; evidence: EvidenceDocument[]; update: (i: number, p: Partial<CharacterDocument>) => void; remove: (i: number) => void; add: () => void }) {
  const hasVictim = items.some((item) => item.type === 'VICTIM');
  return <EditorFrame eyebrow="Cast" title="Character editor" description="Author each persona here and choose the victim using Type. Internal character identifiers are generated automatically.">
    <CardList addLabel="Add character" add={add}>{items.map((item, index) => <EditorCard key={`${item.id || item.key}-${index}`} title={item.name || 'Untitled character'} subtitle={`${item.type} ${String(index + 1).padStart(2, '0')}`} remove={() => remove(index)}>
      <div className="form-grid">
        <Field label="Name"><input value={item.name} onChange={(event) => update(index, { name: event.target.value })} /></Field>
        <Field label="Initials · optional"><input value={item.initials} onChange={(event) => update(index, { initials: event.target.value })} /></Field>
        <Field label="Type"><select value={item.type} onChange={(event) => update(index, { type: event.target.value, relationshipLabel: event.target.value === 'OTHER' ? value(item.relationshipLabel) : '' })}><option value="WITNESS">Witness</option><option value="SUSPECT">Suspect</option><option value="VICTIM" disabled={hasVictim && item.type !== 'VICTIM'}>Victim</option><option value="OTHER">Other</option></select></Field>
        <Field label="Available for dialogue" hint="Unavailable characters remain part of facts, evidence, and events, but players cannot open a chat with them."><select required value={item.dialogueAvailable === null ? '' : item.dialogueAvailable ? 'AVAILABLE' : 'UNAVAILABLE'} onChange={(event) => update(index, { dialogueAvailable: event.target.value === '' ? null : event.target.value === 'AVAILABLE' })}><option value="">Choose availability</option><option value="AVAILABLE">Available</option><option value="UNAVAILABLE">Unavailable</option></select></Field>
      </div>
      {item.type === 'OTHER' && <Field label="Specific relationship"><input required value={value(item.relationshipLabel)} onChange={(event) => update(index, { relationshipLabel: event.target.value })} placeholder="Victim's neighbor, coworker, family friend…" /></Field>}
      <Field label="Public description · optional"><textarea rows={2} value={item.publicDescription} onChange={(event) => update(index, { publicDescription: event.target.value })} /></Field>
      <div className="form-grid"><Field label="Personality · optional"><textarea rows={4} value={item.personality} onChange={(event) => update(index, { personality: event.target.value })} /></Field><Field label="Hidden background · optional"><textarea rows={4} value={item.hiddenBackground} onChange={(event) => update(index, { hiddenBackground: event.target.value })} /></Field></div>
      <Field label="Private prompt (Markdown) · optional"><textarea rows={6} value={item.promptMarkdown} onChange={(event) => update(index, { promptMarkdown: event.target.value })} /></Field>
      <div className="character-fact-knowledge"><span>Fact knowledge and disclosure</span><p>Choose private facts this character knows, whether they may reveal them, and what unlocks disclosure.</p>
        {facts.map((fact) => {
          const known = item.knownFactKeys.includes(fact.key);
          const revealable = item.revealableFactKeys.includes(fact.key);
          return <fieldset key={fact.key} className="character-fact-card"><legend>{fact.title || fact.key}{fact.publiclyKnown ? ' · public' : ' · private'}</legend>
            <div className="character-fact-actions"><Check label="Character knows this fact" checked={known} onChange={(checked) => update(index, checked
              ? { knownFactKeys: [...item.knownFactKeys, fact.key] }
              : { knownFactKeys: item.knownFactKeys.filter((key) => key !== fact.key), revealableFactKeys: item.revealableFactKeys.filter((key) => key !== fact.key), factRevealConditions: Object.fromEntries(Object.entries(item.factRevealConditions || {}).filter(([key]) => key !== fact.key)) })} />
            {known && <Check label="May reveal this fact" checked={revealable} onChange={(checked) => update(index, { revealableFactKeys: checked ? [...item.revealableFactKeys, fact.key] : item.revealableFactKeys.filter((key) => key !== fact.key), factRevealConditions: checked ? item.factRevealConditions || {} : Object.fromEntries(Object.entries(item.factRevealConditions || {}).filter(([key]) => key !== fact.key)) })} />}</div>
            {revealable && <RevealConditionEditor condition={item.factRevealConditions?.[fact.key] || {}} evidence={evidence} facts={facts} emptyLabel="Immediately" onChange={(condition) => update(index, { factRevealConditions: { ...(item.factRevealConditions || {}), [fact.key]: condition } })} />}
          </fieldset>;
        })}
      </div>
    </EditorCard>)}</CardList>
  </EditorFrame>;
}

function FactsEditor({ items, characters, update, remove, add }: { items: FactDocument[]; characters: CharacterDocument[]; update: (i: number, p: Partial<FactDocument>) => void; remove: (i: number) => void; add: () => void }) {
  return <EditorFrame eyebrow="Story knowledge" title="Fact editor" description="Public facts are available from the beginning. Private facts enter dialogue only through character knowledge and reveal policies."><CardList addLabel="Add fact" add={add}>{items.map((item, index) => <EditorCard key={`${item.id || item.key}-${index}`} title={item.title || 'Untitled fact'} subtitle={`${item.publiclyKnown ? 'PUBLIC' : 'PRIVATE'} FACT ${String(index + 1).padStart(2, '0')}`} remove={() => remove(index)}><Field label="Title"><input value={item.title} onChange={(e) => update(index, { title: e.target.value })} placeholder="Alex's license plate" /></Field><Field label="Description · optional"><textarea rows={3} value={value(item.description)} onChange={(e) => update(index, { description: e.target.value })} placeholder="Add the normalized details of this fact." /></Field><Check label="Publicly known when the game starts" checked={item.publiclyKnown} onChange={(publiclyKnown) => update(index, { publiclyKnown })} /><div className="participant-field fact-characters"><span>Related characters</span><p>Select everyone directly connected to this fact.</p><div>{characters.map((character) => <label key={character.key} className={item.relatedCharacterKeys.includes(character.key) ? 'selected' : ''}><input type="checkbox" checked={item.relatedCharacterKeys.includes(character.key)} onChange={() => update(index, { relatedCharacterKeys: item.relatedCharacterKeys.includes(character.key) ? item.relatedCharacterKeys.filter((key) => key !== character.key) : [...item.relatedCharacterKeys, character.key] })} /><b>{character.initials || character.name.slice(0, 2).toUpperCase()}</b><span>{character.name || character.key}</span></label>)}</div></div></EditorCard>)}</CardList></EditorFrame>;
}

function EvidenceEditor({ items, characters, update, remove, add }: { items: EvidenceDocument[]; characters: CharacterDocument[]; update: (i: number, p: Partial<EvidenceDocument>) => void; remove: (i: number) => void; add: () => void }) {
  // eslint-disable-next-line react/no-unescaped-entities
  return <EditorFrame eyebrow="Archive" title="Evidence editor" description="Define each evidence item here, then choose when it becomes available in Game state."><CardList addLabel="Add evidence" add={add}>{items.map((item, index) => <EditorCard key={`${item.id || item.key}-${index}`} title={item.title || 'Untitled evidence'} subtitle={`EVIDENCE ${String(index + 1).padStart(2, '0')}`} remove={() => remove(index)}><Field label="Title"><input value={item.title} onChange={(event) => update(index, { title: event.target.value })} /></Field><Field label="Description"><textarea rows={2} value={item.description} onChange={(event) => update(index, { description: event.target.value })} /></Field><Field label="Evidence content (Markdown)"><textarea rows={7} value={item.contentMarkdown} onChange={(event) => update(index, { contentMarkdown: event.target.value })} /></Field><div className="participant-field fact-characters"><span>Related characters</span><p>Selected evidence is automatically connected to each character's persona.</p><div>{characters.map((character) => <label key={character.key} className={item.relatedCharacterKeys.includes(character.key) ? 'selected' : ''}><input type="checkbox" checked={item.relatedCharacterKeys.includes(character.key)} onChange={() => update(index, { relatedCharacterKeys: item.relatedCharacterKeys.includes(character.key) ? item.relatedCharacterKeys.filter((key) => key !== character.key) : [...item.relatedCharacterKeys, character.key] })} /><b>{character.initials || character.name.slice(0, 2).toUpperCase()}</b><span>{character.name || character.key}</span></label>)}</div></div><div className="form-grid"><Field label="File URL"><input value={item.fileUrl} onChange={(event) => update(index, { fileUrl: event.target.value })} /></Field><Check label="Visible when game starts" checked={item.initialVisible} onChange={(initialVisible) => update(index, { initialVisible })} /></div></EditorCard>)}</CardList></EditorFrame>;
}

function EventsEditor({ items, characters, evidence, facts, update, remove, add }: { items: EventDocument[]; characters: CharacterDocument[]; evidence: EvidenceDocument[]; facts: FactDocument[]; update: (i: number, p: Partial<EventDocument>) => void; remove: (i: number) => void; add: () => void }) {
  const grouped = useMemo(() => {
    const sorted = items.map((item, index) => ({ item, index })).sort((left, right) => {
      if (!left.item.date && right.item.date) return 1;
      if (left.item.date && !right.item.date) return -1;
      return left.item.date.localeCompare(right.item.date)
        || (left.item.time || '24:00').localeCompare(right.item.time || '24:00')
        || left.item.sortOrder - right.item.sortOrder;
    });
    return sorted.reduce<Array<{ date: string; entries: typeof sorted }>>((groups, entry) => {
      const date = entry.item.date || '';
      const current = groups.at(-1);
      if (!current || current.date !== date) groups.push({ date, entries: [entry] });
      else current.entries.push(entry);
      return groups;
    }, []);
  }, [items]);

  return <EditorFrame eyebrow="Case history" title="Event editor" description="Record events whose exact timeline placement is unknown. Events are grouped by date, then ordered by their optional time.">
    <div className="historical-event-list">
      {grouped.map((group) => <section className="historical-event-group" key={group.date || 'date-needed'}>
        <header><span>{group.date ? formatEventDate(group.date) : 'Date needed'}</span><b>{group.entries.length} {group.entries.length === 1 ? 'event' : 'events'}</b></header>
        {group.entries.map(({ item, index }) => <EditorCard key={item.id || item.key} title={item.title || 'Untitled event'} subtitle={`${item.date || 'DATE NEEDED'}${item.time ? ` · ${item.time}` : ' · TIME UNKNOWN'}`} remove={() => remove(index)}>
          <div className="form-grid historical-event-date-row">
            <EventDateSelect value={item.date} onChange={(date) => update(index, { date })} />
            <Field label="Time · optional"><input type="time" step="60" value={value(item.time)} onChange={(event) => update(index, { time: event.target.value || null })} /></Field>
          </div>
          <Field label="Title"><input required value={item.title} onChange={(event) => update(index, { title: event.target.value })} placeholder="What happened?" /></Field>
          <Field label="Description · optional"><textarea rows={3} value={value(item.description)} onChange={(event) => update(index, { description: event.target.value })} placeholder="Add the known details of this event." /></Field>
          <div className="participant-field fact-characters"><span>Involves / affects</span><p>Select everyone involved in or affected by this event. They do not automatically know it happened.</p><div>{characters.map((character) => {
            const selected = item.characterKeys.includes(character.key);
            return <label key={character.key} className={selected ? 'selected' : ''}><input type="checkbox" checked={selected} onChange={() => update(index, { characterKeys: selected ? item.characterKeys.filter((key) => key !== character.key) : [...item.characterKeys, character.key] })} /><b>{character.initials || character.name.slice(0, 2).toUpperCase()}</b><span>{character.name || character.key}</span></label>;
          })}</div></div>
          <EventKnowledgeEditor groupId={item.key} characters={characters} evidence={evidence} facts={facts} publiclyKnown={item.publiclyKnown} knowledge={item.knowledge} onPubliclyKnown={(publiclyKnown) => update(index, { publiclyKnown })} onKnowledge={(knowledge) => update(index, { knowledge })} />
        </EditorCard>)}
      </section>)}
      {!items.length && <div className="historical-event-empty"><span>NO EARLIER EVENTS</span><p>Add an event when its date is known but an exact timeline placement is not.</p></div>}
      <button type="button" className="add-card" onClick={add}>＋ Add event</button>
    </div>
  </EditorFrame>;
}

function EventDateSelect({ value: date, onChange }: { value: string; onChange: (date: string) => void }) {
  const [parts, setParts] = useState(() => eventDateParts(date));

  const availableDays = Array.from({
    length: parts.month ? new Date(Number(parts.year) || 2000, Number(parts.month), 0).getDate() : 31,
  }, (_, index) => index + 1);

  function choose(part: 'month' | 'day' | 'year', selected: string) {
    const next = { ...parts, [part]: selected };
    if (next.month && next.day) {
      const maximumDay = new Date(Number(next.year) || 2000, Number(next.month), 0).getDate();
      if (Number(next.day) > maximumDay) next.day = padDatePart(maximumDay);
    }
    setParts(next);
    onChange(next.month && next.day && next.year ? `${next.year}-${padDatePart(Number(next.month))}-${padDatePart(Number(next.day))}` : '');
  }

  return <div className="event-date-field">
    <span>Date</span>
    <div className="timeline-date-selects">
      <select required aria-label="Event month" value={parts.month} onChange={(event) => choose('month', event.target.value)}><option value="">Month</option>{EVENT_MONTHS.map((month) => <option key={month} value={padDatePart(month)}>{padDatePart(month)}</option>)}</select>
      <select required aria-label="Event day" value={parts.day} onChange={(event) => choose('day', event.target.value)}><option value="">Day</option>{availableDays.map((day) => <option key={day} value={padDatePart(day)}>{padDatePart(day)}</option>)}</select>
      <select required aria-label="Event year" value={parts.year} onChange={(event) => choose('year', event.target.value)}><option value="">Year</option>{EVENT_YEARS.map((year) => <option key={year} value={year}>{year}</option>)}</select>
    </div>
  </div>;
}

function eventDateParts(iso: string) {
  const [year = '', month = '', day = ''] = iso.split('-');
  return { year, month, day };
}

function formatEventDate(iso: string) {
  const [year, month, day] = iso.split('-').map(Number);
  if (!year || !month || !day) return iso;
  return new Intl.DateTimeFormat('en', { year: 'numeric', month: 'long', day: 'numeric' }).format(new Date(year, month - 1, day));
}

function EditorFrame({ eyebrow, title, description, children }: React.PropsWithChildren<{ eyebrow: string; title: string; description: string }>) { return <><div className="editor-heading"><p className="eyebrow">{eyebrow}</p><h2>{title}</h2><p>{description}</p></div>{children}</>; }
function Field({ label, hint, children }: React.PropsWithChildren<{ label: string; hint?: string }>) { return <label className="field"><span>{label}</span>{hint && <small>{hint}</small>}{children}</label>; }
function Check({ label, checked, onChange }: { label: string; checked: boolean; onChange: (checked: boolean) => void }) { return <label className="check"><input type="checkbox" checked={checked} onChange={(event) => onChange(event.target.checked)} /><span>{label}</span></label>; }
function CardList({ addLabel, add, children }: React.PropsWithChildren<{ addLabel: string; add: () => void }>) { return <div className="card-list">{children}<button type="button" className="add-card" onClick={add}>＋ {addLabel}</button></div>; }
function EditorCard({ title, subtitle, remove, children }: React.PropsWithChildren<{ title: string; subtitle: string; remove: () => void }>) { return <article className="editor-card"><header><div><h3>{title}</h3><code>{subtitle}</code></div><button type="button" className="remove" onClick={remove} aria-label={`Remove ${title}`}>×</button></header>{children}</article>; }
const freshCharacter = (sortOrder: number): CharacterDocument => ({ key: `character-${crypto.randomUUID()}`, name: '', initials: '', type: 'WITNESS', relationshipLabel: '', dialogueAvailable: true, publicDescription: '', personality: '', hiddenBackground: '', openingMessage: '', promptMarkdown: '', timelineMarkdown: '', demoReply: '', sortOrder, knownFactKeys: [], revealableFactKeys: [], factRevealConditions: {}, priorStatementEvidenceKey: null });
const freshFact = (): FactDocument => ({ key: `fact-${crypto.randomUUID()}`, title: '', description: '', publiclyKnown: true, relatedCharacterKeys: [] });
const freshEvidence = (key: string, sortOrder: number): EvidenceDocument => ({ key, title: '', description: '', type: 'DOCUMENT', contentMarkdown: '', fileUrl: '', initialVisible: false, sortOrder, relatedFactKeys: [], relatedCharacterKeys: [] });
const freshEvent = (sortOrder: number): EventDocument => ({ key: `event-${crypto.randomUUID()}`, date: '', time: null, title: '', description: '', sortOrder, characterKeys: [], publiclyKnown: false, knowledge: [] });

function omittedDraftContent(before: StoryDocument, after: StoryDocument) {
  const collections: Array<[string, Array<{ key: string }>, Array<{ key: string }> | undefined]> = [
    ['characters', before.characters, after.characters],
    ['facts', before.facts, after.facts],
    ['evidence', before.evidence, after.evidence],
    ['timeline entries', before.timeline, after.timeline],
    ['events', before.events, after.events],
    ['relationships', before.relationships.map((item) => ({ key: `${item.knowerCharacterKey}\u0000${item.knownCharacterKey}` })),
      after.relationships?.map((item) => ({ key: `${item.knowerCharacterKey}\u0000${item.knownCharacterKey}` }))],
    ['game states', before.states, after.states],
    ['rules', before.rules, after.rules],
  ];
  return collections.flatMap(([label, expected, stored]) => {
    const storedKeys = new Set((stored || []).map((item) => item.key));
    const missing = expected.filter((item) => !storedKeys.has(item.key)).length;
    return missing ? [`${missing} ${label}`] : [];
  });
}
