import assert from 'node:assert/strict';
import test from 'node:test';
import type { StateDocument } from './creator-api.ts';
import { canDeleteState, deleteLeafState } from './game-state-tree.ts';

const state = (key: string, parentKey: string | null): StateDocument => ({
  key,
  stateNumber: Number(key.slice(-1)),
  parentKey,
  eventKey: parentKey ? 'event' : null,
  askedCharacterKey: null,
  askedAboutKeyword: null,
  childOrder: 0,
  willUnlockEvidenceKeys: [],
});

test('deletes only non-root leaf states', () => {
  const states = [state('state-1', null), state('state-2', 'state-1'), state('state-3', 'state-2')];

  assert.equal(canDeleteState(states, 'state-1'), false);
  assert.equal(canDeleteState(states, 'state-2'), false);
  assert.equal(canDeleteState(states, 'state-3'), true);
  assert.deepEqual(deleteLeafState(states, 'state-3').map((item) => item.key), ['state-1', 'state-2']);
  assert.equal(deleteLeafState(states, 'state-2'), states);
});
