import React from 'react';

interface ToastBannerProps {
  message: string | null;
  tone?: 'info' | 'error' | 'success';
}

export const ToastBanner: React.FC<ToastBannerProps> = ({ message, tone = 'info' }) => {
  if (!message) return null;
  const borderColor =
    tone === 'error'
      ? 'var(--gb-error)'
      : tone === 'success'
        ? 'var(--gb-primary)'
        : 'var(--gb-border-strong)';

  return (
    <div className="fixed bottom-5 left-1/2 z-[60] -translate-x-1/2 px-4 max-w-[92vw] pointer-events-none">
      <div
        role="status"
        aria-live="polite"
        className="rounded-xl bg-[var(--gb-surface-variant)] text-[var(--gb-text)] px-4 py-2.5 text-sm shadow-xl border"
        style={{ borderColor }}
      >
        {message}
      </div>
    </div>
  );
};
