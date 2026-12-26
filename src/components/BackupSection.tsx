import React, { useRef, useState } from 'react';
import { Download, Upload, QrCode, Link2, ChevronDown, ChevronUp } from 'lucide-react';
import { Section, InfoCard } from './SettingsPrimitives';
import { Modal } from './Modal';
import { decryptBackup, encryptBackup, isEncryptedBackup } from '../lib/backupCrypto';
import { createBackupJson, restoreBackupJson } from '../lib/storage';
import { encodeUtf8ToBase64Url } from '../lib/base64';
import { parseProxyUri } from '../lib/profileParser';
import { strings, type Lang } from '../lib/i18n';

interface BackupSectionProps {
  lang: Lang;
  onCopy: (label: string, value: string) => void;
  onShowQr: (title: string, subtitle: string, value: string) => void;
  onRestored: () => void;
  onToast: (message: string, tone?: 'info' | 'error' | 'success') => void;
}

function downloadJsonFile(content: string, filename: string) {
  const blob = new Blob([content], { type: 'application/json' });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  a.click();
  URL.revokeObjectURL(url);
}

export const BackupSection: React.FC<BackupSectionProps> = ({
  lang,
  onCopy,
  onShowQr,
  onRestored,
  onToast,
}) => {
  const t = strings[lang];
  const fileRef = useRef<HTMLInputElement | null>(null);
  const [showExtra, setShowExtra] = useState(false);
  const [includeSettings, setIncludeSettings] = useState(true);
  const [includeRoutes, setIncludeRoutes] = useState(true);
  const [encrypt, setEncrypt] = useState(false);

  const [exportPwdOpen, setExportPwdOpen] = useState(false);
  const [exportPwd, setExportPwd] = useState('');
  const [exportPwdConfirm, setExportPwdConfirm] = useState('');
  const [pwdError, setPwdError] = useState(false);
  const [busy, setBusy] = useState(false);

  const [importPwdOpen, setImportPwdOpen] = useState(false);
  const [encryptedRaw, setEncryptedRaw] = useState<string | null>(null);
  const [importPwd, setImportPwd] = useState('');
  const [importError, setImportError] = useState(false);

  const [preview, setPreview] = useState<{
    raw: string;
    profiles: number;
    settings: number;
    subscriptions: number;
  } | null>(null);

  const prepareImport = (raw: string) => {
    try {
      const root = JSON.parse(raw) as Record<string, unknown>;
      const profiles = Array.isArray(root.profiles)
        ? root.profiles.filter((item) => {
            const uri =
              typeof item === 'string'
                ? item
                : typeof item === 'object' && item !== null
                  ? String((item as Record<string, unknown>).rawUri ?? '')
                  : '';
            return Boolean(parseProxyUri(uri));
          }).length
        : 0;
      const subscriptions = Array.isArray(root.subscriptions) ? root.subscriptions.length : 0;
      const settings =
        (root.settings && typeof root.settings === 'object'
          ? Object.keys(root.settings as object).length
          : 0) + (root.routing ? 1 : 0);

      if (profiles === 0 && settings === 0 && subscriptions === 0) {
        onToast(t.backupImportFailure, 'error');
        return;
      }
      setPreview({ raw, profiles, settings, subscriptions });
    } catch {
      onToast(t.backupImportFailure, 'error');
    }
  };

  const handleExport = () => {
    if (encrypt) {
      setExportPwd('');
      setExportPwdConfirm('');
      setPwdError(false);
      setExportPwdOpen(true);
    } else {
      const json = createBackupJson(includeSettings, includeRoutes);
      downloadJsonFile(json, 'goblin-vpn-backup.json');
      onToast(t.backupExportSuccess, 'success');
    }
  };

  const handleEncryptedExport = async () => {
    if (exportPwd.length < 8 || exportPwd !== exportPwdConfirm) {
      setPwdError(true);
      return;
    }
    try {
      setBusy(true);
      const plain = createBackupJson(includeSettings, includeRoutes);
      const encrypted = await encryptBackup(plain, exportPwd);
      downloadJsonFile(encrypted, 'goblin-vpn-backup.encrypted.json');
      setExportPwdOpen(false);
      setExportPwd('');
      setExportPwdConfirm('');
      onToast(t.backupExportSuccess, 'success');
    } catch {
      onToast(t.backupExportFailure, 'error');
    } finally {
      setBusy(false);
    }
  };

  const handleFileSelected = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    try {
      const text = await file.text();
      if (isEncryptedBackup(text)) {
        setEncryptedRaw(text);
        setImportPwd('');
        setImportError(false);
        setImportPwdOpen(true);
      } else {
        prepareImport(text);
      }
    } catch {
      onToast(t.backupImportFailure, 'error');
    }
  };

  const handleDecrypt = async () => {
    if (!encryptedRaw) return;
    try {
      setBusy(true);
      const plain = await decryptBackup(encryptedRaw, importPwd);
      setImportPwdOpen(false);
      setEncryptedRaw(null);
      setImportPwd('');
      prepareImport(plain);
    } catch {
      setImportError(true);
    } finally {
      setBusy(false);
    }
  };

  const confirmRestore = () => {
    if (!preview) return;
    try {
      const res = restoreBackupJson(preview.raw);
      setPreview(null);
      onRestored();
      onToast(
        lang === 'en'
          ? `Imported ${res.importedProfiles} profiles, ${res.importedSubscriptions} subscriptions, ${res.importedSettings} settings`
          : `Импортировано профилей: ${res.importedProfiles}, подписок: ${res.importedSubscriptions}, настроек: ${res.importedSettings}`,
        'success'
      );
    } catch {
      onToast(t.backupImportFailure, 'error');
    }
  };

  return (
    <div className="space-y-5">
      <Section title={lang === 'en' ? 'CREATE BACKUP' : 'СОЗДАТЬ РЕЗЕРВНУЮ КОПИЮ'}>
        <InfoCard>
          {lang === 'en'
            ? 'Saves all providers, servers, routing profiles, favorites, and settings into a single file.'
            : 'Сохранит всех провайдеров, серверы, профили маршрутизации, избранное и настройки в один файл.'}
        </InfoCard>
        <div className="rounded-[20px] border border-[var(--gb-border)] bg-[var(--gb-surface)] p-4 space-y-3">
          <button
            type="button"
            onClick={() => setShowExtra((v) => !v)}
            className="w-full flex items-center justify-between text-sm font-medium text-[var(--gb-text)] cursor-pointer"
          >
            <span>{lang === 'en' ? 'Additional options' : 'Дополнительные параметры'}</span>
            {showExtra ? <ChevronUp className="h-4 w-4" /> : <ChevronDown className="h-4 w-4" />}
          </button>

          {showExtra && (
            <div className="space-y-2 pt-1 pl-1">
              <label className="flex items-center gap-2.5 text-sm cursor-pointer">
                <input
                  type="checkbox"
                  checked={includeSettings}
                  onChange={(e) => setIncludeSettings(e.target.checked)}
                  className="accent-[var(--gb-primary)] h-4 w-4"
                />
                <span>{lang === 'en' ? 'App settings' : 'Настройки приложения'}</span>
              </label>
              <label className="flex items-center gap-2.5 text-sm cursor-pointer">
                <input
                  type="checkbox"
                  checked={includeRoutes}
                  onChange={(e) => setIncludeRoutes(e.target.checked)}
                  className="accent-[var(--gb-primary)] h-4 w-4"
                />
                <span>{lang === 'en' ? 'Routing profiles' : 'Профили маршрутизации'}</span>
              </label>
            </div>
          )}

          <label className="flex items-center gap-2.5 text-sm cursor-pointer pt-1">
            <input
              type="checkbox"
              checked={encrypt}
              onChange={(e) => setEncrypt(e.target.checked)}
              className="accent-[var(--gb-primary)] h-4 w-4"
            />
            <span>{t.encryptedBackup}</span>
          </label>

          {encrypt && (
            <p className="text-xs text-[var(--gb-error)]">{t.backupEncryptionWarning}</p>
          )}

          <button
            type="button"
            onClick={handleExport}
            className="w-full inline-flex items-center justify-center gap-2 rounded-xl bg-[var(--gb-primary)] text-[var(--gb-on-primary)] font-semibold py-2.5 text-sm cursor-pointer hover:opacity-95 transition-opacity"
          >
            <Download className="h-4 w-4" />
            <span>{lang === 'en' ? 'Export backup' : 'Экспортировать'}</span>
          </button>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
            <button
              type="button"
              onClick={() => {
                const json = createBackupJson(includeSettings, includeRoutes);
                onShowQr(
                  lang === 'en' ? 'Backup QR code' : 'QR-код резервной копии',
                  lang === 'en'
                    ? 'Scan to import backup via goblin://'
                    : 'Сканируйте код, чтобы импортировать копию через goblin://',
                  json
                );
              }}
              className="inline-flex items-center justify-center gap-2 rounded-xl border border-[var(--gb-border-strong)] bg-[var(--gb-surface-variant)] py-2 text-xs font-medium hover:border-[var(--gb-primary)] transition-colors cursor-pointer"
            >
              <QrCode className="h-4 w-4" />
              <span>{lang === 'en' ? 'Show QR' : 'Показать QR'}</span>
            </button>
            <button
              type="button"
              onClick={() => {
                const json = createBackupJson(includeSettings, includeRoutes);
                const encoded = encodeUtf8ToBase64Url(json);
                onCopy('Backup link', `goblin://import/${encoded}`);
              }}
              className="inline-flex items-center justify-center gap-2 rounded-xl border border-[var(--gb-border-strong)] bg-[var(--gb-surface-variant)] py-2 text-xs font-medium hover:border-[var(--gb-primary)] transition-colors cursor-pointer"
            >
              <Link2 className="h-4 w-4" />
              <span>{lang === 'en' ? 'Copy link' : 'Копировать ссылку'}</span>
            </button>
          </div>
        </div>
      </Section>

      <Section title={lang === 'en' ? 'RESTORE' : 'ВОССТАНОВИТЬ'}>
        <div className="rounded-[20px] border border-[var(--gb-border)] bg-[var(--gb-surface)] p-4 space-y-3">
          <p className="text-xs text-[var(--gb-text-muted)]">
            {lang === 'en'
              ? 'Select a plain or encrypted Goblin VPN backup file (.json). You will preview what will be restored before applying.'
              : 'Выберите обычный или зашифрованный файл резервной копии (.json). Перед применением вы увидите, что именно будет восстановлено.'}
          </p>
          <button
            type="button"
            onClick={() => fileRef.current?.click()}
            className="w-full inline-flex items-center justify-center gap-2 rounded-xl border border-[var(--gb-border-strong)] bg-[var(--gb-surface-variant)] py-2.5 text-sm font-medium hover:border-[var(--gb-primary)] transition-colors cursor-pointer"
          >
            <Upload className="h-4 w-4" />
            <span>{lang === 'en' ? 'Choose file' : 'Выбрать файл'}</span>
          </button>
          <input
            ref={fileRef}
            type="file"
            accept="application/json,.json"
            onChange={handleFileSelected}
            className="hidden"
          />
        </div>
      </Section>

      <InfoCard>
        {lang === 'en'
          ? 'Encrypted backups use PBKDF2-HMAC-SHA256 (210,000 iterations) + AES-256-GCM (goblin-encrypted-backup-v1), fully compatible with the Android client. SOCKS5 passwords are omitted and regenerated per device.'
          : 'Шифрование использует PBKDF2-HMAC-SHA256 (210 000 итераций) + AES-256-GCM (goblin-encrypted-backup-v1) — формат полностью совместим с Android-версией. Пароли SOCKS5 не включаются и создаются заново на новом устройстве.'}
      </InfoCard>

      {/* Export password dialog */}
      <Modal
        open={exportPwdOpen}
        onClose={() => setExportPwdOpen(false)}
        title={t.encryptedBackup}
        maxWidthClass="max-w-sm"
        footer={
          <>
            <button
              type="button"
              onClick={() => setExportPwdOpen(false)}
              className="px-4 py-2 text-sm text-[var(--gb-text-muted)] cursor-pointer"
            >
              {t.cancel}
            </button>
            <button
              type="button"
              disabled={busy}
              onClick={() => void handleEncryptedExport()}
              className="px-4 py-2 text-sm font-semibold rounded-xl bg-[var(--gb-primary)] text-[var(--gb-on-primary)] cursor-pointer disabled:opacity-50"
            >
              {t.backupEncryptAndSave}
            </button>
          </>
        }
      >
        <div className="space-y-3">
          <div className="space-y-1">
            <label className="text-xs text-[var(--gb-text-muted)]">{t.backupPassword}</label>
            <input
              type="password"
              value={exportPwd}
              onChange={(e) => {
                setExportPwd(e.target.value);
                setPwdError(false);
              }}
              className="w-full rounded-xl border border-[var(--gb-border-strong)] bg-[var(--gb-bg)] px-3 py-2 text-sm focus:outline-none focus:border-[var(--gb-primary)]"
            />
          </div>
          <div className="space-y-1">
            <label className="text-xs text-[var(--gb-text-muted)]">{t.backupPasswordConfirm}</label>
            <input
              type="password"
              value={exportPwdConfirm}
              onChange={(e) => {
                setExportPwdConfirm(e.target.value);
                setPwdError(false);
              }}
              className="w-full rounded-xl border border-[var(--gb-border-strong)] bg-[var(--gb-bg)] px-3 py-2 text-sm focus:outline-none focus:border-[var(--gb-primary)]"
            />
          </div>
          {pwdError && <p className="text-xs text-[var(--gb-error)]">{t.backupPasswordMismatch}</p>}
        </div>
      </Modal>

      {/* Import decrypt password dialog */}
      <Modal
        open={importPwdOpen}
        onClose={() => {
          setImportPwdOpen(false);
          setEncryptedRaw(null);
        }}
        title={t.backupPassword}
        maxWidthClass="max-w-sm"
        footer={
          <>
            <button
              type="button"
              onClick={() => {
                setImportPwdOpen(false);
                setEncryptedRaw(null);
              }}
              className="px-4 py-2 text-sm text-[var(--gb-text-muted)] cursor-pointer"
            >
              {t.cancel}
            </button>
            <button
              type="button"
              disabled={busy}
              onClick={() => void handleDecrypt()}
              className="px-4 py-2 text-sm font-semibold rounded-xl bg-[var(--gb-primary)] text-[var(--gb-on-primary)] cursor-pointer disabled:opacity-50"
            >
              {t.backupDecrypt}
            </button>
          </>
        }
      >
        <div className="space-y-2">
          <input
            type="password"
            value={importPwd}
            onChange={(e) => {
              setImportPwd(e.target.value);
              setImportError(false);
            }}
            placeholder={t.backupPassword}
            className="w-full rounded-xl border border-[var(--gb-border-strong)] bg-[var(--gb-bg)] px-3 py-2 text-sm focus:outline-none focus:border-[var(--gb-primary)]"
          />
          {importError && (
            <p className="text-xs text-[var(--gb-error)]">{t.backupWrongPassword}</p>
          )}
        </div>
      </Modal>

      {/* Restore preview dialog */}
      <Modal
        open={Boolean(preview)}
        onClose={() => setPreview(null)}
        title={lang === 'en' ? 'Restore backup?' : 'Восстановить резервную копию?'}
        maxWidthClass="max-w-sm"
        footer={
          <>
            <button
              type="button"
              onClick={() => setPreview(null)}
              className="px-4 py-2 text-sm text-[var(--gb-text-muted)] cursor-pointer"
            >
              {t.cancel}
            </button>
            <button
              type="button"
              onClick={confirmRestore}
              className="px-4 py-2 text-sm font-semibold rounded-xl bg-[var(--gb-primary)] text-[var(--gb-on-primary)] cursor-pointer"
            >
              {lang === 'en' ? 'Restore' : 'Восстановить'}
            </button>
          </>
        }
      >
        {preview && (
          <p className="text-sm text-[var(--gb-text-muted)]">
            {lang === 'en'
              ? `Profiles to import: ${preview.profiles}. Subscriptions: ${preview.subscriptions}. Settings entries: ${preview.settings}. Existing profiles with identical links will be updated.`
              : `Будет импортировано профилей: ${preview.profiles}. Подписок: ${preview.subscriptions}. Параметров настроек: ${preview.settings}. Текущие профили с такими же ссылками будут обновлены.`}
          </p>
        )}
      </Modal>
    </div>
  );
};
