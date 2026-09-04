'use client';

import type { EvidenceDocument, FactDocument, RevealCondition } from './creator-api';

type Props = {
  condition: RevealCondition;
  evidence: EvidenceDocument[];
  facts: FactDocument[];
  emptyLabel: string;
  onChange: (condition: RevealCondition) => void;
};

const supportedTypes = new Set([
  'ALWAYS', 'EVIDENCE_PRESENTED', 'EVIDENCE_DISCOVERED', 'FACT_DISCOVERED', 'MESSAGE_CONTAINS_ANY',
]);

export function RevealConditionEditor({ condition, evidence, facts, emptyLabel, onChange }: Props) {
  const storedType = typeof condition.type === 'string' ? condition.type : '';
  const mode = storedType && !supportedTypes.has(storedType) ? 'CUSTOM' : storedType;

  function choose(type: string) {
    if (!type) onChange({});
    else if (type === 'ALWAYS') onChange({ type });
    else if (type === 'EVIDENCE_PRESENTED' || type === 'EVIDENCE_DISCOVERED') {
      onChange({ type, evidenceKey: evidence[0]?.key || '' });
    } else if (type === 'FACT_DISCOVERED') {
      onChange({ type, factKey: facts[0]?.key || '' });
    } else if (type === 'MESSAGE_CONTAINS_ANY') {
      onChange({ type, keywords: [] });
    }
  }

  return <div className="reveal-condition-editor">
    <label className="field"><span>Reveal condition</span><select value={mode} onChange={(event) => choose(event.target.value)}>
      <option value="">{emptyLabel}</option>
      {emptyLabel !== 'Immediately' && <option value="ALWAYS">Immediately</option>}
      <option value="EVIDENCE_PRESENTED">Evidence has been shown to this character</option>
      <option value="EVIDENCE_DISCOVERED">Evidence has been discovered</option>
      <option value="FACT_DISCOVERED">Fact has been discovered</option>
      <option value="MESSAGE_CONTAINS_ANY">Message contains a keyword</option>
      {mode === 'CUSTOM' && <option value="CUSTOM">Unsupported existing condition</option>}
    </select></label>
    {(mode === 'EVIDENCE_PRESENTED' || mode === 'EVIDENCE_DISCOVERED') && <label className="field"><span>Evidence</span><select required value={typeof condition.evidenceKey === 'string' ? condition.evidenceKey : ''} onChange={(event) => onChange({ type: mode, evidenceKey: event.target.value })}><option value="">Choose evidence</option>{evidence.map((item) => <option key={item.key} value={item.key}>{item.title || item.key}</option>)}</select></label>}
    {mode === 'FACT_DISCOVERED' && <label className="field"><span>Fact</span><select required value={typeof condition.factKey === 'string' ? condition.factKey : ''} onChange={(event) => onChange({ type: mode, factKey: event.target.value })}><option value="">Choose fact</option>{facts.map((item) => <option key={item.key} value={item.key}>{item.title || item.key}</option>)}</select></label>}
    {mode === 'MESSAGE_CONTAINS_ANY' && <label className="field"><span>Keywords · comma separated</span><input required value={Array.isArray(condition.keywords) ? condition.keywords.join(', ') : ''} onChange={(event) => onChange({ type: mode, keywords: event.target.value.split(',').map((item) => item.trim()).filter(Boolean) })} /></label>}
    {mode === 'CUSTOM' && <><p className="field-error">This condition is not supported for dialogue disclosure. Choose one of the supported conditions before saving.</p><pre>{JSON.stringify(condition, null, 2)}</pre></>}
  </div>;
}
