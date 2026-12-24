import React, { useState } from 'react';
import { Copy, Check, Download } from 'lucide-react';
import { Modal } from './Modal';
import type { Lang } from '../lib/i18n';

interface XrayConfigModalProps {
  open: boolean;
  title: string;
  configJson: string;
  lang: Lang;
  onClose: () => void;
  onCopied: () => void;
}

export const XrayConfigModal: React.FC<XrayConfigModalProps> = ({
  open,
  title,
  configJson,
  lang,
  onClose,
  onCopied,
}) => {
  const [copied, setCopied] = useState(false);

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(configJson);
      setCopied(true);
      onCopied();
      setTimeout(() => setCopied(false), 1800);
    } catch {
      // ignore
    }
  };

  const handleDownload = () => {
    const blob = new Blob([configJson], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = 'xray-config.json';
    a.click();
    URL.revokeObjectURL(url);
  };

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={title}
      maxWidthClass="max-w-2xl"
      footer={
        <>
          <button
            type="button"
            onClick={handleDownload}
            className="inline-flex items-center gap-1.5 px-4 py-2 text-sm font-medium rounded-xl bg-[var(--gb-surface-variant)] border border-[var(--gb-border)] hover:border-[var(--gb-primary)] transition-colors cursor-pointer"
          >
            <Download className="h-4 w-4" />
            <span>{lang === 'en' ? 'Download JSON' : 'Скачать JSON'}</span>
          </button>
          <button
            type="button"
            onClick={handleCopy}
            className="inline-flex items-center gap-1.5 px-4 py-2 text-sm font-semibold rounded-xl bg-[var(--gb-primary)] text-[var(--gb-on-primary)] cursor-pointer"
          >
            {copied ? <Check className="h-4 w-4" /> : <Copy className="h-4 w-4" />}
            <span>{copied ? (lang === 'en' ? 'Copied' : 'Скопировано') : (lang === 'en' ? 'Copy' : 'Копировать')}</span>
          </button>
        </>
      }
    >
      <pre className="font-mono-tabular text-xs leading-relaxed p-4 rounded-xl bg-[var(--gb-bg)] border border-[var(--gb-border)] text-[var(--gb-secondary)] overflow-x-auto max-h-[55vh]">
        {configJson}
      </pre>
    </Modal>
  );
};
