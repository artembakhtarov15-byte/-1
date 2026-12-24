import React, { useEffect, useState } from 'react';
import {
  ChevronLeft,
  Copy,
  Trash2,
  Download,
  ExternalLink,
  RefreshCw,
  ShieldCheck,
  Play,
  Plus,
} from 'lucide-react';
import {
  Section,
  InfoCard,
  SettingToggleRow,
  SettingLinkRow,
  ChoiceRow,
  SelectRow,
  StepperRow,
  CopyValueRow,
} from './SettingsPrimitives';
import { BackupSection } from './BackupSection';
import { Modal } from './Modal';
import type { SessionRecord, SettingsUiState, TrafficRecord, UpdateInfo } from '../lib/types';
import {
  crashReportStore,
  getDeviceHwid,
  pinLockStore,
  profileStore,
  tunnelLogStore,
} from '../lib/storage';
import { normalizeCidrForRoute } from '../lib/sanitizer';
import { formatDateTimeShort, formatTrafficBytes } from '../lib/format';
import { strings, type Lang } from '../lib/i18n';

export type SettingsRoute =
  | 'overview'
  | 'proxy'
  | 'appearance'
  | 'connection'
  | 'tunnel'
  | 'providers'
  | 'ping'
  | 'about'
  | 'schemes'
  | 'backup'
  | 'support'
  | 'advanced'
  | 'logs'
  | 'icons'
  | 'language'
  | 'excluded-routes';

interface SettingsViewProps {
  settings: SettingsUiState;
  lang: Lang;
  sessions: SessionRecord[];
  trafficTotals: { d1: TrafficRecord; d7: TrafficRecord; d30: TrafficRecord };
  updateInfo: UpdateInfo;
  connected: boolean;
  onUpdateSettings: (patch: Partial<SettingsUiState>) => void;
  onResetSettings: () => void;
  onBackHome: () => void;
  onCopy: (label: string, value: string) => void;
  onShowQr: (title: string, subtitle: string, value: string) => void;
  onCheckUpdates: () => void;
  onCheckIpLeaks: () => void;
  onRunDeepLink: (scheme: string) => void;
  onImportUri: (uri: string) => void;
  onBackupRestored: () => void;
  onToast: (message: string, tone?: 'info' | 'error' | 'success') => void;
  onPinStateChanged: (enabled: boolean) => void;
  initialRoute?: SettingsRoute;
}

const APP_ICONS: Array<[string, string]> = [
  ['default', '◉'],
  ['leaf', '❧'],
  ['shield', '⬟'],
  ['bolt', 'ϟ'],
  ['moon', '☾'],
  ['star', '✦'],
  ['wave', '≈'],
  ['fire', '♨'],
  ['eye', '◉'],
  ['flower', '✿'],
  ['diamond', '◆'],
  ['circle', '●'],
  ['comet', '☄'],
  ['sun', '☼'],
  ['cloud', '☁'],
  ['spark', '✧'],
];

export const SettingsView: React.FC<SettingsViewProps> = ({
  settings,
  lang,
  sessions,
  trafficTotals,
  updateInfo,
  connected,
  onUpdateSettings,
  onResetSettings,
  onBackHome,
  onCopy,
  onShowQr,
  onCheckUpdates,
  onCheckIpLeaks,
  onRunDeepLink,
  onImportUri,
  onBackupRestored,
  onToast,
  onPinStateChanged,
  initialRoute = 'overview',
}) => {
  const t = strings[lang];
  const [route, setRoute] = useState<SettingsRoute>(initialRoute);
  const [showResetDialog, setShowResetDialog] = useState(false);

  // App lock PIN dialogs
  const [appLockEnabled, setAppLockEnabled] = useState(() => pinLockStore.hasPin());
  const [showCreatePin, setShowCreatePin] = useState(false);
  const [showDisablePin, setShowDisablePin] = useState(false);
  const [newPin, setNewPin] = useState('');
  const [confirmPin, setConfirmPin] = useState('');
  const [currentPin, setCurrentPin] = useState('');
  const [pinError, setPinError] = useState(false);

  // Logs state
  const [logsText, setLogsText] = useState('');
  const [lastCrash, setLastCrash] = useState('');

  // Excluded routes input
  const [cidrInput, setCidrInput] = useState('');

  // Proxy apps input
  const [appPkgInput, setAppPkgInput] = useState('');

  // Support / crash endpoint
  const [crashEndpointInput, setCrashEndpointInput] = useState(() => crashReportStore.endpoint());
  const [crashConsent, setCrashConsent] = useState(() => crashReportStore.consent());
  const [showQrHistory, setShowQrHistory] = useState(false);

  // HWID
  const [hwid, setHwid] = useState('—');

  useEffect(() => {
    void getDeviceHwid().then(setHwid);
  }, []);

  useEffect(() => {
    if (route !== 'logs') return;
    const refresh = () => {
      setLogsText(tunnelLogStore.readFormatted(settings.logDuration));
      setLastCrash(crashReportStore.lastCrash());
    };
    refresh();
    const timer = window.setInterval(refresh, 1000);
    return () => window.clearInterval(timer);
  }, [route, settings.logDuration]);

  const routeTitle = (r: SettingsRoute): string => {
    switch (r) {
      case 'overview':
        return t.settingsTitle;
      case 'proxy':
        return t.settingsProxyApps;
      case 'appearance':
        return t.settingsAppearance;
      case 'connection':
        return t.settingsConnection;
      case 'tunnel':
        return t.settingsTunnel;
      case 'providers':
        return t.settingsProviders;
      case 'ping':
        return t.settingsPing;
      case 'about':
        return t.settingsAbout;
      case 'schemes':
        return t.settingsUrlSchemes;
      case 'backup':
        return t.settingsBackup;
      case 'support':
        return t.settingsSupport;
      case 'advanced':
        return t.settingsAdvanced;
      case 'logs':
        return t.settingsLogs;
      case 'icons':
        return lang === 'en' ? 'App icon' : 'Иконка приложения';
      case 'language':
        return lang === 'en' ? 'Language' : 'Язык';
      case 'excluded-routes':
        return lang === 'en' ? 'Excluded routes' : 'Исключённые маршруты';
    }
  };

  const handleCreatePin = async () => {
    if (!/^\d{4,6}$/.test(newPin) || newPin !== confirmPin) {
      setPinError(true);
      return;
    }
    await pinLockStore.setPin(newPin);
    setAppLockEnabled(true);
    onPinStateChanged(true);
    setShowCreatePin(false);
    setNewPin('');
    setConfirmPin('');
    setPinError(false);
    onToast(lang === 'en' ? 'App lock enabled' : 'Блокировка включена', 'success');
  };

  const handleDisablePin = async () => {
    const ok = await pinLockStore.verifyPin(currentPin);
    if (!ok) {
      setCurrentPin('');
      setPinError(true);
      return;
    }
    pinLockStore.clearPin();
    setAppLockEnabled(false);
    onPinStateChanged(false);
    setShowDisablePin(false);
    setCurrentPin('');
    setPinError(false);
    onToast(lang === 'en' ? 'App lock disabled' : 'Блокировка отключена', 'info');
  };

  const handleAddCidrs = () => {
    const lines = cidrInput
      .split(/\r?\n/)
      .map((l) => l.trim())
      .filter(Boolean);
    const valid = Array.from(
      new Set(lines.map(normalizeCidrForRoute).filter((x): x is string => Boolean(x)))
    );
    if (valid.length === 0) {
      onToast(
        lang === 'en' ? 'Enter valid CIDR ranges' : 'Введите корректные CIDR-диапазоны',
        'error'
      );
      return;
    }
    const existing = settings.excludedRoutes
      .split(/\r?\n/)
      .map((l) => l.trim())
      .filter(Boolean);
    const merged = Array.from(new Set([...existing, ...valid])).join('\n');
    onUpdateSettings({ excludedRoutes: merged });
    setCidrInput('');
    const invalidCount = lines.length - valid.length;
    onToast(
      invalidCount > 0
        ? lang === 'en'
          ? 'Valid ranges saved; invalid entries skipped'
          : 'Сохранены корректные диапазоны; неверные пропущены'
        : lang === 'en'
          ? 'Routes saved'
          : 'Маршруты сохранены',
      'success'
    );
  };

  const handleRemoveCidr = (target: string) => {
    const remaining = settings.excludedRoutes
      .split(/\r?\n/)
      .map((l) => l.trim())
      .filter((l) => l && l !== target);
    onUpdateSettings({ excludedRoutes: remaining.join('\n') });
  };

  const handleAddAppPkg = () => {
    const pkg = appPkgInput.trim();
    if (!pkg) return;
    if (!settings.proxiedApps.includes(pkg)) {
      onUpdateSettings({ proxiedApps: [...settings.proxiedApps, pkg] });
    }
    setAppPkgInput('');
  };

  const renderOverview = () => (
    <div className="space-y-5">
      <Section title={lang === 'en' ? 'PER-APP PROXY' : 'ПРОКСИ ПО ПРИЛОЖЕНИЯМ'}>
        <SettingLinkRow
          title={t.settingsProxyApps}
          summary={settings.appProxyEnabled ? t.settingsOn : t.settingsOff}
          onClick={() => setRoute('proxy')}
        />
      </Section>

      <Section title={lang === 'en' ? 'APPEARANCE' : 'ОФОРМЛЕНИЕ'}>
        <SettingLinkRow
          title={t.settingsAppearance}
          summary={settings.theme}
          onClick={() => setRoute('appearance')}
        />
      </Section>

      <Section title={lang === 'en' ? 'CONNECTION' : 'СОЕДИНЕНИЕ'}>
        <SettingLinkRow
          title={t.settingsConnection}
          summary={t.settingsShortConfigure}
          onClick={() => setRoute('connection')}
        />
      </Section>

      <Section title={lang === 'en' ? 'TUNNEL' : 'ТУННЕЛЬ'}>
        <SettingLinkRow
          title={t.settingsTunnel}
          summary={t.settingsShortConfigure}
          onClick={() => setRoute('tunnel')}
        />
      </Section>

      <Section title={lang === 'en' ? 'PROVIDERS' : 'ПРОВАЙДЕРЫ'}>
        <SettingLinkRow
          title={t.settingsProviders}
          summary={settings.provider}
          onClick={() => setRoute('providers')}
        />
        <SettingLinkRow
          title={t.settingsPing}
          summary={settings.pingProvider}
          onClick={() => setRoute('ping')}
        />
      </Section>

      <Section title={lang === 'en' ? 'APP' : 'ПРИЛОЖЕНИЕ'}>
        <SettingLinkRow
          title={t.settingsAbout}
          summary="Goblin VPN"
          onClick={() => setRoute('about')}
        />
        <SettingLinkRow
          title={t.settingsUrlSchemes}
          summary="goblin://"
          onClick={() => setRoute('schemes')}
        />
        <SettingLinkRow
          title={t.settingsBackup}
          onClick={() => setRoute('backup')}
        />
        <SettingLinkRow
          title={t.settingsSupport}
          onClick={() => setRoute('support')}
        />
      </Section>

      <Section title={t.appLockSection}>
        <SettingToggleRow
          title={t.appLockToggle}
          subtitle={t.appLockSummary}
          checked={appLockEnabled}
          onChange={(enabled) => {
            setPinError(false);
            if (enabled) {
              setNewPin('');
              setConfirmPin('');
              setShowCreatePin(true);
            } else {
              setCurrentPin('');
              setShowDisablePin(true);
            }
          }}
        />
      </Section>

      <Section title={lang === 'en' ? 'PERFORMANCE' : 'ПРОИЗВОДИТЕЛЬНОСТЬ'}>
        <SettingLinkRow
          title={t.settingsAdvanced}
          summary={settings.core}
          onClick={() => setRoute('advanced')}
        />
        <SettingToggleRow
          title={lang === 'en' ? 'Disconnect on lock' : 'Отключать при блокировке'}
          subtitle={
            lang === 'en' ? 'Drop session when screen locks' : 'Разрывать при блокировке экрана'
          }
          checked={settings.disconnectOnLock}
          onChange={(v) => onUpdateSettings({ disconnectOnLock: v })}
        />
        <SettingToggleRow
          title={lang === 'en' ? 'Memory monitoring' : 'Мониторинг памяти'}
          subtitle={lang === 'en' ? 'Display on home screen' : 'Показывать на главном экране'}
          checked={settings.memoryMonitoring}
          onChange={(v) => onUpdateSettings({ memoryMonitoring: v })}
        />
      </Section>

      <Section title={lang === 'en' ? 'DEBUG' : 'ОТЛАДКА'}>
        <SettingLinkRow
          title={t.settingsLogs}
          summary={`${settings.logLevel} · ${settings.logDuration}`}
          onClick={() => setRoute('logs')}
        />
      </Section>

      <button
        type="button"
        onClick={() => setShowResetDialog(true)}
        className="w-full rounded-[18px] py-3 text-sm font-semibold cursor-pointer transition-opacity hover:opacity-90"
        style={{
          backgroundColor: 'var(--gb-danger-bg)',
          color: 'var(--gb-danger-text)',
        }}
      >
        {t.settingsReset}
      </button>
    </div>
  );

  const renderContent = () => {
    switch (route) {
      case 'overview':
        return renderOverview();

      case 'proxy':
        return (
          <div className="space-y-5">
            <SettingToggleRow
              title={lang === 'en' ? 'Enable per-app proxy' : 'Включить прокси по приложениям'}
              subtitle={
                lang === 'en'
                  ? 'Route selected app packages through the tunnel'
                  : 'Маршрутизация трафика по приложениям'
              }
              checked={settings.appProxyEnabled}
              onChange={(v) => onUpdateSettings({ appProxyEnabled: v })}
            />
            <InfoCard>
              {lang === 'en'
                ? 'Browser builds cannot inspect installed device apps directly. You can still maintain package IDs here — they are preserved in backups for the Android client.'
                : 'Браузерная версия не имеет доступа к списку установленных приложений, но вы можете сохранять package ID — они переносятся через резервные копии в Android-клиент.'}
            </InfoCard>
            {settings.appProxyEnabled && (
              <Section title={lang === 'en' ? 'APPLICATIONS' : 'ПРИЛОЖЕНИЯ'}>
                <div className="flex gap-2">
                  <input
                    type="text"
                    value={appPkgInput}
                    onChange={(e) => setAppPkgInput(e.target.value)}
                    onKeyDown={(e) => e.key === 'Enter' && handleAddAppPkg()}
                    placeholder="com.example.browser"
                    className="flex-1 rounded-xl border border-[var(--gb-border-strong)] bg-[var(--gb-surface)] px-3.5 py-2.5 text-sm font-mono-tabular focus:outline-none focus:border-[var(--gb-primary)]"
                  />
                  <button
                    type="button"
                    onClick={handleAddAppPkg}
                    className="inline-flex items-center gap-1 rounded-xl bg-[var(--gb-primary)] text-[var(--gb-on-primary)] px-4 text-sm font-semibold cursor-pointer"
                  >
                    <Plus className="h-4 w-4" />
                    <span>{lang === 'en' ? 'Add' : 'Добавить'}</span>
                  </button>
                </div>
                {settings.proxiedApps.length === 0 ? (
                  <p className="text-xs text-[var(--gb-text-muted)] px-1">
                    {lang === 'en' ? 'No apps added yet.' : 'Приложения пока не добавлены.'}
                  </p>
                ) : (
                  settings.proxiedApps.map((pkg) => (
                    <div
                      key={pkg}
                      className="flex items-center justify-between rounded-[16px] border border-[var(--gb-border)] bg-[var(--gb-surface)] px-4 py-2.5"
                    >
                      <span className="text-xs font-mono-tabular text-[var(--gb-text)]">{pkg}</span>
                      <button
                        type="button"
                        onClick={() =>
                          onUpdateSettings({
                            proxiedApps: settings.proxiedApps.filter((p) => p !== pkg),
                          })
                        }
                        className="text-[var(--gb-error)] hover:opacity-80 cursor-pointer p-1"
                        aria-label={`Remove ${pkg}`}
                      >
                        <Trash2 className="h-4 w-4" />
                      </button>
                    </div>
                  ))
                )}
              </Section>
            )}
          </div>
        );

      case 'appearance':
        return (
          <div className="space-y-5">
            {/* AppearancePreview matching SettingsActivity.kt */}
            <div className="rounded-[22px] border border-[var(--gb-border)] bg-[var(--gb-surface-variant)] p-4 space-y-3">
              <div className="flex items-center justify-between">
                <span className="text-sm font-bold tracking-[0.14em]">GOBLIN VPN</span>
                <span className="text-xs font-semibold text-[var(--gb-primary)]">
                  {lang === 'en' ? 'Protected' : 'Защищено'}
                </span>
              </div>
              <div className="flex items-center justify-between rounded-2xl bg-[var(--gb-surface)] border border-[var(--gb-border)] px-3.5 py-3 text-sm">
                <span className="font-semibold text-[var(--gb-primary)]">
                  {lang === 'en' ? 'Connected' : 'Подключено'}
                </span>
                <span className="text-xs text-[var(--gb-text-muted)]">🇳🇱 Netherlands #1</span>
              </div>
            </div>

            <Section title={lang === 'en' ? 'THEME' : 'ТЕМА'}>
              {(
                [
                  ['Авто', lang === 'en' ? 'Follow system theme' : 'Следует за системной темой', '#778079'],
                  ['Зелёная', lang === 'en' ? 'Dark forest with green accent' : 'Тёмный лес с зелёным акцентом', '#9AFF5A'],
                  ['Светлая', lang === 'en' ? 'Light mode with soft tones' : 'Светлый режим с мягкими цветами', '#F4F7F1'],
                  ['Тёмная', lang === 'en' ? 'Pure dark with cyan accent' : 'Чистый тёмный с голубым акцентом', '#80D8FF'],
                ] as const
              ).map(([name, desc, swatch]) => (
                <button
                  key={name}
                  type="button"
                  onClick={() => onUpdateSettings({ theme: name })}
                  className="w-full flex items-center gap-3 rounded-[18px] border bg-[var(--gb-surface)] px-4 py-3 text-left cursor-pointer transition-colors"
                  style={{
                    borderColor: settings.theme === name ? 'var(--gb-primary)' : 'var(--gb-border)',
                  }}
                >
                  <span
                    className="h-7 w-7 rounded-full shrink-0 border border-black/15"
                    style={{ backgroundColor: swatch }}
                  />
                  <div className="flex-1 min-w-0">
                    <div className="text-sm font-semibold">{name}</div>
                    <div className="text-xs text-[var(--gb-text-muted)]">{desc}</div>
                  </div>
                  {settings.theme === name && (
                    <span className="text-lg text-[var(--gb-primary)] font-bold">✓</span>
                  )}
                </button>
              ))}
            </Section>

            <Section title={lang === 'en' ? 'ADDITIONAL' : 'ДОПОЛНИТЕЛЬНО'}>
              <SettingToggleRow
                title="Material You"
                subtitle={
                  lang === 'en'
                    ? 'Use system wallpaper colors (Android 12+)'
                    : 'Использовать цвета обоев системы'
                }
                checked={settings.materialYou}
                onChange={(v) => onUpdateSettings({ materialYou: v })}
              />
              <SettingToggleRow
                title={lang === 'en' ? 'AMOLED Black' : 'AMOLED чёрный'}
                subtitle={
                  lang === 'en'
                    ? 'Pure black background for OLED displays'
                    : 'Чистый чёрный фон — экономит заряд на OLED'
                }
                checked={settings.amoledBlack}
                onChange={(v) => onUpdateSettings({ amoledBlack: v })}
              />
            </Section>

            <Section title={lang === 'en' ? 'TEXT SIZE' : 'РАЗМЕР ТЕКСТА'}>
              <div className="rounded-[18px] border border-[var(--gb-border)] bg-[var(--gb-surface)] p-4 space-y-3">
                <p style={{ fontSize: `${12 + settings.textSize * 2}px` }}>
                  {lang === 'en'
                    ? 'The quick brown fox jumps over the lazy dog'
                    : 'Съешь ещё этих мягких французских булок'}
                </p>
                <input
                  type="range"
                  min={0}
                  max={2}
                  step={1}
                  value={settings.textSize}
                  onChange={(e) => onUpdateSettings({ textSize: Number(e.target.value) })}
                  className="w-full accent-[var(--gb-primary)] cursor-pointer"
                />
                <div className="flex justify-between text-xs text-[var(--gb-text-muted)]">
                  <span>{lang === 'en' ? 'Small' : 'Меньше'}</span>
                  <span>{lang === 'en' ? 'Normal' : 'Обычный'}</span>
                  <span>{lang === 'en' ? 'Large' : 'Больше'}</span>
                </div>
              </div>
            </Section>

            <Section title={lang === 'en' ? 'CONNECTION STYLE' : 'СТИЛЬ ПОДКЛЮЧЕНИЯ'}>
              <div className="grid grid-cols-2 gap-2.5">
                {(['Классический', 'Компактный'] as const).map((style) => (
                  <button
                    key={style}
                    type="button"
                    onClick={() => onUpdateSettings({ connectionStyle: style })}
                    className="rounded-2xl border py-3 px-3 text-sm font-medium cursor-pointer transition-colors"
                    style={{
                      borderColor:
                        settings.connectionStyle === style
                          ? 'var(--gb-primary)'
                          : 'var(--gb-border)',
                      backgroundColor:
                        settings.connectionStyle === style
                          ? 'var(--gb-surface-variant)'
                          : 'var(--gb-surface)',
                      color:
                        settings.connectionStyle === style
                          ? 'var(--gb-primary)'
                          : 'var(--gb-text)',
                    }}
                  >
                    {style} {settings.connectionStyle === style ? '✓' : ''}
                  </button>
                ))}
              </div>
              <SettingToggleRow
                title={lang === 'en' ? 'Pin connect button' : 'Закрепить кнопку подключения'}
                subtitle={
                  lang === 'en'
                    ? 'Scroll only the server list in classic mode'
                    : 'В классическом режиме прокручивается только список серверов.'
                }
                checked={settings.pinConnectButton}
                onChange={(v) => onUpdateSettings({ pinConnectButton: v })}
              />
            </Section>

            <Section title={lang === 'en' ? 'PERSONALIZATION' : 'ПЕРСОНАЛИЗАЦИЯ'}>
              <SettingLinkRow
                title={lang === 'en' ? 'Language' : 'Язык'}
                summary={settings.language}
                onClick={() => setRoute('language')}
              />
              <SettingLinkRow
                title={lang === 'en' ? 'App icon' : 'Иконка приложения'}
                summary={settings.appIcon}
                onClick={() => setRoute('icons')}
              />
              <SettingToggleRow
                title={lang === 'en' ? 'Vibration' : 'Вибрация'}
                subtitle={lang === 'en' ? 'Haptic feedback on actions' : 'Виброотклик при нажатиях'}
                checked={settings.vibration}
                onChange={(v) => onUpdateSettings({ vibration: v })}
              />
            </Section>
          </div>
        );

      case 'connection':
        return (
          <div className="space-y-5">
            <Section title={lang === 'en' ? 'APP BEHAVIOR' : 'ПОВЕДЕНИЕ ПРИЛОЖЕНИЯ'}>
              <SettingToggleRow
                title={lang === 'en' ? 'Auto-connect' : 'Автоподключение'}
                subtitle={
                  lang === 'en' ? 'Connect on app launch' : 'Подключаться при запуске приложения'
                }
                checked={settings.autoConnect}
                onChange={(v) => onUpdateSettings({ autoConnect: v })}
              />
              <SettingToggleRow
                title={
                  lang === 'en' ? 'Auto-connect on boot' : 'Автоподключение при загрузке устройства'
                }
                checked={settings.autoConnectOnBoot}
                onChange={(v) => onUpdateSettings({ autoConnectOnBoot: v })}
              />
              <SettingToggleRow
                title={lang === 'en' ? 'Quick tile server & status' : 'Сервер и статус в плитке'}
                checked={settings.tileShowStatus}
                onChange={(v) => onUpdateSettings({ tileShowStatus: v })}
              />
              <SettingToggleRow
                title="Kill Switch"
                subtitle={
                  lang === 'en'
                    ? 'Block internet outside the tunnel'
                    : 'Блокировать интернет без туннеля'
                }
                checked={settings.killSwitch}
                onChange={(v) => onUpdateSettings({ killSwitch: v })}
              />
              <SettingToggleRow
                title={lang === 'en' ? 'Allow LAN connections' : 'Разрешить LAN подключения'}
                subtitle={
                  lang === 'en' ? 'Exclude local network' : 'Исключить локальную сеть из туннеля'
                }
                checked={settings.allowLan}
                onChange={(v) => onUpdateSettings({ allowLan: v })}
              />
              <SettingToggleRow
                title={lang === 'en' ? 'Hotspot access' : 'Доступ через хотспот'}
                subtitle={
                  lang === 'en'
                    ? 'Bind SOCKS5/HTTP proxy to 0.0.0.0'
                    : 'Привязать SOCKS5/HTTP прокси к 0.0.0.0'
                }
                checked={settings.hotspotAccess}
                onChange={(v) => onUpdateSettings({ hotspotAccess: v })}
              />
              <SettingToggleRow
                title={lang === 'en' ? 'LAN via proxy' : 'LAN через прокси'}
                subtitle={
                  lang === 'en'
                    ? 'Route local traffic via proxy'
                    : 'Направить локальный трафик через прокси'
                }
                checked={settings.lanViaProxy}
                onChange={(v) => onUpdateSettings({ lanViaProxy: v })}
              />
            </Section>

            <Section title={lang === 'en' ? 'SUBSCRIPTIONS' : 'ДОПОЛНИТЕЛЬНО'}>
              <SettingToggleRow
                title={lang === 'en' ? 'Auto-refresh subscription' : 'Автообновление подписки'}
                checked={settings.autoRefreshSubscription}
                onChange={(v) => onUpdateSettings({ autoRefreshSubscription: v })}
              />
              {settings.autoRefreshSubscription && (
                <div className="space-y-2">
                  {[1, 6, 12, 24].map((hours) => (
                    <ChoiceRow
                      key={hours}
                      title={lang === 'en' ? `Every ${hours} h` : `Каждые ${hours} ч`}
                      selected={settings.subscriptionRefreshHours === hours}
                      onClick={() => onUpdateSettings({ subscriptionRefreshHours: hours })}
                    />
                  ))}
                </div>
              )}
            </Section>

            <Section title={lang === 'en' ? 'DIAGNOSTICS' : 'ДИАГНОСТИКА'}>
              <SettingLinkRow
                title={lang === 'en' ? 'Check IP and leaks' : 'Проверить IP и утечки'}
                summary={lang === 'en' ? 'Run' : 'Проверить'}
                onClick={onCheckIpLeaks}
              />
            </Section>
          </div>
        );

      case 'tunnel':
        return (
          <div className="space-y-5">
            <Section title={lang === 'en' ? 'TUNNEL MODE' : 'РЕЖИМ ТУННЕЛЯ'}>
              <SelectRow
                title={lang === 'en' ? 'Tunnel mode' : 'Режим туннеля'}
                value={settings.tunnelMode}
                options={['TUN + Proxy', 'TUN', 'Proxy-only']}
                onChange={(v) =>
                  onUpdateSettings({ tunnelMode: v as SettingsUiState['tunnelMode'] })
                }
              />
              <SettingToggleRow
                title={lang === 'en' ? 'Routing profiles' : 'Профили маршрутизации'}
                checked={settings.routingProfilesEnabled}
                onChange={(v) => onUpdateSettings({ routingProfilesEnabled: v })}
              />
              <SettingToggleRow
                title={lang === 'en' ? 'Speed in notification' : 'Скорость в уведомлении'}
                checked={settings.notificationSpeed}
                onChange={(v) => onUpdateSettings({ notificationSpeed: v })}
              />
              <SettingToggleRow
                title={lang === 'en' ? 'Keep device awake' : 'Держать устройство активным'}
                checked={settings.keepAwake}
                onChange={(v) => onUpdateSettings({ keepAwake: v })}
              />
              <SettingToggleRow
                title={lang === 'en' ? 'Fragmentation' : 'Фрагментирование'}
                subtitle={lang === 'en' ? 'Packet fragmentation for DPI' : 'Обход DPI через фрагментацию'}
                checked={settings.fragmentation}
                onChange={(v) => onUpdateSettings({ fragmentation: v })}
              />
              <SettingToggleRow
                title={lang === 'en' ? 'Multiplexing (Mux)' : 'Мультиплексирование (Mux)'}
                checked={settings.mux}
                onChange={(v) => onUpdateSettings({ mux: v })}
              />
            </Section>

            <Section title={lang === 'en' ? 'NETWORK' : 'СЕТЬ'}>
              <SelectRow
                title={lang === 'en' ? 'IP Type' : 'Тип IP'}
                value={settings.ipType}
                options={['Авто', 'IPv4', 'IPv6']}
                onChange={(v) => onUpdateSettings({ ipType: v as SettingsUiState['ipType'] })}
              />
              <SelectRow
                title="DNS"
                value={settings.dnsMode}
                options={['Внутренний (скрытый)', 'Cloudflare', 'Google', 'Quad9']}
                onChange={(mode) => {
                  const patch: Partial<SettingsUiState> = {
                    dnsMode: mode as SettingsUiState['dnsMode'],
                  };
                  if (mode === 'Cloudflare') {
                    patch.primaryDns = '1.1.1.1';
                    patch.secondaryDns = '1.0.0.1';
                  } else if (mode === 'Google') {
                    patch.primaryDns = '8.8.8.8';
                    patch.secondaryDns = '8.8.4.4';
                  } else if (mode === 'Quad9') {
                    patch.primaryDns = '9.9.9.9';
                    patch.secondaryDns = '149.112.112.112';
                  }
                  onUpdateSettings(patch);
                }}
              />
              <SelectRow
                title={lang === 'en' ? 'Tunnel MTU' : 'MTU туннеля'}
                value={settings.tunnelMtu}
                options={['Авто', '1280', '1400', '1500']}
                onChange={(v) =>
                  onUpdateSettings({ tunnelMtu: v as SettingsUiState['tunnelMtu'] })
                }
              />
              <SettingToggleRow
                title={lang === 'en' ? 'Block IPv6' : 'Блокировать IPv6'}
                checked={settings.blockIpv6}
                onChange={(v) => onUpdateSettings({ blockIpv6: v })}
              />
            </Section>

            <Section title={lang === 'en' ? 'MEMORY' : 'ПАМЯТЬ'}>
              <div className="rounded-[18px] border border-[var(--gb-border)] bg-[var(--gb-surface)] p-4 space-y-3">
                <div className="text-sm font-medium tabular-nums">
                  {lang === 'en' ? 'Limit:' : 'Предел:'}{' '}
                  {settings.unlimitedMemory
                    ? lang === 'en'
                      ? 'Unlimited'
                      : 'без ограничений'
                    : `${settings.memoryLimit} MB`}
                </div>
                <div className="flex flex-wrap gap-2">
                  {[40, 60, 80, 100, 128, 256].map((limit) => {
                    const active = settings.memoryLimit === limit && !settings.unlimitedMemory;
                    return (
                      <button
                        key={limit}
                        type="button"
                        onClick={() =>
                          onUpdateSettings({ memoryLimit: limit, unlimitedMemory: false })
                        }
                        className="px-3 py-1.5 rounded-lg text-xs font-mono-tabular border cursor-pointer transition-colors"
                        style={{
                          borderColor: active ? 'var(--gb-primary)' : 'var(--gb-border-strong)',
                          backgroundColor: active
                            ? 'var(--gb-surface-selected)'
                            : 'var(--gb-surface-variant)',
                          color: active ? 'var(--gb-primary)' : 'var(--gb-text)',
                        }}
                      >
                        {limit} MB
                      </button>
                    );
                  })}
                </div>
              </div>
              <SettingToggleRow
                title={lang === 'en' ? 'Remove limit' : 'Снять ограничение'}
                checked={settings.unlimitedMemory}
                onChange={(v) => onUpdateSettings({ unlimitedMemory: v })}
              />
            </Section>

            <Section title={lang === 'en' ? 'SOCKS5 AUTHENTICATION' : 'SOCKS5 АВТОРИЗАЦИЯ'}>
              <SettingToggleRow
                title={lang === 'en' ? 'Enable authentication' : 'Включить авторизацию'}
                checked={settings.socksAuthEnabled}
                onChange={(v) => onUpdateSettings({ socksAuthEnabled: v })}
              />
              <CopyValueRow
                title={lang === 'en' ? 'Username' : 'Логин'}
                value={settings.socksUsername}
                onCopy={onCopy}
              />
              <div className="rounded-[18px] border border-[var(--gb-border)] bg-[var(--gb-surface)] px-4 py-3 space-y-1.5">
                <label className="text-xs text-[var(--gb-text-muted)]">
                  {lang === 'en' ? 'Password' : 'Пароль'}
                </label>
                <div className="flex items-center gap-2">
                  <input
                    type="password"
                    value={settings.socksPassword}
                    onChange={(e) => onUpdateSettings({ socksPassword: e.target.value.slice(0, 128) })}
                    className="flex-1 rounded-lg border border-[var(--gb-border-strong)] bg-[var(--gb-bg)] px-3 py-1.5 text-sm font-mono-tabular focus:outline-none focus:border-[var(--gb-primary)]"
                  />
                  <button
                    type="button"
                    onClick={() => onCopy('SOCKS5 password', settings.socksPassword)}
                    className="text-xs font-medium text-[var(--gb-primary)] px-2 py-1.5 cursor-pointer"
                  >
                    {lang === 'en' ? 'Copy' : 'Копировать'}
                  </button>
                </div>
              </div>
              <CopyValueRow
                title={lang === 'en' ? 'Address' : 'Адрес'}
                value={settings.socksAddress}
                onCopy={onCopy}
              />
              <div className="rounded-[18px] border border-[var(--gb-border)] bg-[var(--gb-surface)] px-4 py-3 flex items-center justify-between gap-4">
                <label className="text-sm font-medium">
                  {lang === 'en' ? 'Port (1024–65535)' : 'Порт (1024–65535)'}
                </label>
                <input
                  type="number"
                  min={1024}
                  max={65535}
                  value={settings.socksPort}
                  onChange={(e) => {
                    const n = Number(e.target.value);
                    if (Number.isInteger(n) && n >= 1024 && n <= 65535) {
                      onUpdateSettings({ socksPort: n });
                    }
                  }}
                  className="w-28 rounded-lg border border-[var(--gb-border-strong)] bg-[var(--gb-bg)] px-3 py-1.5 text-sm font-mono-tabular text-right focus:outline-none focus:border-[var(--gb-primary)]"
                />
              </div>
            </Section>

            <Section title={lang === 'en' ? 'VPN DNS SERVER' : 'DNS-СЕРВЕР VPN'}>
              {(
                [
                  ['Cloudflare', '1.1.1.1', '1.0.0.1'],
                  ['Google', '8.8.8.8', '8.8.4.4'],
                  ['Quad9', '9.9.9.9', '149.112.112.112'],
                ] as const
              ).map(([name, primary, secondary]) => (
                <ChoiceRow
                  key={primary}
                  title={`${name} · ${primary}`}
                  selected={settings.primaryDns === primary}
                  onClick={() =>
                    onUpdateSettings({ primaryDns: primary, secondaryDns: secondary })
                  }
                />
              ))}
            </Section>

            <Section title={lang === 'en' ? 'ROUTING' : 'МАРШРУТИЗАЦИЯ'}>
              <SettingLinkRow
                title={lang === 'en' ? 'Excluded routes' : 'Исключённые маршруты'}
                summary={lang === 'en' ? 'IP ranges' : 'IP диапазоны'}
                onClick={() => setRoute('excluded-routes')}
              />
            </Section>
          </div>
        );

      case 'providers':
        return (
          <Section title={lang === 'en' ? 'PROVIDER' : 'ПРОВАЙДЕР'}>
            {(['Авто', 'Ручной'] as const).map((provider) => (
              <ChoiceRow
                key={provider}
                title={provider}
                selected={settings.provider === provider}
                onClick={() => onUpdateSettings({ provider })}
              />
            ))}
          </Section>
        );

      case 'ping':
        return (
          <Section title={lang === 'en' ? 'PING SERVICE' : 'СЕРВИС ПИНГА'}>
            {(['Cloudflare', 'Google'] as const).map((p) => (
              <ChoiceRow
                key={p}
                title={p}
                selected={settings.pingProvider === p}
                onClick={() => onUpdateSettings({ pingProvider: p })}
              />
            ))}
          </Section>
        );

      case 'advanced':
        return (
          <div className="space-y-5">
            <Section title={lang === 'en' ? 'CONNECTIONS' : 'СОЕДИНЕНИЯ'}>
              <StepperRow
                title={lang === 'en' ? 'Idle timeout' : 'Таймаут простоя'}
                subtitle={
                  lang === 'en'
                    ? 'Wait time for inactive connections'
                    : 'Время ожидания для неактивных соединений'
                }
                value={settings.idleTimeout}
                unit={lang === 'en' ? 's' : 'сек'}
                min={30}
                max={3600}
                step={30}
                onChange={(v) => onUpdateSettings({ idleTimeout: v })}
              />
              <StepperRow
                title={lang === 'en' ? 'TCP connections' : 'TCP соединений'}
                subtitle={
                  lang === 'en' ? 'Maximum concurrent TCP' : 'Максимум одновременных TCP'
                }
                value={settings.maxTcpConnections}
                min={1}
                max={4096}
                step={16}
                onChange={(v) => onUpdateSettings({ maxTcpConnections: v })}
              />
              <StepperRow
                title={lang === 'en' ? 'UDP connections' : 'UDP соединений'}
                subtitle={
                  lang === 'en' ? 'Maximum concurrent UDP' : 'Максимум одновременных UDP'
                }
                value={settings.maxUdpConnections}
                min={1}
                max={2048}
                step={16}
                onChange={(v) => onUpdateSettings({ maxUdpConnections: v })}
              />
            </Section>

            <Section title={lang === 'en' ? 'NETWORK' : 'СЕТЬ'}>
              <SettingToggleRow
                title={lang === 'en' ? 'Traffic sniffing' : 'Анализ трафика'}
                subtitle={
                  lang === 'en'
                    ? 'Detect protocols for routing rules'
                    : 'Sniffing для определения протоколов'
                }
                checked={settings.sniffing}
                onChange={(v) => onUpdateSettings({ sniffing: v })}
              />
            </Section>

            <Section title={lang === 'en' ? 'EXCLUDED ROUTES' : 'ИСКЛЮЧЁННЫЕ МАРШРУТЫ'}>
              <SettingLinkRow
                title={lang === 'en' ? 'Excluded routes' : 'Исключённые маршруты'}
                summary="CIDR"
                onClick={() => setRoute('excluded-routes')}
              />
            </Section>

            <Section title={lang === 'en' ? 'CORE' : 'ЯДРО'}>
              <ChoiceRow
                title="Xray Core"
                selected={settings.core === 'Xray Core'}
                onClick={() => onUpdateSettings({ core: 'Xray Core' })}
              />
            </Section>
          </div>
        );

      case 'logs':
        return (
          <div className="space-y-5">
            <Section title={lang === 'en' ? 'COLLECTED LOGS' : 'СОБРАННЫЕ ЛОГИ'}>
              <pre className="font-mono-tabular text-xs leading-relaxed rounded-[18px] border border-[var(--gb-border)] bg-[var(--gb-surface)] p-4 text-[var(--gb-text-muted)] max-h-80 min-h-[160px] overflow-auto whitespace-pre-wrap break-words">
                {logsText || t.tunnelLogsEmpty}
              </pre>
              <div className="grid grid-cols-3 gap-2">
                <button
                  type="button"
                  disabled={!logsText}
                  onClick={() => onCopy('Goblin VPN logs', logsText)}
                  className="inline-flex items-center justify-center gap-1.5 rounded-xl bg-[var(--gb-primary)] text-[var(--gb-on-primary)] py-2 text-xs font-semibold cursor-pointer disabled:opacity-40"
                >
                  <Copy className="h-3.5 w-3.5" />
                  <span>{t.tunnelLogsCopy}</span>
                </button>
                <button
                  type="button"
                  onClick={() => {
                    tunnelLogStore.clear();
                    setLogsText('');
                    onToast(lang === 'en' ? 'Logs cleared' : 'Логи очищены');
                  }}
                  className="inline-flex items-center justify-center gap-1.5 rounded-xl border border-[var(--gb-border-strong)] bg-[var(--gb-surface-variant)] py-2 text-xs font-medium cursor-pointer"
                >
                  <Trash2 className="h-3.5 w-3.5" />
                  <span>{t.tunnelLogsClear}</span>
                </button>
                <button
                  type="button"
                  disabled={!logsText}
                  onClick={() => {
                    const blob = new Blob([logsText], { type: 'text/plain' });
                    const url = URL.createObjectURL(blob);
                    const a = document.createElement('a');
                    a.href = url;
                    a.download = 'goblin-tunnel.log';
                    a.click();
                    URL.revokeObjectURL(url);
                  }}
                  className="inline-flex items-center justify-center gap-1.5 rounded-xl border border-[var(--gb-border-strong)] bg-[var(--gb-surface-variant)] py-2 text-xs font-medium cursor-pointer disabled:opacity-40"
                >
                  <Download className="h-3.5 w-3.5" />
                  <span>{lang === 'en' ? 'Export' : 'Файл'}</span>
                </button>
              </div>
            </Section>

            <Section title={lang === 'en' ? 'LATEST CRASH' : 'ПОСЛЕДНИЙ КРЭШ'}>
              {lastCrash ? (
                <div className="space-y-2">
                  <pre className="font-mono-tabular text-xs rounded-[18px] border border-[var(--gb-border)] bg-[var(--gb-surface)] p-3 text-[var(--gb-error)] max-h-40 overflow-auto">
                    {lastCrash}
                  </pre>
                  <button
                    type="button"
                    onClick={() => onCopy('Goblin VPN crash', lastCrash)}
                    className="px-4 py-2 rounded-xl border border-[var(--gb-border-strong)] bg-[var(--gb-surface-variant)] text-xs font-medium cursor-pointer"
                  >
                    {t.crashCopyLatest}
                  </button>
                </div>
              ) : (
                <InfoCard>{t.crashEmpty}</InfoCard>
              )}
            </Section>

            <Section title={lang === 'en' ? 'LOG LEVEL' : 'УРОВЕНЬ ЛОГИРОВАНИЯ'}>
              {(['None', 'Error', 'Warning', 'Info', 'Debug'] as const).map((level) => (
                <ChoiceRow
                  key={level}
                  title={level}
                  selected={settings.logLevel === level}
                  onClick={() => onUpdateSettings({ logLevel: level })}
                />
              ))}
            </Section>

            <Section title={lang === 'en' ? 'RETENTION' : 'ХРАНИТЬ'}>
              {(['1 час', '6 часов', '24 часа', '7 дней', 'Всегда'] as const).map((duration) => (
                <ChoiceRow
                  key={duration}
                  title={duration}
                  selected={settings.logDuration === duration}
                  onClick={() => onUpdateSettings({ logDuration: duration })}
                />
              ))}
            </Section>
          </div>
        );

      case 'backup':
        return (
          <BackupSection
            lang={lang}
            onCopy={onCopy}
            onShowQr={onShowQr}
            onRestored={onBackupRestored}
            onToast={onToast}
          />
        );

      case 'schemes': {
        const groups = [
          {
            title: lang === 'en' ? 'START TUNNEL' : 'ЗАПУСТИТЬ ТУННЕЛЬ',
            items: [
              { scheme: 'goblin://connect', desc: '' },
              { scheme: 'goblin://open', desc: '' },
            ],
          },
          {
            title: lang === 'en' ? 'STOP CONNECTION' : 'ОСТАНОВИТЬ СОЕДИНЕНИЕ',
            items: [
              { scheme: 'goblin://disconnect', desc: '' },
              { scheme: 'goblin://dose', desc: '' },
            ],
          },
          {
            title: lang === 'en' ? 'TOGGLE CONNECTION' : 'ПЕРЕКЛЮЧИТЬ СОЕДИНЕНИЕ',
            items: [{ scheme: 'goblin://toggle', desc: '' }],
          },
          {
            title: lang === 'en' ? 'ADD CONFIGURATION' : 'ДОБАВИТЬ КОНФИГУРАЦИЮ',
            items: [
              {
                scheme: 'goblin://import/{base64}',
                desc: lang === 'en' ? 'Import (auto-detect)' : 'Импорт (автоопределение типа)',
              },
              {
                scheme: 'goblin://add/{url}',
                desc: lang === 'en' ? 'Add by URL' : 'Добавить по URL',
              },
            ],
          },
          {
            title: lang === 'en' ? 'ROUTING' : 'МАРШРУТИЗАЦИЯ',
            items: [
              {
                scheme: 'goblin://routing/add/{base64}',
                desc: lang === 'en' ? 'Add routes' : 'Добавить маршруты',
              },
              {
                scheme: 'goblin://routing/onadd/{base64}',
                desc: lang === 'en' ? 'Add and apply' : 'Добавить и применить',
              },
            ],
          },
        ];
        return (
          <div className="space-y-5">
            <InfoCard>
              {lang === 'en'
                ? 'Use these URL schemes for automation via Shortcuts, Tasker, or other apps. Click copy or test a direct action in this client.'
                : 'Используйте эти схемы для автоматизации через Shortcuts, Tasker или другие приложения. Нажмите на схему, чтобы скопировать, или проверьте её работу.'}
            </InfoCard>
            {groups.map((group) => (
              <Section key={group.title} title={group.title}>
                {group.items.map((item) => (
                  <div
                    key={item.scheme}
                    className="flex items-center justify-between gap-3 rounded-[18px] border border-[var(--gb-border)] bg-[var(--gb-surface)] px-4 py-3"
                  >
                    <div className="min-w-0">
                      <div className="text-xs font-mono-tabular text-[var(--gb-primary)] truncate">
                        {item.scheme}
                      </div>
                      {item.desc && (
                        <div className="text-xs text-[var(--gb-text-muted)] mt-0.5">{item.desc}</div>
                      )}
                    </div>
                    <div className="flex items-center gap-1 shrink-0">
                      {!item.scheme.includes('{') && (
                        <button
                          type="button"
                          onClick={() => onRunDeepLink(item.scheme)}
                          className="h-8 w-8 inline-flex items-center justify-center rounded-lg border border-[var(--gb-border)] hover:border-[var(--gb-primary)] text-[var(--gb-text-muted)] hover:text-[var(--gb-primary)] cursor-pointer"
                          title={lang === 'en' ? 'Test command' : 'Выполнить'}
                        >
                          <Play className="h-3.5 w-3.5" />
                        </button>
                      )}
                      <button
                        type="button"
                        onClick={() => onCopy('URL scheme', item.scheme)}
                        className="h-8 w-8 inline-flex items-center justify-center rounded-lg border border-[var(--gb-border)] hover:border-[var(--gb-primary)] text-[var(--gb-text-muted)] hover:text-[var(--gb-primary)] cursor-pointer"
                        title={lang === 'en' ? 'Copy' : 'Копировать'}
                      >
                        <Copy className="h-3.5 w-3.5" />
                      </button>
                    </div>
                  </div>
                ))}
              </Section>
            ))}
          </div>
        );
      }

      case 'support': {
        const qrHist = profileStore.qrHistory();
        return (
          <div className="space-y-5">
            <Section title={lang === 'en' ? 'TRAFFIC SUMMARY' : 'ТРАФИК'}>
              <div className="grid grid-cols-3 gap-2.5">
                {[
                  { label: lang === 'en' ? '1 day' : '1 день', rec: trafficTotals.d1 },
                  { label: lang === 'en' ? '7 days' : '7 дней', rec: trafficTotals.d7 },
                  { label: lang === 'en' ? '30 days' : '30 дней', rec: trafficTotals.d30 },
                ].map((item) => (
                  <div
                    key={item.label}
                    className="rounded-[18px] border border-[var(--gb-border)] bg-[var(--gb-surface)] p-3 space-y-1"
                  >
                    <div className="text-xs text-[var(--gb-text-muted)]">{item.label}</div>
                    <div className="text-xs font-mono-tabular text-[var(--gb-good)]">
                      ↓ {formatTrafficBytes(item.rec.downloadBytes)}
                    </div>
                    <div className="text-xs font-mono-tabular text-[var(--gb-secondary)]">
                      ↑ {formatTrafficBytes(item.rec.uploadBytes)}
                    </div>
                  </div>
                ))}
              </div>
            </Section>

            <Section title={lang === 'en' ? 'DIAGNOSTICS' : 'ДИАГНОСТИКА'}>
              <SettingLinkRow
                title={lang === 'en' ? 'Check DNS & IP leaks' : 'Проверка DNS и утечек'}
                onClick={onCheckIpLeaks}
              />
              <SettingLinkRow
                title={lang === 'en' ? 'Copy diagnostics' : 'Копировать диагностику'}
                onClick={() => {
                  const text = [
                    `Goblin VPN 0.3.14 (Web)`,
                    `Status: ${connected ? 'Connected' : 'Disconnected'}`,
                    `UserAgent: ${navigator.userAgent}`,
                    `Core: ${settings.core}`,
                    `DNS: ${settings.primaryDns}, ${settings.secondaryDns}`,
                  ].join('\n');
                  onCopy('Diagnostics', text);
                }}
              />
              <SettingLinkRow
                title={lang === 'en' ? 'QR import history' : 'История QR'}
                summary={`${qrHist.length}`}
                onClick={() => setShowQrHistory(true)}
              />
            </Section>

            <Section title={lang === 'en' ? 'CRASH REPORTS (OPT-IN)' : 'ОТЧЁТЫ ОБ ОШИБКАХ'}>
              <SettingToggleRow
                title={lang === 'en' ? 'Allow diagnostic reports' : 'Разрешить отправку отчётов'}
                subtitle={
                  lang === 'en'
                    ? 'Sanitized reports sent only to your HTTPS endpoint'
                    : 'Обезличенные отчёты отправляются только на ваш HTTPS-адрес'
                }
                checked={crashConsent}
                onChange={(v) => {
                  setCrashConsent(v);
                  crashReportStore.setConsent(v);
                }}
              />
              <div className="rounded-[18px] border border-[var(--gb-border)] bg-[var(--gb-surface)] p-3.5 space-y-2">
                <label className="text-xs text-[var(--gb-text-muted)]">HTTPS Endpoint</label>
                <div className="flex gap-2">
                  <input
                    type="url"
                    value={crashEndpointInput}
                    onChange={(e) => setCrashEndpointInput(e.target.value)}
                    placeholder="https://server.example/api/reports"
                    className="flex-1 rounded-xl border border-[var(--gb-border-strong)] bg-[var(--gb-bg)] px-3 py-2 text-xs font-mono-tabular focus:outline-none focus:border-[var(--gb-primary)]"
                  />
                  <button
                    type="button"
                    onClick={() => {
                      const trimmed = crashEndpointInput.trim();
                      if (trimmed && !trimmed.startsWith('https://')) {
                        onToast(
                          lang === 'en' ? 'HTTPS URL required' : 'Нужен HTTPS адрес',
                          'error'
                        );
                        return;
                      }
                      crashReportStore.setEndpoint(trimmed);
                      onToast(
                        lang === 'en' ? 'Endpoint saved' : 'Endpoint отчётов сохранён',
                        'success'
                      );
                    }}
                    className="px-3.5 py-2 rounded-xl bg-[var(--gb-primary)] text-[var(--gb-on-primary)] text-xs font-semibold cursor-pointer"
                  >
                    {t.save}
                  </button>
                </div>
              </div>
            </Section>

            <Section title={lang === 'en' ? 'SESSION HISTORY' : 'ИСТОРИЯ ПОДКЛЮЧЕНИЙ'}>
              {sessions.length === 0 ? (
                <InfoCard>
                  {lang === 'en' ? 'No recorded sessions yet.' : 'История подключений пуста.'}
                </InfoCard>
              ) : (
                <div className="rounded-[18px] border border-[var(--gb-border)] bg-[var(--gb-surface)] divide-y divide-[var(--gb-border)] overflow-hidden">
                  {sessions.slice(0, 20).map((s, idx) => {
                    const sec = s.endedAt
                      ? Math.max(0, Math.round((s.endedAt - s.startedAt) / 1000))
                      : 0;
                    return (
                      <div
                        key={`${s.startedAt}-${idx}`}
                        className="flex items-center justify-between gap-3 px-4 py-2.5 text-xs"
                      >
                        <div className="min-w-0">
                          <div className="font-medium text-[var(--gb-text)] truncate">
                            {s.profileName}
                          </div>
                          <div className="text-[var(--gb-text-muted)] font-mono-tabular">
                            {formatDateTimeShort(s.startedAt)} · {sec}s
                          </div>
                        </div>
                        <span className="text-[var(--gb-text-soft)] shrink-0">{s.status}</span>
                      </div>
                    );
                  })}
                </div>
              )}
            </Section>

            <Modal
              open={showQrHistory}
              onClose={() => setShowQrHistory(false)}
              title={lang === 'en' ? 'QR history' : 'История QR'}
            >
              {qrHist.length === 0 ? (
                <p className="text-sm text-[var(--gb-text-muted)]">
                  {lang === 'en' ? 'QR history is empty.' : 'История QR пуста.'}
                </p>
              ) : (
                <div className="space-y-2">
                  {qrHist.map((entry, i) => (
                    <button
                      key={`${i}-${entry.slice(0, 12)}`}
                      type="button"
                      onClick={() => {
                        onImportUri(entry);
                        setShowQrHistory(false);
                      }}
                      className="w-full text-left rounded-xl border border-[var(--gb-border)] bg-[var(--gb-surface-variant)] px-3 py-2.5 text-xs font-mono-tabular truncate hover:border-[var(--gb-primary)] cursor-pointer"
                    >
                      {i + 1}. {entry.slice(0, 72)}
                    </button>
                  ))}
                </div>
              )}
            </Modal>
          </div>
        );
      }

      case 'about':
        return (
          <div className="space-y-5">
            <Section title={lang === 'en' ? 'LINKS' : 'ССЫЛКИ'}>
              {[
                {
                  label: lang === 'en' ? 'Terms of use' : 'Условия использования',
                  url: 'https://github.com/artembakhtarov15-byte/-1',
                },
                {
                  label: lang === 'en' ? 'Privacy policy' : 'Политика конфиденциальности',
                  url: 'https://github.com/artembakhtarov15-byte/-1/blob/main/PRIVACY.md',
                },
                {
                  label: lang === 'en' ? 'Third-party licenses' : 'Лицензии третьих сторон',
                  url: 'https://github.com/artembakhtarov15-byte/-1',
                },
                {
                  label: lang === 'en' ? 'Repository / Support' : 'Репозиторий / Поддержка',
                  url: 'https://github.com/artembakhtarov15-byte/-1/issues',
                },
              ].map((link) => (
                <a
                  key={link.label}
                  href={link.url}
                  target="_blank"
                  rel="noreferrer"
                  className="w-full flex items-center justify-between gap-3 rounded-[18px] border border-[var(--gb-border)] bg-[var(--gb-surface)] px-4 py-3.5 text-sm font-medium hover:border-[var(--gb-border-strong)] transition-colors"
                >
                  <span>{link.label}</span>
                  <span className="inline-flex items-center gap-1 text-xs text-[var(--gb-text-muted)]">
                    GitHub <ExternalLink className="h-3.5 w-3.5" />
                  </span>
                </a>
              ))}
            </Section>

            <p className="text-xs leading-relaxed text-[var(--gb-text-muted)] text-center px-4">
              {t.aboutDescription}
            </p>

            <Section title={lang === 'en' ? 'DEVICE' : 'УСТРОЙСТВО'}>
              <CopyValueRow
                title="Platform"
                value={navigator.platform || 'Web'}
                onCopy={onCopy}
                mono={false}
              />
              <CopyValueRow title="HWID" value={hwid} onCopy={onCopy} />
              <div className="flex items-center justify-between rounded-[18px] border border-[var(--gb-border)] bg-[var(--gb-surface)] px-4 py-3.5 text-sm">
                <span className="font-medium">
                  {lang === 'en' ? 'App version' : 'Версия приложения'}
                </span>
                <span className="font-mono-tabular text-xs text-[var(--gb-text-muted)]">0.3.14</span>
              </div>
              <SettingLinkRow
                title={lang === 'en' ? 'Check for updates' : 'Проверить обновления'}
                summary={updateInfo.checking ? '…' : updateInfo.tag || undefined}
                onClick={onCheckUpdates}
              />
            </Section>
          </div>
        );

      case 'icons':
        return (
          <div className="space-y-5">
            <div className="flex flex-col items-center py-4 gap-2">
              <div className="h-20 w-20 rounded-3xl bg-[var(--gb-surface-variant)] border border-[var(--gb-border)] flex items-center justify-center text-4xl text-[var(--gb-primary)]">
                {APP_ICONS.find(([id]) => id === settings.appIcon)?.[1] ?? '◉'}
              </div>
              <span className="text-sm font-medium capitalize">{settings.appIcon}</span>
            </div>
            <Section title={lang === 'en' ? 'ICON VARIANTS' : 'ВАРИАНТЫ ИКОНОК'}>
              <div className="grid grid-cols-4 gap-2.5">
                {APP_ICONS.map(([id, glyph]) => {
                  const selected = settings.appIcon === id;
                  return (
                    <button
                      key={id}
                      type="button"
                      onClick={() => onUpdateSettings({ appIcon: id })}
                      className="rounded-2xl border py-3 text-xl cursor-pointer transition-colors"
                      style={{
                        borderColor: selected ? 'var(--gb-primary)' : 'var(--gb-border)',
                        backgroundColor: selected
                          ? 'var(--gb-surface-variant)'
                          : 'var(--gb-surface)',
                        color: selected ? 'var(--gb-primary)' : 'var(--gb-text)',
                      }}
                    >
                      {glyph}
                    </button>
                  );
                })}
              </div>
            </Section>
          </div>
        );

      case 'language':
        return (
          <div className="space-y-5">
            <Section title={lang === 'en' ? 'APP LANGUAGE' : 'ЯЗЫК ПРИЛОЖЕНИЯ'}>
              {(['Русский', 'English'] as const).map((language) => (
                <ChoiceRow
                  key={language}
                  title={language}
                  selected={settings.language === language}
                  onClick={() => onUpdateSettings({ language })}
                />
              ))}
            </Section>
          </div>
        );

      case 'excluded-routes': {
        const savedRoutes = settings.excludedRoutes
          .split(/\r?\n/)
          .map((r) => r.trim())
          .filter(Boolean);
        return (
          <div className="space-y-5">
            <InfoCard>
              {lang === 'en'
                ? 'Enter CIDR ranges, e.g. 192.168.0.0/16. Saved routes are included in Xray backups and routing configs.'
                : 'Укажите CIDR-диапазоны, например 192.168.0.0/16. Диапазоны сохраняются в профиле и переносятся через резервную копию.'}
            </InfoCard>
            <textarea
              value={cidrInput}
              onChange={(e) => setCidrInput(e.target.value)}
              rows={3}
              placeholder={'192.168.0.0/16\n10.0.0.0/8'}
              className="w-full rounded-[18px] border border-[var(--gb-border-strong)] bg-[var(--gb-surface)] p-3.5 text-sm font-mono-tabular focus:outline-none focus:border-[var(--gb-primary)]"
            />
            <button
              type="button"
              onClick={handleAddCidrs}
              className="rounded-xl bg-[var(--gb-primary)] text-[var(--gb-on-primary)] px-5 py-2.5 text-sm font-semibold cursor-pointer"
            >
              {lang === 'en' ? 'Add routes' : 'Добавить маршруты'}
            </button>
            <Section title={lang === 'en' ? 'SAVED RANGES' : 'СОХРАНЁННЫЕ ДИАПАЗОНЫ'}>
              {savedRoutes.length === 0 ? (
                <InfoCard>
                  {lang === 'en' ? 'No excluded routes saved.' : 'Сохранённых диапазонов нет.'}
                </InfoCard>
              ) : (
                savedRoutes.map((r) => (
                  <div
                    key={r}
                    className="flex items-center justify-between rounded-[16px] border border-[var(--gb-border)] bg-[var(--gb-surface)] px-4 py-2.5"
                  >
                    <span className="text-xs font-mono-tabular">{r}</span>
                    <button
                      type="button"
                      onClick={() => handleRemoveCidr(r)}
                      className="text-sm text-[var(--gb-error)] px-2 cursor-pointer"
                      aria-label={`Remove ${r}`}
                    >
                      −
                    </button>
                  </div>
                ))
              )}
            </Section>
          </div>
        );
      }
    }
  };

  const navItems: Array<{ id: SettingsRoute; label: string }> = [
    { id: 'overview', label: lang === 'en' ? 'All settings' : 'Все разделы' },
    { id: 'appearance', label: t.settingsAppearance },
    { id: 'connection', label: t.settingsConnection },
    { id: 'tunnel', label: t.settingsTunnel },
    { id: 'proxy', label: t.settingsProxyApps },
    { id: 'backup', label: t.settingsBackup },
    { id: 'logs', label: t.settingsLogs },
    { id: 'schemes', label: t.settingsUrlSchemes },
    { id: 'support', label: t.settingsSupport },
    { id: 'advanced', label: t.settingsAdvanced },
    { id: 'about', label: t.settingsAbout },
  ];

  return (
    <div className="min-h-screen goblin-canvas flex flex-col">
      {/* Top Bar */}
      <header className="sticky top-0 z-30 flex items-center justify-between gap-4 px-4 sm:px-8 h-16 border-b border-[var(--gb-border)] bg-[var(--gb-bg)]/90 backdrop-blur-md">
        <button
          type="button"
          onClick={() => {
            if (route !== 'overview') {
              if (route === 'icons' || route === 'language') setRoute('appearance');
              else if (route === 'excluded-routes') setRoute('tunnel');
              else setRoute('overview');
            } else {
              onBackHome();
            }
          }}
          className="inline-flex items-center gap-1.5 text-sm font-medium text-[var(--gb-primary)] hover:opacity-85 cursor-pointer whitespace-nowrap shrink-0"
        >
          <ChevronLeft className="h-5 w-5" />
          <span>{route === 'overview' ? 'Goblin VPN' : t.settingsTitle}</span>
        </button>
        <h1 className="text-base font-semibold truncate">{routeTitle(route)}</h1>
        <button
          type="button"
          onClick={onBackHome}
          className="text-sm font-medium text-[var(--gb-text-muted)] hover:text-[var(--gb-text)] cursor-pointer whitespace-nowrap shrink-0"
        >
          {t.done}
        </button>
      </header>

      <div className="flex-1 w-full max-w-5xl mx-auto px-4 sm:px-8 py-6 grid grid-cols-1 lg:grid-cols-[220px_1fr] gap-8 items-start">
        {/* Desktop Sidebar */}
        <aside className="hidden lg:flex flex-col gap-1 sticky top-24">
          {navItems.map((item) => {
            const active = route === item.id;
            return (
              <button
                key={item.id}
                type="button"
                onClick={() => setRoute(item.id)}
                className="w-full text-left px-3.5 py-2 rounded-xl text-sm font-medium transition-colors cursor-pointer whitespace-nowrap truncate"
                style={{
                  backgroundColor: active ? 'var(--gb-surface-variant)' : 'transparent',
                  color: active ? 'var(--gb-primary)' : 'var(--gb-text-muted)',
                }}
              >
                {item.label}
              </button>
            );
          })}
        </aside>

        {/* Active Settings Content */}
        <main className="w-full max-w-2xl pb-12">{renderContent()}</main>
      </div>

      {/* Reset Settings Dialog */}
      <Modal
        open={showResetDialog}
        onClose={() => setShowResetDialog(false)}
        title={lang === 'en' ? 'Reset settings?' : 'Сбросить настройки?'}
        maxWidthClass="max-w-sm"
        footer={
          <>
            <button
              type="button"
              onClick={() => setShowResetDialog(false)}
              className="px-4 py-2 text-sm text-[var(--gb-text-muted)] cursor-pointer"
            >
              {t.cancel}
            </button>
            <button
              type="button"
              onClick={() => {
                onResetSettings();
                setAppLockEnabled(false);
                onPinStateChanged(false);
                setShowResetDialog(false);
              }}
              className="px-4 py-2 text-sm font-semibold rounded-xl cursor-pointer"
              style={{
                backgroundColor: 'var(--gb-danger-bg)',
                color: 'var(--gb-danger-text)',
              }}
            >
              {t.reset}
            </button>
          </>
        }
      >
        <p className="text-sm text-[var(--gb-text-muted)]">
          {lang === 'en'
            ? 'All settings will be restored to default values. VPN profiles will not be deleted.'
            : 'Все параметры настроек будут возвращены к значениям по умолчанию. Профили VPN не будут удалены.'}
        </p>
      </Modal>

      {/* Create PIN Dialog */}
      <Modal
        open={showCreatePin}
        onClose={() => setShowCreatePin(false)}
        title={t.appLockCreateTitle}
        maxWidthClass="max-w-sm"
        footer={
          <>
            <button
              type="button"
              onClick={() => setShowCreatePin(false)}
              className="px-4 py-2 text-sm text-[var(--gb-text-muted)] cursor-pointer"
            >
              {t.cancel}
            </button>
            <button
              type="button"
              onClick={() => void handleCreatePin()}
              className="px-4 py-2 text-sm font-semibold rounded-xl bg-[var(--gb-primary)] text-[var(--gb-on-primary)] cursor-pointer"
            >
              {t.appLockEnable}
            </button>
          </>
        }
      >
        <div className="space-y-3">
          <p className="text-xs text-[var(--gb-text-muted)]">{t.appLockCreateHelp}</p>
          <input
            type="password"
            inputMode="numeric"
            value={newPin}
            onChange={(e) => {
              setNewPin(e.target.value.replace(/\D/g, '').slice(0, 6));
              setPinError(false);
            }}
            placeholder={t.appLockPin}
            className="w-full rounded-xl border border-[var(--gb-border-strong)] bg-[var(--gb-bg)] px-3 py-2 text-sm font-mono-tabular tracking-[0.25em] focus:outline-none focus:border-[var(--gb-primary)]"
          />
          <input
            type="password"
            inputMode="numeric"
            value={confirmPin}
            onChange={(e) => {
              setConfirmPin(e.target.value.replace(/\D/g, '').slice(0, 6));
              setPinError(false);
            }}
            placeholder={t.appLockConfirmPin}
            className="w-full rounded-xl border border-[var(--gb-border-strong)] bg-[var(--gb-bg)] px-3 py-2 text-sm font-mono-tabular tracking-[0.25em] focus:outline-none focus:border-[var(--gb-primary)]"
          />
          {pinError && <p className="text-xs text-[var(--gb-error)]">{t.appLockPinMismatch}</p>}
        </div>
      </Modal>

      {/* Disable PIN Dialog */}
      <Modal
        open={showDisablePin}
        onClose={() => setShowDisablePin(false)}
        title={t.appLockDisableTitle}
        maxWidthClass="max-w-sm"
        footer={
          <>
            <button
              type="button"
              onClick={() => setShowDisablePin(false)}
              className="px-4 py-2 text-sm text-[var(--gb-text-muted)] cursor-pointer"
            >
              {t.cancel}
            </button>
            <button
              type="button"
              onClick={() => void handleDisablePin()}
              className="px-4 py-2 text-sm font-semibold rounded-xl bg-[var(--gb-primary)] text-[var(--gb-on-primary)] cursor-pointer"
            >
              {t.appLockDisable}
            </button>
          </>
        }
      >
        <div className="space-y-2">
          <input
            type="password"
            inputMode="numeric"
            value={currentPin}
            onChange={(e) => {
              setCurrentPin(e.target.value.replace(/\D/g, '').slice(0, 6));
              setPinError(false);
            }}
            placeholder={t.appLockPin}
            className="w-full rounded-xl border border-[var(--gb-border-strong)] bg-[var(--gb-bg)] px-3 py-2 text-sm font-mono-tabular tracking-[0.25em] focus:outline-none focus:border-[var(--gb-primary)]"
          />
          {pinError && <p className="text-xs text-[var(--gb-error)]">{t.appLockInvalidPin}</p>}
        </div>
      </Modal>

      {/* Subtle footer helper */}
      <div className="hidden">
        <ShieldCheck />
        <RefreshCw />
      </div>
    </div>
  );
};
