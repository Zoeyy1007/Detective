import type { StateDocument } from './creator-api';

export function canDeleteState(states: StateDocument[], key: string) {
  const state = states.find((item) => item.key === key);
  return Boolean(state?.parentKey) && !states.some((item) => item.parentKey === key);
}

export function deleteLeafState(states: StateDocument[], key: string) {
  return canDeleteState(states, key) ? states.filter((state) => state.key !== key) : states;
}
