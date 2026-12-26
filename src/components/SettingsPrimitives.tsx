import React from 'react';
import { ChevronRight, Copy } from 'lucide-react';

export const Section: React.FC<{
  title: string;
  children: React.ReactNode;
}> = ({ title, children }) => (
  <section className="space-y-2.5">
    <h3 className="px-1 text-xs font-semibold tracking-wider text-[var(--gb-text-muted)]">
      {title}
    </h3>
    <div className="space-y-2">{children}</div>
  </section>
);

export const InfoCard: React.FC<{ children: React.ReactNode }> = ({ children }) => (
  <div className="rounded-[18px] border border-[var(--gb-border)] bg-[var(--gb-surface-variant)] px-4 py-3 text-xs leading-relaxed text-[var(--gb-text-muted)]">
    {children}
  </div>
);

export const SettingToggleRow: React.FC<{
  title: string;
  subtitle?: string;
  checked: boolean;
  onChange: (checked: boolean) => void;
}> = ({ title, subtitle, checked, onChange }) => (
  <button
    type="button"
    role="switch"
    aria-checked={checked}
    onClick={() => onChange(!checked)}
    className="w-full flex items-center justify-between gap-4 rounded-[18px] border border-[var(--gb-border)] bg-[var(--gb-surface)] px-4 py-3.5 text-left hover:border-[var(--gb-border-strong)] transition-colors cursor-pointer"
  >
    <div className="min-w-0">
      <div className="text-sm font-medium text-[var(--gb-text)]">{title}</div>
      {subtitle && (
        <div className="mt-0.5 text-xs text-[var(--gb-text-muted)] leading-snug">
          {subtitle}
        </div>
      )}
    </div>
    <span
      className="relative inline-flex h-6 w-11 shrink-0 rounded-full transition-colors duration-150"
      style={{
        backgroundColor: checked ? 'var(--gb-primary)' : 'var(--gb-surface-variant)',
        border: `1px solid ${checked ? 'var(--gb-primary)' : 'var(--gb-border-strong)'}`,
      }}
    >
      <span
        className="absolute top-0.5 left-0.5 h-4.5 w-4.5 rounded-full transition-transform duration-150"
        style={{
          backgroundColor: checked ? 'var(--gb-on-primary)' : 'var(--gb-text-muted)',
          transform: checked ? 'translateX(20px)' : 'translateX(0px)',
        }}
      />
    </span>
  </button>
);

export const SettingLinkRow: React.FC<{
  title: string;
  summary?: string;
  onClick: () => void;
  danger?: boolean;
}> = ({ title, summary, onClick, danger }) => (
  <button
    type="button"
    onClick={onClick}
    className="w-full flex items-center justify-between gap-3 rounded-[18px] border border-[var(--gb-border)] bg-[var(--gb-surface)] px-4 py-3.5 text-left hover:border-[var(--gb-border-strong)] transition-colors cursor-pointer"
  >
    <span
      className="text-sm font-medium truncate"
      style={{ color: danger ? 'var(--gb-error)' : 'var(--gb-text)' }}
    >
      {title}
    </span>
    <span className="flex items-center gap-1.5 shrink-0 text-xs text-[var(--gb-text-muted)]">
      {summary && <span className="max-w-[160px] truncate">{summary}</span>}
      <ChevronRight className="h-4 w-4 opacity-70" />
    </span>
  </button>
);

export const ChoiceRow: React.FC<{
  title: string;
  subtitle?: string;
  selected: boolean;
  onClick: () => void;
}> = ({ title, subtitle, selected, onClick }) => (
  <button
    type="button"
    role="radio"
    aria-checked={selected}
    onClick={onClick}
    className="w-full flex items-center justify-between gap-3 rounded-[18px] border bg-[var(--gb-surface)] px-4 py-3 text-left transition-colors cursor-pointer"
    style={{
      borderColor: selected ? 'var(--gb-primary)' : 'var(--gb-border)',
    }}
  >
    <div className="min-w-0">
      <div className="text-sm font-medium text-[var(--gb-text)]">{title}</div>
      {subtitle && (
        <div className="text-xs text-[var(--gb-text-muted)] mt-0.5">{subtitle}</div>
      )}
    </div>
    <span
      className="flex h-5 w-5 shrink-0 items-center justify-center rounded-full border text-xs font-bold"
      style={{
        borderColor: selected ? 'var(--gb-primary)' : 'var(--gb-border-strong)',
        color: 'var(--gb-primary)',
      }}
    >
      {selected ? '✓' : ''}
    </span>
  </button>
);

export const SelectRow: React.FC<{
  title: string;
  value: string;
  options: string[];
  onChange: (value: string) => void;
}> = ({ title, value, options, onChange }) => (
  <div className="flex items-center justify-between gap-4 rounded-[18px] border border-[var(--gb-border)] bg-[var(--gb-surface)] px-4 py-3">
    <label className="text-sm font-medium text-[var(--gb-text)]">{title}</label>
    <select
      value={value}
      onChange={(e) => onChange(e.target.value)}
      className="rounded-lg border border-[var(--gb-border-strong)] bg-[var(--gb-surface-variant)] px-2.5 py-1.5 text-xs font-medium text-[var(--gb-primary)] focus:outline-none focus:border-[var(--gb-primary)] cursor-pointer"
    >
      {options.map((opt) => (
        <option key={opt} value={opt}>
          {opt}
        </option>
      ))}
    </select>
  </div>
);

export const StepperRow: React.FC<{
  title: string;
  subtitle: string;
  value: number;
  unit?: string;
  min: number;
  max: number;
  step?: number;
  onChange: (value: number) => void;
}> = ({ title, subtitle, value, unit = '', min, max, step = 1, onChange }) => (
  <div className="flex items-center justify-between gap-3 rounded-[18px] border border-[var(--gb-border)] bg-[var(--gb-surface)] px-4 py-3">
    <div className="min-w-0 flex-1">
      <div className="text-sm font-medium text-[var(--gb-text)]">{title}</div>
      <div className="text-xs text-[var(--gb-text-muted)] mt-0.5">{subtitle}</div>
    </div>
    <div className="flex items-center gap-1.5 shrink-0">
      <span className="text-xs font-mono-tabular text-[var(--gb-primary)] mr-1">
        {value}
        {unit ? ` ${unit}` : ''}
      </span>
      <button
        type="button"
        onClick={() => onChange(Math.max(min, value - step))}
        className="h-8 w-8 rounded-lg border border-[var(--gb-border-strong)] bg-[var(--gb-surface-variant)] text-sm font-medium hover:border-[var(--gb-primary)] cursor-pointer"
        aria-label={`Decrease ${title}`}
      >
        −
      </button>
      <button
        type="button"
        onClick={() => onChange(Math.min(max, value + step))}
        className="h-8 w-8 rounded-lg border border-[var(--gb-border-strong)] bg-[var(--gb-surface-variant)] text-sm font-medium hover:border-[var(--gb-primary)] cursor-pointer"
        aria-label={`Increase ${title}`}
      >
        +
      </button>
    </div>
  </div>
);

export const CopyValueRow: React.FC<{
  title: string;
  value: string;
  onCopy: (label: string, value: string) => void;
  mono?: boolean;
}> = ({ title, value, onCopy, mono = true }) => (
  <button
    type="button"
    onClick={() => onCopy(title, value)}
    className="w-full flex items-center justify-between gap-3 rounded-[18px] border border-[var(--gb-border)] bg-[var(--gb-surface)] px-4 py-3 text-left hover:border-[var(--gb-border-strong)] transition-colors cursor-pointer"
  >
    <span className="text-sm font-medium text-[var(--gb-text)] shrink-0">{title}</span>
    <span className="flex items-center gap-2 min-w-0">
      <span
        className={`text-xs text-[var(--gb-text-muted)] truncate ${mono ? 'font-mono-tabular' : ''}`}
      >
        {value}
      </span>
      <Copy className="h-3.5 w-3.5 shrink-0 text-[var(--gb-primary)]" />
    </span>
  </button>
);
