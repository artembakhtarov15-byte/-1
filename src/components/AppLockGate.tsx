import React, { useState } from 'react';
import { Lock } from 'lucide-react';
import { pinLockStore } from '../lib/storage';
import { strings, type Lang } from '../lib/i18n';

interface AppLockGateProps {
  locked: boolean;
  lang: Lang;
  onUnlock: () => void;
}

export const AppLockGate: React.FC<AppLockGateProps> = ({ locked, lang, onUnlock }) => {
  const t = strings[lang];
  const [pin, setPin] = useState('');
  const [error, setError] = useState(false);

  if (!locked) return null;

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    const ok = await pinLockStore.verifyPin(pin);
    if (ok) {
      setPin('');
      setError(false);
      onUnlock();
    } else {
      setPin('');
      setError(true);
    }
  };

  return (
    <div
      className="fixed inset-0 z-[70] flex items-center justify-center goblin-canvas p-6"
      role="dialog"
      aria-modal="true"
      aria-label={t.appLockTitle}
    >
      <form
        onSubmit={handleSubmit}
        className="w-full max-w-sm rounded-[24px] border border-[var(--gb-border)] bg-[var(--gb-surface)] p-7 space-y-5"
      >
        <div className="flex h-12 w-12 items-center justify-center rounded-2xl bg-[var(--gb-surface-variant)] border border-[var(--gb-border)] text-[var(--gb-primary)]">
          <Lock className="h-5 w-5" />
        </div>
        <div className="space-y-1.5">
          <h1 className="text-xl font-bold text-[var(--gb-text)]">{t.appLockTitle}</h1>
          <p className="text-sm text-[var(--gb-text-muted)]">{t.appLockPrompt}</p>
        </div>
        <div className="space-y-2">
          <label
            htmlFor="app-lock-pin"
            className="block text-xs font-medium text-[var(--gb-text-muted)]"
          >
            {t.appLockPin}
          </label>
          <input
            id="app-lock-pin"
            type="password"
            inputMode="numeric"
            autoFocus
            value={pin}
            onChange={(e) => {
              const cleaned = e.target.value.replace(/\D/g, '').slice(0, 6);
              setPin(cleaned);
              setError(false);
            }}
            placeholder="••••"
            className="w-full rounded-xl border border-[var(--gb-border-strong)] bg-[var(--gb-bg)] px-4 py-3 text-lg tracking-[0.4em] font-mono-tabular text-[var(--gb-text)] focus:outline-none focus:border-[var(--gb-primary)]"
          />
          {error && (
            <p className="text-xs text-[var(--gb-error)]">{t.appLockInvalidPin}</p>
          )}
        </div>
        <button
          type="submit"
          disabled={pin.length < 4}
          className="w-full rounded-xl bg-[var(--gb-primary)] text-[var(--gb-on-primary)] font-semibold py-2.5 text-sm disabled:opacity-45 cursor-pointer disabled:cursor-not-allowed transition-opacity"
        >
          {t.appLockUnlock}
        </button>
      </form>
    </div>
  );
};
