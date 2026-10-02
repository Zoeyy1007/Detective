type KeyedEvidence = { key: string };

export function nextEvidenceKey(items: readonly KeyedEvidence[]): string {
  const highest = items.reduce((current, item) => {
    const candidate = Number(item.key);
    return Number.isSafeInteger(candidate) && candidate > current ? candidate : current;
  }, 0);
  return String(highest + 1);
}
