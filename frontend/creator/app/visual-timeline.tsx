'use client';

import { useMemo, useRef, useState } from 'react';
import type { CharacterDocument, EventKnowledgeDocument, EvidenceDocument, FactDocument, TimelineDocument } from './creator-api';
import { EventKnowledgeEditor } from './event-knowledge-editor';

const MINUTE_MS = 60_000;
const DAY_MINUTES = 24 * 60;
const MINIMUM_DAYS = 7;
const BASE_PIXELS_PER_MINUTE = 0.55;
const ZOOM_STEP = 0.25;
const MINIMUM_ZOOM = 1;
const MAXIMUM_ZOOM = 1.5;
const HOURS = Array.from({ length: 24 }, (_, index) => index);
const MINUTES = Array.from({ length: 60 }, (_, index) => index);
const MONTHS = Array.from({ length: 12 }, (_, index) => index + 1);
const CURRENT_YEAR = new Date().getFullYear();
const YEARS = Array.from({ length: CURRENT_YEAR - 1899 }, (_, index) => CURRENT_YEAR - index);

type TimelineDraft = {
  index: number | null;
  characterKeys: string[];
  title: string;
  locationLabel: string;
  description: string;
  date: string;
  startHour: number;
  startMinute: number;
  endHour: number;
  endMinute: number;
  publiclyKnown: boolean;
  knowledge: EventKnowledgeDocument[];
};

type Props = {
  items: TimelineDocument[];
  characters: CharacterDocument[];
  evidence: EvidenceDocument[];
  facts: FactDocument[];
  timelineStartDate: string | null;
  onStartDate: (value: string | null) => void;
  update: (index: number, patch: Partial<TimelineDocument>) => void;
  remove: (index: number) => void;
  add: (item: TimelineDocument) => void;
};

const pad = (value: number) => String(value).padStart(2, '0');

function displayDate(iso: string | null) {
  if (!iso) return '';
  const [year, month, day] = iso.split('-');
  return year && month && day ? `${month}-${day}-${year}` : '';
}

function dateParts(iso: string | null) {
  const [year = '', month = '', day = ''] = (iso || '').split('-');
  return { year, month, day };
}

function localDate(value: Date) {
  return `${value.getFullYear()}-${pad(value.getMonth() + 1)}-${pad(value.getDate())}`;
}

function atTime(date: string, hour: number, minute: number) {
  const [year, month, day] = date.split('-').map(Number);
  return new Date(year, month - 1, day, hour, minute);
}

function formatRange(start: Date, end: Date) {
  const day = new Intl.DateTimeFormat('en', { month: 'short', day: 'numeric' }).format(start);
  const time = new Intl.DateTimeFormat('en', { hour: 'numeric', minute: '2-digit' });
  return `${day} · ${time.format(start)}–${time.format(end)}`;
}

function startOfLocalDay(iso: string) {
  const [year, month, day] = iso.split('-').map(Number);
  return new Date(year, month - 1, day);
}

export function VisualTimeline({ items, characters, evidence, facts, timelineStartDate, onStartDate, update, remove, add }: Props) {
  const [selectedDate, setSelectedDate] = useState(() => dateParts(timelineStartDate));
  const [draft, setDraft] = useState<TimelineDraft | null>(null);
  const [modalError, setModalError] = useState('');
  const [zoom, setZoom] = useState(MINIMUM_ZOOM);
  const viewportRef = useRef<HTMLDivElement>(null);
  const dragRef = useRef({ pointerId: -1, x: 0, scrollLeft: 0, moved: false, characterKey: '', canvasX: 0 });

  const startDay = useMemo(
    () => timelineStartDate ? startOfLocalDay(timelineStartDate) : null,
    [timelineStartDate],
  );

  const totalMinutes = useMemo(() => {
    if (!startDay) return MINIMUM_DAYS * DAY_MINUTES;
    const latest = items.reduce((value, item) => {
      const end = new Date(item.endAt || item.occurredAt).getTime();
      return Number.isNaN(end) ? value : Math.max(value, end);
    }, startDay.getTime());
    const usedDays = Math.ceil((latest - startDay.getTime()) / (DAY_MINUTES * MINUTE_MS)) + 1;
    return Math.max(MINIMUM_DAYS, usedDays) * DAY_MINUTES;
  }, [items, startDay]);

  const pixelsPerMinute = BASE_PIXELS_PER_MINUTE * zoom;
  const width = totalMinutes * pixelsPerMinute;
  const ticks = useMemo(
    () => Array.from({ length: Math.floor(totalMinutes / 360) + 1 }, (_, index) => index * 360),
    [totalMinutes],
  );
  const unscheduled = useMemo(
    () => items.map((item, index) => ({ item, index })).filter(({ item }) => Number.isNaN(new Date(item.occurredAt).getTime())),
    [items],
  );

  function chooseDate(part: 'month' | 'day' | 'year', value: string) {
    const next = { ...selectedDate, [part]: value };
    if (!next.month || !next.day || !next.year) {
      setSelectedDate(next);
      onStartDate(null);
      return;
    }
    const maximumDay = new Date(Number(next.year), Number(next.month), 0).getDate();
    if (Number(next.day) > maximumDay) next.day = pad(maximumDay);
    const normalized = { year: next.year, month: pad(Number(next.month)), day: pad(Number(next.day)) };
    setSelectedDate(normalized);
    onStartDate(`${normalized.year}-${normalized.month}-${normalized.day}`);
  }

  const availableDays = Array.from({
    length: selectedDate.month && selectedDate.year
      ? new Date(Number(selectedDate.year), Number(selectedDate.month), 0).getDate()
      : 31,
  }, (_, index) => index + 1);

  function beginDrag(event: React.PointerEvent<HTMLDivElement>) {
    if ((event.target as HTMLElement).closest('button, input, textarea, select')) return;
    const viewport = viewportRef.current;
    if (!viewport) return;
    const lane = (event.target as HTMLElement).closest<HTMLElement>('[data-character-key]');
    const canvas = viewport.querySelector<HTMLElement>('.timeline-canvas');
    const canvasX = canvas ? event.clientX - canvas.getBoundingClientRect().left : 0;
    dragRef.current = {
      pointerId: event.pointerId,
      x: event.clientX,
      scrollLeft: viewport.scrollLeft,
      moved: false,
      characterKey: lane?.dataset.characterKey || '',
      canvasX,
    };
    viewport.setPointerCapture(event.pointerId);
    viewport.classList.add('dragging');
  }

  function continueDrag(event: React.PointerEvent<HTMLDivElement>) {
    const viewport = viewportRef.current;
    const drag = dragRef.current;
    if (!viewport || drag.pointerId !== event.pointerId) return;
    const distance = event.clientX - drag.x;
    if (Math.abs(distance) > 4) drag.moved = true;
    viewport.scrollLeft = drag.scrollLeft - distance;
  }

  function endDrag(event: React.PointerEvent<HTMLDivElement>) {
    const viewport = viewportRef.current;
    const drag = dragRef.current;
    if (!viewport || drag.pointerId !== event.pointerId) return;
    if (!drag.moved && drag.characterKey) addAt(drag.characterKey, drag.canvasX);
    drag.pointerId = -1;
    viewport.classList.remove('dragging');
  }

  function addAt(characterKey: string, x: number) {
    if (!startDay) return;
    const minutes = Math.max(0, Math.min(totalMinutes - 1, Math.round(x / pixelsPerMinute)));
    const start = new Date(startDay.getTime() + minutes * MINUTE_MS);
    const endMinutes = Math.min(23 * 60 + 59, start.getHours() * 60 + start.getMinutes() + 60);
    setDraft({
      index: null,
      characterKeys: [characterKey],
      title: '',
      locationLabel: '',
      description: '',
      date: localDate(start),
      startHour: start.getHours(),
      startMinute: start.getMinutes(),
      endHour: Math.floor(endMinutes / 60),
      endMinute: endMinutes % 60,
      publiclyKnown: false,
      knowledge: [{ characterKey, concealed: false, coverStory: null, revealCondition: {} }],
    });
    setModalError('');
  }

  function editEvent(index: number) {
    const item = items[index];
    if (!startDay) return;
    const storedStart = new Date(item.occurredAt);
    const start = Number.isNaN(storedStart.getTime()) ? startDay : storedStart;
    const storedEnd = new Date(item.endAt);
    const end = Number.isNaN(storedEnd.getTime()) || storedEnd <= start
      ? new Date(start.getTime() + 60 * MINUTE_MS)
      : storedEnd;
    setDraft({
      index,
      characterKeys: item.characterKeys,
      title: item.title || '',
      locationLabel: item.locationLabel || '',
      description: item.description || '',
      date: localDate(start),
      startHour: start.getHours(),
      startMinute: start.getMinutes(),
      endHour: end.getHours(),
      endMinute: end.getMinutes(),
      publiclyKnown: Boolean(item.publiclyKnown),
      knowledge: item.knowledge || [],
    });
    setModalError('');
  }

  function saveEvent(event: React.FormEvent) {
    event.preventDefault();
    if (!draft) return;
    const start = atTime(draft.date, draft.startHour, draft.startMinute);
    const end = atTime(draft.date, draft.endHour, draft.endMinute);
    if (!draft.title.trim()) {
      setModalError('Enter an event title.');
      return;
    }
    if (!draft.characterKeys.length || !draft.locationLabel.trim()) {
      setModalError('Select at least one person and enter a location.');
      return;
    }
    if (Number.isNaN(start.getTime()) || Number.isNaN(end.getTime())) {
      setModalError('Choose a valid start and end time.');
      return;
    }
    if (startDay && start < startDay) {
      setModalError('Start time cannot be earlier than the timeline start day.');
      return;
    }
    if (end.getTime() - start.getTime() < MINUTE_MS) {
      setModalError('End time must be at least one minute after start time.');
      return;
    }
    const incompleteCoverStory = draft.knowledge.find((item) => item.concealed && !item.coverStory?.trim());
    if (incompleteCoverStory) {
      const character = characters.find((item) => item.key === incompleteCoverStory.characterKey);
      setModalError(`Enter the excuse or cover story for ${character?.name || incompleteCoverStory.characterKey}.`);
      return;
    }
    const item: TimelineDocument = {
      key: draft.index === null ? `event-${Date.now().toString(36)}` : items[draft.index].key,
      title: draft.title.trim(),
      locationLabel: draft.locationLabel.trim(),
      description: draft.description.trim(),
      occurredAt: start.toISOString(),
      endAt: end.toISOString(),
      displayTime: formatRange(start, end),
      sortOrder: draft.index === null ? items.length : items[draft.index].sortOrder,
      characterKeys: draft.characterKeys,
      publiclyKnown: draft.publiclyKnown,
      knowledge: draft.knowledge.map((item) => ({
        ...item,
        coverStory: item.concealed ? item.coverStory?.trim() || null : null,
        revealCondition: item.concealed ? item.revealCondition || {} : {},
      })),
    };
    if (draft.index === null) add(item);
    else update(draft.index, item);
    setDraft(null);
  }

  function deleteEvent() {
    if (draft?.index === null || draft?.index === undefined) return;
    remove(draft.index);
    setDraft(null);
  }

  return <div className="visual-timeline-editor">
    <div className="timeline-toolbar">
      <div className="timeline-date-field">
        <span>Timeline start day</span>
        <div className="timeline-date-selects">
          <select aria-label="Timeline start month" value={selectedDate.month} onChange={(event) => chooseDate('month', event.target.value)}><option value="">Month</option>{MONTHS.map((month) => <option key={month} value={pad(month)}>{pad(month)}</option>)}</select>
          <select aria-label="Timeline start day" value={selectedDate.day} onChange={(event) => chooseDate('day', event.target.value)}><option value="">Day</option>{availableDays.map((day) => <option key={day} value={pad(day)}>{pad(day)}</option>)}</select>
          <select aria-label="Timeline start year" value={selectedDate.year} onChange={(event) => chooseDate('year', event.target.value)}><option value="">Year</option>{YEARS.map((year) => <option key={year} value={year}>{year}</option>)}</select>
        </div>
      </div>
      <div className="timeline-toolbar-actions">
        <div className="timeline-zoom" role="group" aria-label="Timeline zoom">
          <button type="button" onClick={() => setZoom((value) => Math.max(MINIMUM_ZOOM, value - ZOOM_STEP))} disabled={zoom <= MINIMUM_ZOOM} aria-label="Zoom timeline out">−</button>
          <span>{Math.round(zoom * 100)}%</span>
          <button type="button" onClick={() => setZoom((value) => Math.min(MAXIMUM_ZOOM, value + ZOOM_STEP))} disabled={zoom >= MAXIMUM_ZOOM} aria-label="Zoom timeline in">+</button>
        </div>
        <div><b>CLICK</b> a person’s lane to add an event <i /> <b>DRAG</b> horizontally to move through time</div>
      </div>
    </div>
    {!timelineStartDate ? <div className="timeline-placeholder">
      <span>01</span><h3>Set the investigation’s start day</h3><p>The seven-day timeline will begin at midnight on that date.</p>
    </div> : !characters.length ? <div className="timeline-placeholder">
      <span>02</span><h3>Add characters first</h3><p>Each character becomes a horizontal lane in the timeline.</p>
    </div> : <div className="timeline-stage">
      <div className="timeline-label-column">
        <div className="timeline-corner">PERSON / TRACK</div>
        {characters.map((character, index) => <div className="timeline-person" key={character.key}>
          <span style={{ '--lane-accent': `var(--lane-${index % 6})` } as React.CSSProperties}>{character.initials || pad(index + 1)}</span>
          <div><b>{character.name || character.key}</b><small>{character.type.replaceAll('_', ' ')}</small></div>
        </div>)}
      </div>
      <div
        ref={viewportRef}
        className="timeline-viewport"
        onPointerDown={beginDrag}
        onPointerMove={continueDrag}
        onPointerUp={endDrag}
        onPointerCancel={endDrag}
      >
        <div className="timeline-canvas" style={{
          width,
          '--minor-grid': `${10 * pixelsPerMinute}px`,
          '--hour-grid': `${60 * pixelsPerMinute}px`,
          '--six-hour-grid': `${360 * pixelsPerMinute}px`,
        } as React.CSSProperties}>
          <div className="timeline-ruler">
            {ticks.map((minutes) => {
              const time = new Date(startDay!.getTime() + minutes * MINUTE_MS);
              const midnight = time.getHours() === 0;
              return <div className={`timeline-tick ${midnight ? 'day' : ''}`} key={minutes} style={{ left: minutes * pixelsPerMinute }}>
                <span>{midnight ? new Intl.DateTimeFormat('en', { month: 'short', day: 'numeric' }).format(time) : new Intl.DateTimeFormat('en', { hour: 'numeric' }).format(time)}</span>
              </div>;
            })}
          </div>
          {characters.map((character, laneIndex) => <div
            className="timeline-lane"
            key={character.key}
            data-character-key={character.key}
          >
            {items.map((item, index) => {
              if (!item.characterKeys.includes(character.key)) return null;
              const eventStart = new Date(item.occurredAt);
              const storedEnd = new Date(item.endAt);
              const eventEnd = Number.isNaN(storedEnd.getTime()) || storedEnd <= eventStart
                ? new Date(eventStart.getTime() + 60 * MINUTE_MS)
                : storedEnd;
              const left = (eventStart.getTime() - startDay!.getTime()) / MINUTE_MS * pixelsPerMinute;
              const spanWidth = Math.max(1, (eventEnd.getTime() - eventStart.getTime()) / MINUTE_MS * pixelsPerMinute);
              if (!Number.isFinite(left) || !Number.isFinite(spanWidth)) return null;
              return <div
                className="timeline-event-span"
                key={item.id || item.key}
                style={{ left, width: spanWidth, top: 13 + (index % 2) * 35, '--event-color': `var(--lane-${laneIndex % 6})` } as React.CSSProperties}
              >
                <button type="button" onClick={(event) => { event.stopPropagation(); editEvent(index); }} title={`${item.title} · ${item.locationLabel}${item.knowledge.some((entry) => entry.concealed) ? ' · concealed by one or more characters' : ''}`}>
                  <i /><span>{item.title}</span><small>{item.locationLabel}</small>
                </button>
              </div>;
            })}
          </div>)}
        </div>
      </div>
    </div>}

    {unscheduled.length > 0 && <div className="unscheduled-events">
      <p>UNSCHEDULED LEGACY ENTRIES</p>
      <div>{unscheduled.map(({ item, index }) => <button type="button" key={item.id || item.key} disabled={!startDay} onClick={() => editEvent(index)}><span>{item.title || item.key}</span><small>{startDay ? 'Click to place on the visual timeline' : 'Set a start day first'}</small></button>)}</div>
    </div>}

    {draft && <div className="timeline-modal-backdrop" onMouseDown={(event) => { if (event.target === event.currentTarget) setDraft(null); }}>
      <form className="timeline-modal" onSubmit={saveEvent}>
        <header><div><p>TIMELINE ENTRY</p><h3>{draft.index === null ? 'Add activity' : 'Edit activity'}</h3></div><button type="button" aria-label="Close" onClick={() => setDraft(null)}>×</button></header>
        <label className="field"><span>Event title</span><input required value={draft.title} onChange={(event) => setDraft({ ...draft, title: event.target.value })} placeholder="Witness arrives at the terminal" /></label>
        <label className="field"><span>Location</span><input required value={draft.locationLabel} onChange={(event) => setDraft({ ...draft, locationLabel: event.target.value })} placeholder="SFO International Terminal" /></label>
        <div className="timeline-selected-day"><span>Selected day</span><b>{displayDate(draft.date)}</b></div>
        <div className="form-grid time-grid">
          <TimeSelect label="Start time · 24 hour" hour={draft.startHour} minute={draft.startMinute} onHour={(startHour) => setDraft({ ...draft, startHour })} onMinute={(startMinute) => setDraft({ ...draft, startMinute })} />
          <TimeSelect label="End time · 24 hour" hour={draft.endHour} minute={draft.endMinute} onHour={(endHour) => setDraft({ ...draft, endHour })} onMinute={(endMinute) => setDraft({ ...draft, endMinute })} />
        </div>
        <div className="participant-field"><span>Involves</span><p>Select every person participating in or affected by this activity. The same event will appear on each selected timeline.</p><div>{characters.map((character) => <label key={character.key} className={draft.characterKeys.includes(character.key) ? 'selected' : ''}><input type="checkbox" checked={draft.characterKeys.includes(character.key)} onChange={() => setDraft({ ...draft, characterKeys: draft.characterKeys.includes(character.key) ? draft.characterKeys.filter((key) => key !== character.key) : [...draft.characterKeys, character.key] })} /><b>{character.initials || character.name.slice(0, 2).toUpperCase()}</b><span>{character.name || character.key}</span></label>)}</div></div>
        <EventKnowledgeEditor groupId={`timeline-${draft.index ?? 'new'}`} characters={characters} evidence={evidence} facts={facts} publiclyKnown={draft.publiclyKnown} knowledge={draft.knowledge} onPubliclyKnown={(publiclyKnown) => setDraft({ ...draft, publiclyKnown })} onKnowledge={(knowledge) => setDraft({ ...draft, knowledge })} />
        <label className="field"><span>Description · optional</span><textarea rows={4} value={draft.description} onChange={(event) => setDraft({ ...draft, description: event.target.value })} placeholder="What happened during this period?" /></label>
        {modalError && <p className="timeline-error" role="alert">{modalError}</p>}
        <footer>{draft.index !== null && <button type="button" className="danger" onClick={deleteEvent}>Delete event</button>}<span /><button type="button" className="secondary" onClick={() => setDraft(null)}>Cancel</button><button className="primary">Save to timeline</button></footer>
      </form>
    </div>}
  </div>;
}

function TimeSelect({ label, hour, minute, onHour, onMinute }: { label: string; hour: number; minute: number; onHour: (value: number) => void; onMinute: (value: number) => void }) {
  return <fieldset className="time-select"><legend>{label}</legend><label><span>Hour</span><select aria-label={`${label} hour`} value={hour} onChange={(event) => onHour(Number(event.target.value))}>{HOURS.map((value) => <option key={value} value={value}>{pad(value)}</option>)}</select></label><b>:</b><label><span>Minute</span><select aria-label={`${label} minute`} value={minute} onChange={(event) => onMinute(Number(event.target.value))}>{MINUTES.map((value) => <option key={value} value={value}>{pad(value)}</option>)}</select></label></fieldset>;
}
