"use client";

import { useEffect, useRef, useState } from "react";

type EvidenceOption = { key: string; title: string };

export function EvidencePicker({ options, value, previouslyPresentedKeys, disabled, onChange }: {
  options: EvidenceOption[];
  value: string | null;
  previouslyPresentedKeys: Set<string>;
  disabled: boolean;
  onChange: (key: string | null) => void;
}) {
  const [open, setOpen] = useState(false);
  const root = useRef<HTMLDivElement>(null);
  const selected = options.find((item) => item.key === value);

  useEffect(() => {
    if (!open) return;
    const close = (event: PointerEvent) => {
      if (!root.current?.contains(event.target as Node)) setOpen(false);
    };
    const closeOnEscape = (event: globalThis.KeyboardEvent) => {
      if (event.key === "Escape") setOpen(false);
    };
    document.addEventListener("pointerdown", close);
    document.addEventListener("keydown", closeOnEscape);
    return () => {
      document.removeEventListener("pointerdown", close);
      document.removeEventListener("keydown", closeOnEscape);
    };
  }, [open]);

  return <div className="evidence-picker" ref={root}>
    <button type="button" className="evidence-picker-trigger" aria-haspopup="listbox" aria-expanded={open} disabled={disabled || options.length === 0} onClick={() => setOpen((current) => !current)}>
      <span>{selected ? `Present: ${selected.title}` : options.length ? "Present evidence…" : "No evidence found"}</span><b>{open ? "▾" : "▴"}</b>
    </button>
    {open && <div className="evidence-picker-menu" role="listbox" aria-label="Evidence to present">
      <button type="button" role="option" aria-selected={!value} className={!value ? "selected" : ""} onClick={() => { onChange(null); setOpen(false); }}><span>No evidence</span></button>
      {options.map((item) => <button type="button" role="option" aria-selected={item.key === value} className={item.key === value ? "selected" : ""} key={item.key} onClick={() => { onChange(item.key); setOpen(false); }}>
        <span>{item.title}</span>{previouslyPresentedKeys.has(item.key) && <small>Already shown</small>}
      </button>)}
    </div>}
  </div>;
}
