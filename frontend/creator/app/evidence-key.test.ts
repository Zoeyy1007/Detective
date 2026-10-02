import assert from 'node:assert/strict';
import test from 'node:test';
import { nextEvidenceKey } from './evidence-key.ts';

test('starts numeric evidence keys at one', () => {
  assert.equal(nextEvidenceKey([]), '1');
});

test('allocates the next integer without renumbering existing evidence', () => {
  assert.equal(nextEvidenceKey([{ key: '1' }, { key: '4' }, { key: '2' }]), '5');
});

test('keeps legacy descriptive keys compatible', () => {
  assert.equal(nextEvidenceKey([{ key: 'receipt' }, { key: '2' }]), '3');
});
