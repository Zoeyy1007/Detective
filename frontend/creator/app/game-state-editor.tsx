'use client';

import { useMemo, useRef, useState } from 'react';
import type { CharacterDocument, EventDocument, EvidenceDocument, StateDocument, TimelineDocument } from './creator-api';
import { canDeleteState, deleteLeafState } from './game-state-tree';

const HORIZONTAL_GAP = 150;
const VERTICAL_GAP = 145;
const CANVAS_PADDING = 90;

type Props = {
  states: StateDocument[];
  timeline: TimelineDocument[];
  events: EventDocument[];
  characters: CharacterDocument[];
  evidence: EvidenceDocument[];
  onChange: (states: StateDocument[]) => void;
};

type PositionedState = StateDocument & { x: number; y: number; depth: number };

export function GameStateEditor({ states, timeline, events, characters, evidence, onChange }: Props) {
  const [selectedKey, setSelectedKey] = useState<string | null>(null);
  const [message, setMessage] = useState('');
  const viewportRef = useRef<HTMLDivElement>(null);
  const dragRef = useRef({ pointerId: -1, x: 0, y: 0, scrollLeft: 0, scrollTop: 0 });
  const layout = useMemo(() => layoutTree(states), [states]);
  const selected = states.find((state) => state.key === selectedKey) || null;

  function updateState(key: string, patch: Partial<StateDocument>) {
    onChange(states.map((state) => state.key === key ? { ...state, ...patch } : state));
  }

  function addChild(parent: StateDocument) {
    const children = states.filter((state) => state.parentKey === parent.key);
    if (children.length >= 10) {
      setMessage(`State ${parent.stateNumber} already has the maximum of 10 children.`);
      return;
    }
    const stateNumber = Math.max(0, ...states.map((state) => state.stateNumber)) + 1;
    const child: StateDocument = {
      key: `state-${crypto.randomUUID()}`,
      stateNumber,
      parentKey: parent.key,
      eventKey: null,
      askedCharacterKey: null,
      askedAboutKeyword: null,
      childOrder: children.length,
      willUnlockEvidenceKeys: [],
    };
    onChange([...states, child]);
    setSelectedKey(child.key);
    setMessage(timeline.length || events.length || characters.some((item) => item.dialogueAvailable !== false)
      ? '' : 'Add an event or dialogue-enabled character before choosing this state’s unlock condition.');
  }

  function deleteSelectedLeaf() {
    if (!selected || !canDeleteState(states, selected.key)) return;
    onChange(deleteLeafState(states, selected.key));
    setSelectedKey(null);
    setMessage(`State ${selected.stateNumber} was deleted.`);
  }

  function beginPan(event: React.PointerEvent<HTMLDivElement>) {
    if ((event.target as HTMLElement).closest('button, select, input, label')) return;
    const viewport = viewportRef.current;
    if (!viewport) return;
    dragRef.current = {
      pointerId: event.pointerId,
      x: event.clientX,
      y: event.clientY,
      scrollLeft: viewport.scrollLeft,
      scrollTop: viewport.scrollTop,
    };
    viewport.setPointerCapture(event.pointerId);
    viewport.classList.add('dragging');
  }

  function pan(event: React.PointerEvent<HTMLDivElement>) {
    const viewport = viewportRef.current;
    const drag = dragRef.current;
    if (!viewport || drag.pointerId !== event.pointerId) return;
    viewport.scrollLeft = drag.scrollLeft - (event.clientX - drag.x);
    viewport.scrollTop = drag.scrollTop - (event.clientY - drag.y);
  }

  function endPan(event: React.PointerEvent<HTMLDivElement>) {
    const viewport = viewportRef.current;
    if (!viewport || dragRef.current.pointerId !== event.pointerId) return;
    dragRef.current.pointerId = -1;
    viewport.classList.remove('dragging');
  }

  if (selected) {
    const beginning = !selected.parentKey;
    const leaf = canDeleteState(states, selected.key);
    const hasAskedCharacter = Boolean(selected.askedCharacterKey);
    const hasAskedKeyword = Boolean(selected.askedAboutKeyword?.trim());
    const incompleteAskedCondition = hasAskedCharacter !== hasAskedKeyword;
    const missingCondition = !selected.eventKey && !hasAskedCharacter && !hasAskedKeyword;
    return <div className="state-detail-view">
      <button type="button" className="state-return" onClick={() => { setSelectedKey(null); setMessage(''); }}>← Return to tree</button>
      <div className="editor-heading state-detail-heading"><p className="eyebrow">Game state detail</p><h2>State {selected.stateNumber}</h2><p>State numbers are generated automatically and cannot be edited.</p></div>
      <div className="state-number-card"><span>State number</span><b>{selected.stateNumber}</b>{beginning && <small>Beginning state</small>}</div>
      {beginning ? <div className="state-root-note"><b>Beginning state</b><p>The root is active when the game starts, so it has no incoming discovery condition.</p></div> : <div className="state-condition-field"><span>Unlock conditions · either condition unlocks this state</span><div><b>Detective discovers:</b><select value={selected.eventKey || ''} onChange={(event) => updateState(selected.key, { eventKey: event.target.value || null })}><option value="">No event condition</option>{timeline.length > 0 && <optgroup label="Timeline events">{timeline.map((item) => <option key={item.key} value={item.key}>{item.title || item.locationLabel || item.key}{item.displayTime ? ` · ${item.displayTime}` : ''}</option>)}</optgroup>}{events.length > 0 && <optgroup label="Earlier events">{events.map((item) => <option key={item.key} value={item.key}>{item.title || item.key} · {item.date}{item.time ? ` ${item.time}` : ''}</option>)}</optgroup>}</select></div><div><b>Character asked:</b><select value={selected.askedCharacterKey || ''} onChange={(event) => updateState(selected.key, { askedCharacterKey: event.target.value || null })}><option value="">No character condition</option>{characters.filter((item) => item.dialogueAvailable !== false).map((item) => <option key={item.key} value={item.key}>{item.name || item.key}</option>)}</select><input value={selected.askedAboutKeyword || ''} onChange={(event) => updateState(selected.key, { askedAboutKeyword: event.target.value || null })} placeholder="Keyword or phrase" aria-label="Asked about keyword" /></div>{(missingCondition || incompleteAskedCondition) && <p className="field-error">{incompleteAskedCondition ? 'Choose both a character and a keyword.' : 'Choose an event, a character and keyword, or both.'}</p>}</div>}
      <div className="participant-field state-evidence-field"><span>Will unlock</span><p>Select the evidence made available when the detective reaches this state.</p><div>{evidence.map((item, index) => {
        const active = selected.willUnlockEvidenceKeys.includes(item.key);
        return <label key={item.key} className={active ? 'selected' : ''}><input type="checkbox" checked={active} onChange={() => updateState(selected.key, { willUnlockEvidenceKeys: active ? selected.willUnlockEvidenceKeys.filter((key) => key !== item.key) : [...selected.willUnlockEvidenceKeys, item.key] })} /><b>{String(index + 1).padStart(2, '0')}</b><span>{item.title || item.key}</span></label>;
      })}</div>{!evidence.length && <em>Add evidence before configuring unlocks.</em>}</div>
      {!beginning && <div className="state-delete"><button type="button" disabled={!leaf} onClick={deleteSelectedLeaf}>Delete leaf state</button>{!leaf && <p>Only leaf states can be deleted. Delete its children first.</p>}</div>}
      {message && <p className="state-editor-message" role="status">{message}</p>}
    </div>;
  }

  return <div className="game-state-editor">
    <div className="editor-heading"><p className="eyebrow">Game model</p><h2>Game state tree</h2><p>Click a numbered state to edit it. Use the control beneath a node to create up to ten child states. Leaf states can be deleted from their detail view.</p></div>
    <div className="state-tree-legend"><span><i className="root" /> Beginning state</span><span><i /> Conditional state</span><b>DRAG</b> empty space to pan</div>
    <div ref={viewportRef} className="state-tree-viewport" onPointerDown={beginPan} onPointerMove={pan} onPointerUp={endPan} onPointerCancel={endPan}>
      <div className="state-tree-canvas" style={{ width: layout.width, height: layout.height }}>
        {layout.levels.map((depth) => <span className="state-level-label" key={depth} style={{ top: CANVAS_PADDING + depth * VERTICAL_GAP }}>Level {depth + 1}</span>)}
        {layout.edges.map((edge) => {
          const startY = edge.parent.y + 29;
          const endY = edge.child.y - 29;
          const deltaX = edge.child.x - edge.parent.x;
          const deltaY = endY - startY;
          return <i aria-hidden="true" className="state-tree-edge" key={`${edge.parent.key}-${edge.child.key}`} style={{ left: edge.parent.x, top: startY, width: Math.hypot(deltaX, deltaY), transform: `rotate(${Math.atan2(deltaY, deltaX)}rad)` }} />;
        })}
        {layout.nodes.map((state) => <div className="state-tree-node" key={state.key} style={{ left: state.x, top: state.y }}>
          <button type="button" className={!state.parentKey ? 'root' : ''} onClick={() => { setSelectedKey(state.key); setMessage(''); }} aria-label={`Open state ${state.stateNumber}`}><span>{state.stateNumber}</span></button>
          <button type="button" className="state-add-child" onClick={() => addChild(state)} disabled={states.filter((item) => item.parentKey === state.key).length >= 10} aria-label={`Add child to state ${state.stateNumber}`}>+</button>
        </div>)}
      </div>
    </div>
    {message && <p className="state-editor-message" role="status">{message}</p>}
  </div>;
}

function layoutTree(states: StateDocument[]) {
  const byKey = new Map(states.map((state) => [state.key, state]));
  const children = new Map<string, StateDocument[]>();
  states.forEach((state) => {
    if (!state.parentKey) return;
    children.set(state.parentKey, [...(children.get(state.parentKey) || []), state]);
  });
  children.forEach((items) => items.sort((left, right) => left.childOrder - right.childOrder || left.stateNumber - right.stateNumber));
  const root = states.find((state) => !state.parentKey) || states[0];
  const nodes: PositionedState[] = [];
  let leafIndex = 0;
  let maximumDepth = 0;

  function place(state: StateDocument, depth: number): number {
    maximumDepth = Math.max(maximumDepth, depth);
    const childStates = (children.get(state.key) || []).filter((child) => byKey.has(child.key));
    const x = childStates.length
      ? average(childStates.map((child) => place(child, depth + 1)))
      : CANVAS_PADDING + leafIndex++ * HORIZONTAL_GAP;
    nodes.push({ ...state, x, y: CANVAS_PADDING + depth * VERTICAL_GAP, depth });
    return x;
  }

  if (root) place(root, 0);
  const positions = new Map(nodes.map((node) => [node.key, node]));
  const edges = nodes.flatMap((child) => {
    const parent = child.parentKey ? positions.get(child.parentKey) : null;
    return parent ? [{ parent, child }] : [];
  });
  const maximumX = nodes.reduce((value, node) => Math.max(value, node.x), CANVAS_PADDING);
  return {
    nodes,
    edges,
    levels: Array.from({ length: maximumDepth + 1 }, (_, depth) => depth),
    width: Math.max(760, maximumX + CANVAS_PADDING),
    height: Math.max(390, CANVAS_PADDING * 2 + maximumDepth * VERTICAL_GAP),
  };
}

function average(values: number[]) {
  return values.reduce((sum, value) => sum + value, 0) / values.length;
}
