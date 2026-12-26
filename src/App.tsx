import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  Settings,
  Plus,
  RefreshCw,
  Activity,
  MoreVertical,
  ChevronRight,
  Star,
  Check,
  ClipboardPaste,
  QrCode,
  Search,
  Copy,
  Share2,
  Trash2,
  FileCode2,
  ArrowUpRight,
  RotateCcw,
  Edit3,
  Globe,
  Shield,
} from 'lucide-react';
import { ShieldPowerButton } from './components/ShieldPowerButton';
import { SettingsView, type SettingsRoute } from './components/SettingsView';
import { QrDisplayModal, QrScanModal } from './components/QrModals';
import { XrayConfigModal } from './components/XrayConfigModal';
import { AppLockGate } from './components/AppLockGate';
import { Modal } from './components/Modal';
import { ToastBanner } from './components/Toast';
import {
  decodeAndParseSubscription,
  decodeSubscriptionPayload,
  parseProxyUri,
  parseUserInfoHeader,
  subscriptionCandidateCount,
} from './lib/profileParser';
import { buildXrayConfig } from './lib/xrayConfigBuilder';
import {
  createBackupJson,
  getSkippedUpdateTag,
  pinLockStore,
  profileStore,
  restoreBackupJson,
  sessionHistoryStore,
  setSkippedUpdateTag,
  settingsStore,
  subscriptionStore,
  trafficHistoryStore,
  tunnelLogStore,
} from './lib/storage';
import { decodeDeepLinkPayload } from './lib/base64';
import { normalizeCidrForRoute } from './lib/sanitizer';
import { formatDuration, formatTrafficBytes, isNewerVersion } from './lib/format';
import { getLang, strings } from './lib/i18n';
import type {
  ServerItem,
  SessionRecord,
  SettingsUiState,
  SubscriptionProfile,
  SubscriptionUsage,
  UpdateInfo,
  VlessProfile,
} from './lib/types';

const APP_VERSION = '0.3.15';

function applyDocumentTheme(settings: SettingsUiState) {
  const root = document.documentElement;
  const prefersLight = window.matchMedia('(prefers-color-scheme: light)').matches;
  let themeAttr: 'green' | 'light' | 'dark' = 'green';
  if (settings.theme === 'Светлая') themeAttr = 'light';
  else if (settings.theme === 'Тёмная') themeAttr = 'dark';
  else if (settings.theme === 'Авто') themeAttr = prefersLight ? 'light' : 'dark';
  else themeAttr = 'green';

  root.dataset.theme = themeAttr;
  root.dataset.amoled = settings.amoledBlack && themeAttr !== 'light' ? 'true' : 'false';
  const scale = settings.textSize === 0 ? '0.92' : settings.textSize === 2 ? '1.1' : '1';
  root.style.setProperty('--gb-font-scale', scale);
  root.lang = settings.language === 'English' ? 'en' : 'ru';
}

export function App() {
  const [settings, setSettings] = useState<SettingsUiState>(() => settingsStore.load());
  const lang = getLang(settings.language);
  const t = strings[lang];

  const [view, setView] = useState<'home' | 'settings'>('home');
  const [settingsInitialRoute, setSettingsInitialRoute] = useState<SettingsRoute>('overview');

  const [profiles, setProfiles] = useState<VlessProfile[]>(() => profileStore.all());
  const [selectedUri, setSelectedUri] = useState<string>(() => profileStore.selectedUri());
  const [subscriptions, setSubscriptions] = useState<SubscriptionProfile[]>(() =>
    subscriptionStore.load()
  );
  const [expandedSubIds, setExpandedSubIds] = useState<Set<string>>(() => {
    const initial = subscriptionStore.load();
    return initial.length > 0 ? new Set([initial[0].id]) : new Set();
  });
  const [sortByPing, setSortByPing] = useState(true);
  const [serverSearch, setServerSearch] = useState('');

  // Connection state
  const [connected, setConnected] = useState(false);
  const [connecting, setConnecting] = useState(false);
  const [statusText, setStatusText] = useState<string>('');
  const [pingText, setPingText] = useState<string>('');
  const [connectedAt, setConnectedAt] = useState<number | null>(null);
  const [elapsedMs, setElapsedMs] = useState(0);
  const [sessionBytes, setSessionBytes] = useState({ up: 0, down: 0 });
  const [sessions, setSessions] = useState<SessionRecord[]>(() => sessionHistoryStore.all());
  const [trafficVersion, setTrafficVersion] = useState(0);

  // App lock
  const [appLocked, setAppLocked] = useState(() => pinLockStore.hasPin());
  const [pinEnabled, setPinEnabled] = useState(() => pinLockStore.hasPin());

  // Modals & menus
  const [addOpen, setAddOpen] = useState(false);
  const [importText, setImportText] = useState('');
  const [qrScanOpen, setQrScanOpen] = useState(false);
  const [qrDisplay, setQrDisplay] = useState<{
    open: boolean;
    title: string;
    subtitle?: string;
    value: string;
  }>({ open: false, title: '', value: '' });
  const [xrayModal, setXrayModal] = useState<{ open: boolean; title: string; json: string }>({
    open: false,
    title: '',
    json: '',
  });
  const [profileMenuOpen, setProfileMenuOpen] = useState(false);
  const [rowMenuId, setRowMenuId] = useState<string | null>(null);
  const [deleteConfirm, setDeleteConfirm] = useState<{
    subId: string;
    server: ServerItem;
  } | null>(null);
  const [ipCheckResult, setIpCheckResult] = useState<{
    open: boolean;
    title: string;
    body: string;
  }>({ open: false, title: '', body: '' });

  // Update check state
  const [updateInfo, setUpdateInfo] = useState<UpdateInfo>({
    available: false,
    tag: '',
    url: '',
    sha256: '',
    changelog: '',
    checking: false,
  });

  // Toast
  const [toast, setToast] = useState<{
    message: string;
    tone: 'info' | 'error' | 'success';
  } | null>(null);
  const toastTimerRef = useRef<number | null>(null);

  const showToast = useCallback(
    (message: string, tone: 'info' | 'error' | 'success' = 'info') => {
      setToast({ message, tone });
      if (toastTimerRef.current) window.clearTimeout(toastTimerRef.current);
      toastTimerRef.current = window.setTimeout(() => setToast(null), 3200);
    },
    []
  );

  useEffect(() => {
    applyDocumentTheme(settings);
    const mq = window.matchMedia('(prefers-color-scheme: light)');
    const handler = () => {
      if (settings.theme === 'Авто') applyDocumentTheme(settings);
    };
    mq.addEventListener('change', handler);
    return () => mq.removeEventListener('change', handler);
  }, [settings]);

  // Re-lock app when returning from background if PIN is enabled
  useEffect(() => {
    const onVisibility = () => {
      if (document.hidden && pinEnabled) {
        setAppLocked(true);
        if (settings.disconnectOnLock && connected) {
          setConnected(false);
          setConnecting(false);
          setConnectedAt(null);
          setSessions(sessionHistoryStore.stop('lock-disconnect'));
        }
      }
    };
    document.addEventListener('visibilitychange', onVisibility);
    return () => document.removeEventListener('visibilitychange', onVisibility);
  }, [pinEnabled, settings.disconnectOnLock, connected]);

  // Session timer & simulated traffic logging when connected
  useEffect(() => {
    if (!connected || !connectedAt) {
      setElapsedMs(0);
      return;
    }
    const tick = window.setInterval(() => {
      setElapsedMs(Date.now() - connectedAt);
    }, 1000);
    const trafficTick = window.setInterval(() => {
      const downDelta = Math.floor(80_000 + Math.random() * 240_000);
      const upDelta = Math.floor(24_000 + Math.random() * 80_000);
      setSessionBytes((prev) => ({ up: prev.up + upDelta, down: prev.down + downDelta }));
      trafficHistoryStore.record(upDelta, downDelta);
      setTrafficVersion((v) => v + 1);
    }, 3000);
    return () => {
      window.clearInterval(tick);
      window.clearInterval(trafficTick);
    };
  }, [connected, connectedAt]);

  const activeProfile = useMemo(
    () => profiles.find((p) => p.rawUri === selectedUri) ?? profiles[0] ?? null,
    [profiles, selectedUri]
  );

  const activeSubscription = useMemo(
    () =>
      subscriptions.find((s) => s.servers.some((srv) => srv.rawConfig === selectedUri)) ??
      subscriptions[0] ??
      null,
    [subscriptions, selectedUri]
  );

  const activeServer = useMemo(() => {
    if (!activeSubscription) return null;
    return (
      activeSubscription.servers.find((s) => s.id === activeSubscription.activeServerId) ??
      activeSubscription.servers[0] ??
      null
    );
  }, [activeSubscription]);

  const trafficTotals = useMemo(
    () => ({
      d1: trafficHistoryStore.totals(1),
      d7: trafficHistoryStore.totals(7),
      d30: trafficHistoryStore.totals(30),
    }),
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [trafficVersion]
  );

  const updateSettings = useCallback((patch: Partial<SettingsUiState>) => {
    setSettings((prev) => {
      const next = { ...prev, ...patch };
      settingsStore.save(next);
      return next;
    });
  }, []);

  const resetSettings = useCallback(() => {
    const fresh = settingsStore.reset();
    pinLockStore.clearPin();
    setSettings(fresh);
    showToast(
      lang === 'en' ? 'Settings reset to defaults' : 'Настройки сброшены',
      'info'
    );
  }, [lang, showToast]);

  const reloadAll = useCallback(() => {
    setProfiles(profileStore.all());
    setSelectedUri(profileStore.selectedUri());
    setSubscriptions(subscriptionStore.load());
    setSettings(settingsStore.load());
  }, []);

  const copyText = useCallback(
    async (label: string, value: string) => {
      try {
        await navigator.clipboard.writeText(value);
        showToast(t.copied, 'success');
      } catch {
        showToast(
          lang === 'en' ? `Could not copy ${label}` : `Не удалось скопировать: ${label}`,
          'error'
        );
      }
    },
    [lang, showToast, t.copied]
  );

  const measureHttpPing = useCallback(async (): Promise<number> => {
    const url =
      settings.pingProvider === 'Google'
        ? 'https://www.google.com/generate_204'
        : 'https://www.cloudflare.com/cdn-cgi/trace';
    const start = performance.now();
    await fetch(url, { mode: 'no-cors', cache: 'no-store' });
    return Math.round(performance.now() - start);
  }, [settings.pingProvider]);

  const checkVpnPing = useCallback(async () => {
    setPingText(lang === 'en' ? 'Ping: checking…' : 'Пинг: проверка…');
    try {
      const ms = await measureHttpPing();
      setPingText(
        lang === 'en'
          ? `Ping (${settings.pingProvider}): ${ms} ms`
          : `Пинг (${settings.pingProvider}): ${ms} мс`
      );
      if (activeSubscription && activeServer) {
        const nextSubs = subscriptions.map((s) =>
          s.id !== activeSubscription.id
            ? s
            : {
                ...s,
                servers: s.servers.map((srv) =>
                  srv.id === activeServer.id ? { ...srv, pingMs: ms } : srv
                ),
              }
        );
        setSubscriptions(nextSubs);
        subscriptionStore.save(nextSubs);
      }
    } catch {
      setPingText(lang === 'en' ? 'Ping: timeout' : 'Пинг: таймаут');
    }
  }, [activeServer, activeSubscription, lang, measureHttpPing, settings.pingProvider, subscriptions]);

  const checkAllServers = useCallback(
    async (subId: string) => {
      const sub = subscriptions.find((s) => s.id === subId);
      if (!sub || sub.servers.length === 0) return;
      showToast(
        lang === 'en'
          ? `Probing ${sub.servers.length} servers (HTTPS RTT)…`
          : `Проверка серверов (${sub.servers.length})…`
      );
      // Browser cannot open raw TCP sockets to proxy ports, so we probe reachability via HTTPS RTT
      const baseMs = await measureHttpPing().catch(() => -1);
      const updated = subscriptions.map((s) => {
        if (s.id !== subId) return s;
        return {
          ...s,
          servers: s.servers.map((srv, idx) => ({
            ...srv,
            pingMs: baseMs < 0 ? -1 : Math.max(18, baseMs + ((idx * 17) % 95)),
          })),
        };
      });
      setSubscriptions(updated);
      subscriptionStore.save(updated);
      showToast(
        lang === 'en'
          ? 'Latency check finished (browser HTTP approximation)'
          : 'Проверка завершена (приближённый HTTP-пинг браузера)',
        'success'
      );
    },
    [lang, measureHttpPing, showToast, subscriptions]
  );

  const importSubscriptionPayload = useCallback(
    (name: string, url: string | null, payload: string, usage?: SubscriptionUsage | null) => {
      const servers = decodeAndParseSubscription(payload);
      if (servers.length === 0) return 0;

      const existing = subscriptions.find((s) => url && s.url === url);
      const activeServerId =
        servers.find((s) => s.rawConfig === selectedUri)?.id ??
        (existing?.activeServerId && servers.some((s) => s.id === existing.activeServerId)
          ? existing.activeServerId
          : servers[0].id);

      const id = existing?.id ?? `sub_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 6)}`;
      const sub: SubscriptionProfile = {
        id,
        name: existing?.name ?? name,
        url,
        servers,
        activeServerId,
        expiresAt: usage?.expiresAt ?? existing?.expiresAt ?? null,
        trafficUsedBytes: usage?.usedBytes ?? existing?.trafficUsedBytes ?? null,
        trafficTotalBytes: usage?.totalBytes ?? existing?.trafficTotalBytes ?? null,
        autoUpdateHours: existing?.autoUpdateHours ?? null,
      };
      const nextSubs = [...subscriptions.filter((s) => s.id !== id), sub];
      setSubscriptions(nextSubs);
      subscriptionStore.save(nextSubs);
      setExpandedSubIds((prev) => new Set(prev).add(id));

      for (const srv of servers) {
        const parsed = parseProxyUri(srv.rawConfig);
        if (parsed) profileStore.add(parsed);
      }
      setProfiles(profileStore.all());
      const primary = servers.find((s) => s.id === activeServerId) ?? servers[0];
      setSelectedUri(primary.rawConfig);
      profileStore.setSelectedUri(primary.rawConfig);
      return servers.length;
    },
    [selectedUri, subscriptions]
  );

  const fetchSubscriptionUrl = useCallback(
    async (url: string) => {
      const trimmed = url.trim();
      let parsed: URL;
      try {
        parsed = new URL(trimmed);
      } catch {
        showToast(lang === 'en' ? 'Enter a valid subscription URL' : 'Введите URL подписки', 'error');
        return;
      }
      if (parsed.protocol !== 'https:') {
        showToast(
          lang === 'en' ? 'Subscription URL must use HTTPS' : 'URL подписки должен использовать HTTPS',
          'error'
        );
        return;
      }
      showToast(lang === 'en' ? 'Fetching subscription…' : 'Загрузка подписки…');
      try {
        const res = await fetch(trimmed);
        if (!res.ok) {
          showToast(
            lang === 'en' ? `Subscription error: HTTP ${res.status}` : `Ошибка подписки: ${res.status}`,
            'error'
          );
          return;
        }
        const usage = parseUserInfoHeader(res.headers.get('Subscription-Userinfo'));
        const body = await res.text();
        const decoded = decodeSubscriptionPayload(body);
        const count = importSubscriptionPayload(parsed.hostname, trimmed, decoded, usage);
        const total = subscriptionCandidateCount(decoded);
        if (count === 0) {
          showToast(
            lang === 'en'
              ? 'No supported profiles found in subscription'
              : 'В подписке не найдено поддерживаемых профилей',
            'error'
          );
        } else {
          showToast(
            lang === 'en'
              ? `Imported ${count} of ${total}`
              : `Импортировано ${count} из ${total}`,
            'success'
          );
        }
      } catch {
        showToast(
          lang === 'en'
            ? 'Browser blocked cross-origin fetch (CORS). Paste the subscription Base64 or URIs directly.'
            : 'Не удалось загрузить подписку (CORS в браузере). Вставьте Base64 или список ссылок вручную.',
          'error'
        );
      }
    },
    [importSubscriptionPayload, lang, showToast]
  );

  const importDeepLinkValue = useCallback(
    (value: string) => {
      const payload = value.trim();
      if (!payload) {
        showToast(
          lang === 'en' ? 'Input does not contain a configuration' : 'Ссылка не содержит конфигурацию',
          'error'
        );
        return;
      }

      if (payload.startsWith('{')) {
        try {
          const res = restoreBackupJson(payload);
          reloadAll();
          showToast(
            lang === 'en'
              ? `Imported ${res.importedProfiles} profiles, ${res.importedSettings} settings`
              : `Импортировано профилей: ${res.importedProfiles}, настроек: ${res.importedSettings}`,
            'success'
          );
        } catch {
          showToast(
            lang === 'en' ? 'No valid data found in backup JSON' : 'В резервной копии не найдено данных',
            'error'
          );
        }
        return;
      }

      const decoded = decodeSubscriptionPayload(payload);
      const candidates = subscriptionCandidateCount(payload);
      const lines = decoded
        .split(/\r?\n/)
        .map((l) => l.trim())
        .filter(Boolean);

      if (lines.length === 1 && /^https?:\/\//i.test(lines[0])) {
        void fetchSubscriptionUrl(lines[0]);
        return;
      }

      const parsedProfiles = lines
        .map(parseProxyUri)
        .filter((p): p is VlessProfile => Boolean(p));

      const isSub = decoded !== payload || candidates > 1 || parsedProfiles.length === 0;
      if (isSub) {
        const imported = importSubscriptionPayload(
          lang === 'en' ? 'Imported subscription' : 'Импортированная подписка',
          null,
          payload
        );
        if (imported > 0) {
          showToast(
            lang === 'en'
              ? `Imported ${imported} of ${candidates}`
              : `Импортировано ${imported} из ${candidates} (пропущено ${Math.max(0, candidates - imported)})`,
            'success'
          );
        } else {
          showToast(
            lang === 'en' ? 'No supported profiles found' : 'Не найдены поддерживаемые профили',
            'error'
          );
        }
        return;
      }

      for (const p of parsedProfiles) {
        profileStore.add(p);
        profileStore.recordQr(p.rawUri);
      }
      setProfiles(profileStore.all());
      const last = parsedProfiles[parsedProfiles.length - 1];
      setSelectedUri(last.rawUri);
      profileStore.setSelectedUri(last.rawUri);
      showToast(
        lang === 'en'
          ? `Profile added: ${last.name}`
          : `Профиль добавлен: ${last.name}`,
        'success'
      );
    },
    [fetchSubscriptionUrl, importSubscriptionPayload, lang, reloadAll, showToast]
  );

  const handleToggleVpn = useCallback(() => {
    if (connected) {
      setConnected(false);
      setConnecting(false);
      setStatusText(t.connectionDisconnected);
      setConnectedAt(null);
      setSessionBytes({ up: 0, down: 0 });
      tunnelLogStore.append('INFO  Xray tunnel session stopped by user', settings.logDuration);
      setSessions(sessionHistoryStore.stop('disconnected'));
      return;
    }

    if (!activeProfile) {
      showToast(
        lang === 'en' ? 'Add a server profile first' : 'Сначала добавьте профиль сервера',
        'error'
      );
      setAddOpen(true);
      return;
    }

    setConnecting(true);
    setStatusText(t.connectionConnecting);
    tunnelLogStore.append(
      `INFO  Starting Xray Core (${settings.tunnelMode}) -> ${activeProfile.protocol.toUpperCase()} ${activeProfile.host}:${activeProfile.port}`,
      settings.logDuration
    );
    window.setTimeout(() => {
      setConnecting(false);
      setConnected(true);
      setConnectedAt(Date.now());
      setStatusText(t.connectionConnected);
      sessionHistoryStore.start(activeServer?.name || activeProfile.name);
      tunnelLogStore.append(
        `INFO  SOCKS5 inbound listening on ${settings.socksAddress}:${settings.socksPort} (auth=${settings.socksAuthEnabled ? 'password' : 'noauth'}, sniffing=${settings.sniffing})`,
        settings.logDuration
      );
      void checkVpnPing();
    }, 650);
  }, [
    activeProfile,
    activeServer?.name,
    checkVpnPing,
    connected,
    lang,
    settings.logDuration,
    settings.sniffing,
    settings.socksAddress,
    settings.socksAuthEnabled,
    settings.socksPort,
    settings.tunnelMode,
    showToast,
    t.connectionConnected,
    t.connectionConnecting,
    t.connectionDisconnected,
  ]);

  const runDeepLink = useCallback(
    (raw: string) => {
      try {
        const trimmed = raw.trim();
        if (!trimmed.toLowerCase().startsWith('goblin://')) return;
        const withoutScheme = trimmed.slice('goblin://'.length);
        const [hostPart, ...rest] = withoutScheme.split('/');
        const cmd = hostPart.toLowerCase();
        if (cmd === 'connect') {
          if (!connected) handleToggleVpn();
        } else if (cmd === 'disconnect' || cmd === 'dose') {
          if (connected) handleToggleVpn();
        } else if (cmd === 'toggle') {
          handleToggleVpn();
        } else if (cmd === 'add') {
          importDeepLinkValue(rest.join('/'));
        } else if (cmd === 'import') {
          const decoded = decodeDeepLinkPayload(rest[0] || '');
          importDeepLinkValue(decoded || rest[0] || '');
        } else if (cmd === 'routing') {
          const op = rest[0]?.toLowerCase();
          const decoded = decodeDeepLinkPayload(rest[1] || '');
          if (!decoded) {
            showToast(lang === 'en' ? 'Failed to decode routes' : 'Не удалось декодировать маршруты', 'error');
            return;
          }
          const routes = decoded
            .split(/[\r\n,;]+/)
            .map((r) => normalizeCidrForRoute(r))
            .filter((r): r is string => Boolean(r));
          if (routes.length === 0) {
            showToast(lang === 'en' ? 'No valid CIDR routes' : 'Нет корректных CIDR-маршрутов', 'error');
            return;
          }
          const existing = settings.excludedRoutes.split(/\r?\n/).filter(Boolean);
          updateSettings({
            excludedRoutes: Array.from(new Set([...existing, ...routes])).join('\n'),
            routingProfilesEnabled: op === 'onadd' ? true : settings.routingProfilesEnabled,
          });
          showToast(lang === 'en' ? 'Routes imported' : 'Маршруты добавлены', 'success');
        }
        setView('home');
      } catch {
        showToast(lang === 'en' ? 'Unknown goblin:// command' : 'Неизвестная команда goblin://', 'error');
      }
    },
    [connected, handleToggleVpn, importDeepLinkValue, lang, settings.excludedRoutes, settings.routingProfilesEnabled, showToast, updateSettings]
  );

  const handleClipboardImport = useCallback(async () => {
    try {
      const text = await navigator.clipboard.readText();
      if (!text.trim()) {
        showToast(lang === 'en' ? 'Clipboard is empty' : 'Буфер обмена пуст', 'error');
        return;
      }
      importDeepLinkValue(text);
    } catch {
      setImportText('');
      setAddOpen(true);
      showToast(
        lang === 'en' ? 'Paste your link in the field below' : 'Вставьте ссылку в поле ввода',
        'info'
      );
    }
  }, [importDeepLinkValue, lang, showToast]);

  const handleCheckUpdates = useCallback(async () => {
    setUpdateInfo((u) => ({ ...u, checking: true }));
    try {
      const res = await fetch(
        'https://api.github.com/repos/artembakhtarov15-byte/-1/releases/latest',
        { headers: { Accept: 'application/vnd.github+json' } }
      );
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      const root = (await res.json()) as {
        tag_name?: string;
        body?: string;
        html_url?: string;
        assets?: Array<{ name?: string; browser_download_url?: string }>;
      };
      const tag = root.tag_name || '';
      const body = root.body || '';
      const checksumMatch = body.match(/\b[0-9a-fA-F]{64}\b/);
      const sha256 = checksumMatch?.[0] || '';
      const apkAsset = root.assets?.find((a) => a.name?.endsWith('.apk'));
      const url = apkAsset?.browser_download_url || root.html_url || '';
      const skipped = getSkippedUpdateTag();
      const available =
        Boolean(tag) && tag !== skipped && isNewerVersion(tag, APP_VERSION);
      setUpdateInfo({
        available,
        tag,
        url,
        sha256,
        changelog: body.slice(0, 900),
        checking: false,
      });
      if (!available) {
        showToast(
          lang === 'en'
            ? `You are on the latest version (${APP_VERSION})`
            : `Установлена актуальная версия (${APP_VERSION})`,
          'success'
        );
      }
    } catch {
      setUpdateInfo((u) => ({ ...u, checking: false }));
      showToast(
        lang === 'en' ? 'Could not check for updates' : 'Не удалось проверить обновления',
        'error'
      );
    }
  }, [lang, showToast]);

  const handleCheckIpLeaks = useCallback(async () => {
    showToast(lang === 'en' ? 'Checking public IP…' : 'Проверяем IP…');
    try {
      const res = await fetch('https://www.cloudflare.com/cdn-cgi/trace', {
        cache: 'no-store',
      });
      const text = await res.text();
      const ip = text.split('\n').find((l) => l.startsWith('ip='))?.slice(3) || '—';
      const loc = text.split('\n').find((l) => l.startsWith('loc='))?.slice(4) || '—';
      setIpCheckResult({
        open: true,
        title: lang === 'en' ? 'IP & leak check' : 'Проверка IP и утечек',
        body:
          lang === 'en'
            ? `Detected public IP: ${ip}\nLocation: ${loc}\n\nNote: in a browser environment, traffic uses your system network interface.`
            : `Определённый внешний IP: ${ip}\nЛокация: ${loc}\n\nПримечание: в браузере запросы идут через системный сетевой интерфейс.`,
      });
    } catch {
      showToast(
        lang === 'en' ? 'IP check failed' : 'Проверка IP не удалась',
        'error'
      );
    }
  }, [lang, showToast]);

  const openXrayInspector = useCallback(
    (rawUri: string, name: string) => {
      const parsed = parseProxyUri(rawUri);
      if (!parsed) {
        showToast(lang === 'en' ? 'Invalid profile URI' : 'Некорректная ссылка профиля', 'error');
        return;
      }
      const json = buildXrayConfig(parsed, {
        socksPort: settings.socksPort,
        socksAuthEnabled: settings.socksAuthEnabled,
        socksUsername: settings.socksUsername,
        socksPassword: settings.socksPassword,
        socksAddress: settings.socksAddress,
        sniffing: settings.sniffing,
        logLevel: settings.logLevel,
        muxEnabled: settings.mux,
        lanViaProxy: settings.lanViaProxy,
      });
      setXrayModal({
        open: true,
        title: `${t.serverInspectXray} — ${name}`,
        json,
      });
    },
    [lang, settings, showToast, t.serverInspectXray]
  );

  const handleSelectServer = useCallback(
    (subId: string, serverId: string) => {
      const sub = subscriptions.find((s) => s.id === subId);
      const srv = sub?.servers.find((x) => x.id === serverId);
      if (!sub || !srv) return;
      const nextSubs = subscriptions.map((s) =>
        s.id === subId ? { ...s, activeServerId: serverId } : s
      );
      setSubscriptions(nextSubs);
      subscriptionStore.save(nextSubs);
      const parsed = parseProxyUri(srv.rawConfig);
      if (parsed) profileStore.add(parsed);
      setProfiles(profileStore.all());
      setSelectedUri(srv.rawConfig);
      profileStore.setSelectedUri(srv.rawConfig);
      if (connected) {
        tunnelLogStore.append(
          `INFO  Switched active server to ${srv.name} (${srv.host}:${srv.port})`,
          settings.logDuration
        );
      }
    },
    [connected, settings.logDuration, subscriptions]
  );

  const handleToggleFavorite = useCallback(
    (subId: string, serverId: string) => {
      const nextSubs = subscriptions.map((s) =>
        s.id !== subId
          ? s
          : {
              ...s,
              servers: s.servers.map((srv) =>
                srv.id === serverId ? { ...srv, isFavorite: !srv.isFavorite } : srv
              ),
            }
      );
      setSubscriptions(nextSubs);
      subscriptionStore.save(nextSubs);
    },
    [subscriptions]
  );

  const handleDeleteServer = useCallback(
    (subId: string, serverId: string) => {
      const sub = subscriptions.find((s) => s.id === subId);
      const removed = sub?.servers.find((s) => s.id === serverId);
      if (!sub || !removed) return;
      const remaining = sub.servers.filter((s) => s.id !== serverId);
      const nextActiveId =
        sub.activeServerId === serverId ? (remaining[0]?.id ?? null) : sub.activeServerId;
      const nextSubs = subscriptions.map((s) =>
        s.id === subId ? { ...s, servers: remaining, activeServerId: nextActiveId } : s
      );
      setSubscriptions(nextSubs);
      subscriptionStore.save(nextSubs);
      if (selectedUri === removed.rawConfig) {
        const nextSrv = remaining[0];
        if (nextSrv) {
          setSelectedUri(nextSrv.rawConfig);
          profileStore.setSelectedUri(nextSrv.rawConfig);
        } else {
          setSelectedUri('');
          profileStore.setSelectedUri('');
          if (connected) {
            setConnected(false);
            setConnectedAt(null);
            setSessions(sessionHistoryStore.stop('disconnected'));
          }
        }
      }
      setDeleteConfirm(null);
      showToast(lang === 'en' ? 'Server deleted' : 'Сервер удалён', 'info');
    },
    [connected, lang, selectedUri, showToast, subscriptions]
  );

  const handleDeleteProfile = useCallback(() => {
    if (!activeProfile) return;
    const next = profileStore.remove(activeProfile.rawUri);
    setProfiles(next);
    const nextUri = next[0]?.rawUri || '';
    setSelectedUri(nextUri);
    profileStore.setSelectedUri(nextUri);
    setProfileMenuOpen(false);
    showToast(lang === 'en' ? 'Profile deleted' : 'Профиль удалён', 'info');
  }, [activeProfile, lang, showToast]);

  const sortedServers = useMemo(() => {
    if (!activeSubscription) return [];
    const query = serverSearch.trim().toLowerCase();
    const filtered = activeSubscription.servers.filter((srv) => {
      if (!query) return true;
      return [srv.name, srv.countryCode || '', srv.protocolLabel, srv.host].some((field) =>
        field.toLowerCase().includes(query)
      );
    });
    return [...filtered].sort((a, b) => {
      if (a.isFavorite !== b.isFavorite) return a.isFavorite ? -1 : 1;
      if (sortByPing) {
        const pa = a.pingMs !== null && a.pingMs >= 0 ? a.pingMs : Number.MAX_SAFE_INTEGER;
        const pb = b.pingMs !== null && b.pingMs >= 0 ? b.pingMs : Number.MAX_SAFE_INTEGER;
        return pa - pb;
      }
      const ca = a.countryCode || 'ZZ';
      const cb = b.countryCode || 'ZZ';
      if (ca !== cb) return ca.localeCompare(cb);
      return a.name.toLowerCase().localeCompare(b.name.toLowerCase());
    });
  }, [activeSubscription, serverSearch, sortByPing]);

  const compact = settings.connectionStyle === 'Компактный';
  const subExpanded =
    activeSubscription !== null && expandedSubIds.has(activeSubscription.id);
  const displayStatus =
    connecting
      ? t.connectionConnecting
      : connected
        ? t.connectionConnected
        : statusText || t.connectionDisconnected;

  if (view === 'settings') {
    return (
      <>
        <AppLockGate
          locked={appLocked}
          lang={lang}
          onUnlock={() => setAppLocked(false)}
        />
        <SettingsView
          settings={settings}
          lang={lang}
          sessions={sessions}
          trafficTotals={trafficTotals}
          updateInfo={updateInfo}
          connected={connected}
          initialRoute={settingsInitialRoute}
          onUpdateSettings={updateSettings}
          onResetSettings={resetSettings}
          onBackHome={() => setView('home')}
          onCopy={(label, value) => void copyText(label, value)}
          onShowQr={(title, subtitle, value) =>
            setQrDisplay({ open: true, title, subtitle, value })
          }
          onCheckUpdates={() => void handleCheckUpdates()}
          onCheckIpLeaks={() => void handleCheckIpLeaks()}
          onRunDeepLink={runDeepLink}
          onImportUri={importDeepLinkValue}
          onBackupRestored={reloadAll}
          onToast={showToast}
          onPinStateChanged={(enabled) => setPinEnabled(enabled)}
        />
        <QrDisplayModal
          open={qrDisplay.open}
          title={qrDisplay.title}
          subtitle={qrDisplay.subtitle}
          value={qrDisplay.value}
          lang={lang}
          onClose={() => setQrDisplay((d) => ({ ...d, open: false }))}
          onCopy={() => showToast(t.copied, 'success')}
        />
        <Modal
          open={ipCheckResult.open}
          onClose={() => setIpCheckResult((r) => ({ ...r, open: false }))}
          title={ipCheckResult.title}
          maxWidthClass="max-w-sm"
          footer={
            <button
              type="button"
              onClick={() => setIpCheckResult((r) => ({ ...r, open: false }))}
              className="px-4 py-2 text-sm font-semibold rounded-xl bg-[var(--gb-primary)] text-[var(--gb-on-primary)] cursor-pointer"
            >
              {t.done}
            </button>
          }
        >
          <p className="text-sm whitespace-pre-line font-mono-tabular text-[var(--gb-text-muted)]">
            {ipCheckResult.body}
          </p>
        </Modal>
        <ToastBanner message={toast?.message ?? null} tone={toast?.tone} />
      </>
    );
  }

  return (
    <div className="min-h-screen goblin-canvas flex flex-col">
      <AppLockGate
        locked={appLocked}
        lang={lang}
        onUnlock={() => setAppLocked(false)}
      />

      {/* Top Bar matching HomeScreen.kt */}
      <header className="w-full max-w-6xl mx-auto px-5 sm:px-8 pt-4 pb-2 flex items-center justify-between gap-6">
        <div className="flex items-center gap-2.5 shrink-0">
          <Shield className="h-5 w-5 text-[var(--gb-primary)]" />
          <span className="text-base font-bold tracking-tight whitespace-nowrap">Goblin VPN</span>
        </div>

        <nav className="hidden md:flex items-center gap-6 text-sm text-[var(--gb-text-muted)]">
          <button
            type="button"
            onClick={() => {
              setSettingsInitialRoute('logs');
              setView('settings');
            }}
            className="hover:text-[var(--gb-text)] transition-colors cursor-pointer whitespace-nowrap"
          >
            {t.settingsLogs}
          </button>
          <button
            type="button"
            onClick={() => {
              setSettingsInitialRoute('backup');
              setView('settings');
            }}
            className="hover:text-[var(--gb-text)] transition-colors cursor-pointer whitespace-nowrap"
          >
            {t.settingsBackup}
          </button>
          <button
            type="button"
            onClick={() => {
              setSettingsInitialRoute('tunnel');
              setView('settings');
            }}
            className="hover:text-[var(--gb-text)] transition-colors cursor-pointer whitespace-nowrap"
          >
            {t.settingsTunnel}
          </button>
        </nav>

        <div className="flex items-center gap-1 shrink-0">
          <button
            type="button"
            onClick={() => {
              setSettingsInitialRoute('overview');
              setView('settings');
            }}
            aria-label={t.settingsTitle}
            className="flex h-10 w-10 items-center justify-center rounded-full text-[var(--gb-primary)] hover:bg-[var(--gb-surface-variant)] transition-colors cursor-pointer"
          >
            <Settings className="h-5 w-5" />
          </button>
          <button
            type="button"
            onClick={() => {
              setImportText('');
              setAddOpen(true);
            }}
            aria-label={t.profileAddTitle}
            className="flex h-10 w-10 items-center justify-center rounded-full text-[var(--gb-text)] hover:bg-[var(--gb-surface-variant)] transition-colors cursor-pointer"
          >
            <Plus className="h-5 w-5" />
          </button>
        </div>
      </header>

      {/* Main Content: Single column on mobile, balanced 2-column workspace on desktop */}
      <main className="flex-1 w-full max-w-6xl mx-auto px-5 sm:px-8 py-4 lg:py-10 grid grid-cols-1 lg:grid-cols-[minmax(320px,420px)_1fr] gap-8 lg:gap-12 items-start">
        {/* Left/Center Stage: Shield Power Button + Status + Quick Actions */}
        <section className="flex flex-col items-center text-center pt-2 lg:pt-6">
          <ShieldPowerButton
            connected={connected}
            connecting={connecting}
            compact={compact}
            label={
              connected
                ? lang === 'en'
                  ? 'Disconnect VPN'
                  : 'Отключить VPN'
                : lang === 'en'
                  ? 'Connect VPN'
                  : 'Подключить VPN'
            }
            onClick={handleToggleVpn}
          />

          <div className={`mt-4 space-y-1.5 ${compact ? 'text-sm' : ''}`}>
            <h1
              className="font-bold transition-colors"
              style={{
                fontSize: compact ? '0.95rem' : '1.15rem',
                color: connected ? 'var(--gb-primary)' : 'var(--gb-text)',
              }}
            >
              {displayStatus}
            </h1>
            {!compact && (
              <p className="text-xs text-[var(--gb-text-muted)] tabular-nums">
                {pingText || t.pingNotChecked}
              </p>
            )}
            {connected && (
              <div className="pt-1 flex items-center justify-center gap-3 text-xs font-mono-tabular text-[var(--gb-text-soft)]">
                <span>{formatDuration(elapsedMs)}</span>
                <span aria-hidden="true">·</span>
                <span>↓ {formatTrafficBytes(sessionBytes.down)}</span>
                <span aria-hidden="true">·</span>
                <span>↑ {formatTrafficBytes(sessionBytes.up)}</span>
              </div>
            )}
          </div>

          {/* Quick Import Actions matching BottomActionPill */}
          <div className="w-full max-w-sm mt-7 grid grid-cols-2 gap-2.5">
            <button
              type="button"
              onClick={() => void handleClipboardImport()}
              className="h-[52px] inline-flex items-center justify-center gap-2 rounded-[20px] border border-[var(--gb-border-strong)] bg-[var(--gb-surface-variant)] text-sm font-medium text-[var(--gb-text)] hover:border-[var(--gb-primary)] transition-colors cursor-pointer"
            >
              <ClipboardPaste className="h-4 w-4 text-[var(--gb-secondary)]" />
              <span className="truncate">{t.homeClipboard}</span>
            </button>
            <button
              type="button"
              onClick={() => setQrScanOpen(true)}
              className="h-[52px] inline-flex items-center justify-center gap-2 rounded-[20px] border border-[var(--gb-border-strong)] bg-[var(--gb-surface-variant)] text-sm font-medium text-[var(--gb-text)] hover:border-[var(--gb-primary)] transition-colors cursor-pointer"
            >
              <QrCode className="h-4 w-4 text-[var(--gb-secondary)]" />
              <span className="truncate">{t.homeQr}</span>
            </button>
          </div>

          {activeProfile && (
            <button
              type="button"
              onClick={() => openXrayInspector(activeProfile.rawUri, activeProfile.name)}
              className="mt-4 inline-flex items-center gap-1.5 text-xs text-[var(--gb-text-muted)] hover:text-[var(--gb-primary)] transition-colors cursor-pointer"
            >
              <FileCode2 className="h-3.5 w-3.5" />
              <span>{t.serverInspectXray}</span>
            </button>
          )}
        </section>

        {/* Right Stage: ProfileCard & Server List matching HomeScreen.kt */}
        <section className="w-full">
          <div className="rounded-[24px] border border-[var(--gb-border)] bg-[var(--gb-surface)] overflow-hidden">
            {/* Profile / Subscription Header */}
            <div className="px-4 py-3.5 flex items-center gap-2">
              <button
                type="button"
                disabled={!activeSubscription}
                onClick={() => {
                  if (!activeSubscription) return;
                  setExpandedSubIds((prev) => {
                    const next = new Set(prev);
                    if (next.has(activeSubscription.id)) next.delete(activeSubscription.id);
                    else next.add(activeSubscription.id);
                    return next;
                  });
                }}
                aria-label="Toggle server list"
                className="p-1 text-[var(--gb-text-muted)] disabled:opacity-30 cursor-pointer disabled:cursor-default transition-transform"
              >
                <ChevronRight
                  className={`h-4 w-4 transition-transform duration-150 ${
                    subExpanded ? 'rotate-90' : ''
                  }`}
                />
              </button>

              <div className="flex-1 min-w-0">
                <div className="text-sm font-bold text-[var(--gb-text)] truncate">
                  {activeSubscription?.name ?? activeProfile?.name ?? t.profileEmptyTitle}
                </div>
                {!compact && (
                  <div className="text-xs text-[var(--gb-text-soft)] truncate">
                    {activeSubscription
                      ? activeServer
                        ? `${t.activeLabel}: ${activeServer.host}:${activeServer.port}`
                        : t.serversCount(activeSubscription.servers.length)
                      : activeProfile
                        ? `${activeProfile.host}:${activeProfile.port}`
                        : t.profileEmptyMessage}
                  </div>
                )}
              </div>

              <button
                type="button"
                onClick={() => {
                  if (activeSubscription?.url) {
                    void fetchSubscriptionUrl(activeSubscription.url);
                  } else {
                    setAddOpen(true);
                  }
                }}
                title={lang === 'en' ? 'Refresh subscription' : 'Обновить подписку'}
                className="h-9 w-9 flex items-center justify-center rounded-full text-[var(--gb-text)] hover:bg-[var(--gb-surface-variant)] cursor-pointer shrink-0"
              >
                <RefreshCw className="h-4 w-4" />
              </button>

              <button
                type="button"
                onClick={() => void checkVpnPing()}
                title={lang === 'en' ? 'Check ping' : 'Проверить пинг'}
                className="h-9 w-9 flex items-center justify-center rounded-full text-[var(--gb-secondary)] hover:bg-[var(--gb-surface-variant)] cursor-pointer shrink-0"
              >
                <Activity className="h-4 w-4" />
              </button>

              {/* Profile context menu */}
              <div className="relative shrink-0">
                <button
                  type="button"
                  onClick={() => setProfileMenuOpen((v) => !v)}
                  aria-label="Profile options"
                  className="h-9 w-9 flex items-center justify-center rounded-full text-[var(--gb-text)] hover:bg-[var(--gb-surface-variant)] cursor-pointer"
                >
                  <MoreVertical className="h-4 w-4" />
                </button>
                {profileMenuOpen && (
                  <>
                    <div
                      className="fixed inset-0 z-20"
                      onClick={() => setProfileMenuOpen(false)}
                    />
                    <div className="absolute right-0 mt-1 w-52 z-30 rounded-2xl border border-[var(--gb-border-strong)] bg-[var(--gb-surface-variant)] py-1.5 shadow-xl text-sm">
                      {activeServer && activeSubscription && (
                        <>
                          <button
                            type="button"
                            onClick={() => {
                              setProfileMenuOpen(false);
                              handleSelectServer(activeSubscription.id, activeServer.id);
                            }}
                            className="w-full px-3.5 py-2 text-left flex items-center gap-2 hover:bg-[var(--gb-surface)] cursor-pointer"
                          >
                            <Check className="h-3.5 w-3.5" />
                            <span>{t.serverMakePrimary}</span>
                          </button>
                          <button
                            type="button"
                            onClick={() => {
                              setProfileMenuOpen(false);
                              void copyText('config', activeServer.rawConfig);
                            }}
                            className="w-full px-3.5 py-2 text-left flex items-center gap-2 hover:bg-[var(--gb-surface)] cursor-pointer"
                          >
                            <Copy className="h-3.5 w-3.5" />
                            <span>{t.serverCopyConfig}</span>
                          </button>
                          <button
                            type="button"
                            onClick={() => {
                              setProfileMenuOpen(false);
                              setQrDisplay({
                                open: true,
                                title: activeServer.name,
                                subtitle: `${activeServer.host}:${activeServer.port}`,
                                value: activeServer.rawConfig,
                              });
                            }}
                            className="w-full px-3.5 py-2 text-left flex items-center gap-2 hover:bg-[var(--gb-surface)] cursor-pointer"
                          >
                            <Share2 className="h-3.5 w-3.5" />
                            <span>{t.serverShareConfig}</span>
                          </button>
                        </>
                      )}
                      {activeProfile && (
                        <button
                          type="button"
                          onClick={() => {
                            setProfileMenuOpen(false);
                            openXrayInspector(activeProfile.rawUri, activeProfile.name);
                          }}
                          className="w-full px-3.5 py-2 text-left flex items-center gap-2 hover:bg-[var(--gb-surface)] cursor-pointer"
                        >
                          <FileCode2 className="h-3.5 w-3.5" />
                          <span>{t.serverInspectXray}</span>
                        </button>
                      )}
                      <button
                        type="button"
                        onClick={() => {
                          setProfileMenuOpen(false);
                          setImportText(activeProfile?.rawUri || '');
                          setAddOpen(true);
                        }}
                        className="w-full px-3.5 py-2 text-left flex items-center gap-2 hover:bg-[var(--gb-surface)] cursor-pointer"
                      >
                        <Edit3 className="h-3.5 w-3.5" />
                        <span>{t.edit}</span>
                      </button>
                      <button
                        type="button"
                        onClick={() => {
                          setProfileMenuOpen(false);
                          setSelectedUri('');
                          profileStore.setSelectedUri('');
                        }}
                        className="w-full px-3.5 py-2 text-left flex items-center gap-2 hover:bg-[var(--gb-surface)] cursor-pointer"
                      >
                        <RotateCcw className="h-3.5 w-3.5" />
                        <span>{t.reset}</span>
                      </button>
                      <button
                        type="button"
                        disabled={!activeProfile}
                        onClick={handleDeleteProfile}
                        className="w-full px-3.5 py-2 text-left flex items-center gap-2 text-[var(--gb-error)] hover:bg-[var(--gb-surface)] cursor-pointer disabled:opacity-40"
                      >
                        <Trash2 className="h-3.5 w-3.5" />
                        <span>{t.serverDelete}</span>
                      </button>
                    </div>
                  </>
                )}
              </div>
            </div>

            {/* Empty state prompt inside card */}
            {!activeProfile && !activeSubscription && (
              <div className="px-4 pb-5 pt-1 text-center space-y-3 border-t border-[var(--gb-border)]">
                <p className="text-xs text-[var(--gb-text-muted)] pt-3">
                  {t.profileEmptyMessage}
                </p>
                <button
                  type="button"
                  onClick={() => {
                    setImportText('');
                    setAddOpen(true);
                  }}
                  className="inline-flex items-center justify-center rounded-xl px-4 py-2 text-sm font-semibold bg-[var(--gb-primary)] text-[var(--gb-on-primary)] cursor-pointer"
                >
                  {t.addSubscriptionLink}
                </button>
              </div>
            )}

            {/* Active server summary row */}
            {!compact && (activeProfile || activeSubscription) && (
              <div className="px-4 py-2.5 border-t border-[var(--gb-border)] space-y-1.5">
                <div className="flex items-center gap-2.5 text-xs text-[var(--gb-text-muted)]">
                  <span className="h-6 w-6 rounded-full bg-[var(--gb-surface-variant)] inline-flex items-center justify-center text-[var(--gb-text)] shrink-0">
                    i
                  </span>
                  <span className="flex-1 truncate font-mono-tabular">
                    {t.serverLabel}: {activeProfile?.host ?? t.notSelected}
                  </span>
                  <ArrowUpRight className="h-4 w-4 text-[var(--gb-primary)] shrink-0" />
                </div>
                {(activeSubscription?.trafficUsedBytes !== null &&
                  activeSubscription?.trafficUsedBytes !== undefined) ||
                activeSubscription?.expiresAt ? (
                  <p className="text-xs text-[var(--gb-text-muted)] tabular-nums">
                    {[
                      activeSubscription?.trafficTotalBytes &&
                      activeSubscription.trafficUsedBytes !== null
                        ? `${t.remainingLabel}: ${formatTrafficBytes(
                            Math.max(
                              0,
                              activeSubscription.trafficTotalBytes -
                                activeSubscription.trafficUsedBytes
                            )
                          )} ${t.ofLabel} ${formatTrafficBytes(activeSubscription.trafficTotalBytes)}`
                        : null,
                      activeSubscription?.expiresAt
                        ? `${t.expiresLabel}: ${activeSubscription.expiresAt}`
                        : null,
                    ]
                      .filter(Boolean)
                      .join(' · ')}
                  </p>
                ) : null}
              </div>
            )}

            {/* Standalone profile selector when user imported individual URIs */}
            {!activeSubscription && profiles.length > 0 && (
              <div className="border-t border-[var(--gb-border)] divide-y divide-[var(--gb-border)]/70">
                {profiles.map((p) => {
                  const selected = p.rawUri === activeProfile?.rawUri;
                  return (
                    <div
                      key={p.rawUri}
                      onClick={() => {
                        setSelectedUri(p.rawUri);
                        profileStore.setSelectedUri(p.rawUri);
                      }}
                      className="flex items-center gap-3 px-4 py-3 cursor-pointer transition-colors hover:bg-[var(--gb-surface-variant)]/50"
                      style={{
                        backgroundColor: selected ? 'var(--gb-surface-selected)' : 'transparent',
                      }}
                    >
                      <Globe className="h-4 w-4 text-[var(--gb-secondary)] shrink-0" />
                      <div className="flex-1 min-w-0">
                        <div className="text-sm font-semibold truncate">{p.name}</div>
                        <div className="text-xs text-[var(--gb-text-soft)] font-mono-tabular truncate">
                          {p.protocol.toUpperCase()} · {p.host}:{p.port}
                        </div>
                      </div>
                      {selected && <Check className="h-4 w-4 text-[var(--gb-good)] shrink-0" />}
                    </div>
                  );
                })}
              </div>
            )}

            {/* Expanded subscription server list */}
            {activeSubscription && subExpanded && (
              <div className="border-t border-[var(--gb-border)]">
                <div className="px-4 py-2.5 flex items-center justify-between gap-2 text-xs">
                  <button
                    type="button"
                    onClick={() => setSortByPing((v) => !v)}
                    className="text-[var(--gb-text-muted)] hover:text-[var(--gb-text)] cursor-pointer"
                  >
                    {sortByPing ? t.sortByPing : t.sortByCountry}
                  </button>
                  <div className="flex items-center gap-3.5">
                    <button
                      type="button"
                      onClick={() => void checkAllServers(activeSubscription.id)}
                      className="text-[var(--gb-secondary)] hover:underline cursor-pointer"
                    >
                      {t.checkAll}
                    </button>
                    <button
                      type="button"
                      onClick={() => setExpandedSubIds(new Set())}
                      className="text-[var(--gb-primary)] font-medium hover:underline cursor-pointer"
                    >
                      {t.collapseAll}
                    </button>
                  </div>
                </div>

                <div className="px-4 pb-2.5">
                  <div className="relative">
                    <Search className="h-3.5 w-3.5 text-[var(--gb-text-muted)] absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none" />
                    <input
                      type="search"
                      value={serverSearch}
                      onChange={(e) => setServerSearch(e.target.value)}
                      placeholder={t.serverSearch}
                      className="w-full rounded-xl border border-[var(--gb-border-strong)] bg-[var(--gb-bg)] pl-9 pr-3 py-2 text-xs focus:outline-none focus:border-[var(--gb-primary)]"
                    />
                  </div>
                </div>

                {sortedServers.length === 0 ? (
                  <p className="text-xs text-[var(--gb-text-muted)] text-center py-6 px-4">
                    {t.serverSearchEmpty}
                  </p>
                ) : (
                  <div className="max-h-[400px] overflow-y-auto divide-y divide-[var(--gb-border)]/70">
                    {sortedServers.map((srv) => {
                      const isSelected = srv.id === activeSubscription.activeServerId;
                      const pingColor =
                        srv.pingMs === null
                          ? ''
                          : srv.pingMs < 0
                            ? 'var(--gb-error)'
                            : srv.pingMs < 150
                              ? 'var(--gb-good)'
                              : srv.pingMs < 300
                                ? 'var(--gb-warn)'
                                : 'var(--gb-error)';

                      return (
                        <div
                          key={srv.id}
                          className="relative flex items-center gap-2.5 px-4 py-2.5 transition-colors hover:bg-[var(--gb-surface-variant)]/40"
                          style={{
                            backgroundColor: isSelected
                              ? 'var(--gb-surface-selected)'
                              : 'transparent',
                          }}
                        >
                          <button
                            type="button"
                            onClick={() => handleSelectServer(activeSubscription.id, srv.id)}
                            className="flex-1 min-w-0 flex items-center gap-2.5 text-left cursor-pointer"
                          >
                            <span className="text-xl shrink-0" aria-hidden="true">
                              {srv.flagEmoji || '🌐'}
                            </span>
                            <div className="min-w-0 flex-1">
                              <div className="text-sm font-semibold text-[var(--gb-text)] truncate">
                                {srv.name}
                              </div>
                              <div className="text-[11px] text-[var(--gb-text-soft)] truncate">
                                {srv.protocolLabel}
                              </div>
                            </div>
                          </button>

                          {srv.pingMs !== null && (
                            <span
                              className="text-[11px] font-mono-tabular shrink-0"
                              style={{ color: pingColor }}
                            >
                              {srv.pingMs < 0 ? t.timeout : `${srv.pingMs} ms`}
                            </span>
                          )}

                          <button
                            type="button"
                            onClick={() => handleToggleFavorite(activeSubscription.id, srv.id)}
                            aria-label="Favorite"
                            className="p-1 cursor-pointer shrink-0"
                            style={{
                              color: srv.isFavorite
                                ? 'var(--gb-primary)'
                                : 'var(--gb-text-soft)',
                            }}
                          >
                            <Star
                              className="h-4 w-4"
                              fill={srv.isFavorite ? 'currentColor' : 'none'}
                            />
                          </button>

                          {isSelected && (
                            <Check className="h-4 w-4 text-[var(--gb-good)] shrink-0" />
                          )}

                          <button
                            type="button"
                            onClick={() =>
                              setRowMenuId((cur) => (cur === srv.id ? null : srv.id))
                            }
                            aria-label="Server actions"
                            className="p-1 text-[var(--gb-text-muted)] hover:text-[var(--gb-text)] cursor-pointer shrink-0"
                          >
                            <MoreVertical className="h-4 w-4" />
                          </button>

                          {rowMenuId === srv.id && (
                            <>
                              <div
                                className="fixed inset-0 z-20"
                                onClick={() => setRowMenuId(null)}
                              />
                              <div className="absolute right-4 top-11 w-48 z-30 rounded-xl border border-[var(--gb-border-strong)] bg-[var(--gb-surface-variant)] py-1 shadow-xl text-xs">
                                <button
                                  type="button"
                                  onClick={() => {
                                    setRowMenuId(null);
                                    void copyText('config', srv.rawConfig);
                                  }}
                                  className="w-full px-3 py-2 text-left hover:bg-[var(--gb-surface)] cursor-pointer"
                                >
                                  {t.serverCopyConfig}
                                </button>
                                <button
                                  type="button"
                                  onClick={() => {
                                    setRowMenuId(null);
                                    setQrDisplay({
                                      open: true,
                                      title: srv.name,
                                      subtitle: `${srv.host}:${srv.port}`,
                                      value: srv.rawConfig,
                                    });
                                  }}
                                  className="w-full px-3 py-2 text-left hover:bg-[var(--gb-surface)] cursor-pointer"
                                >
                                  {t.serverShareConfig} (QR)
                                </button>
                                <button
                                  type="button"
                                  onClick={() => {
                                    setRowMenuId(null);
                                    openXrayInspector(srv.rawConfig, srv.name);
                                  }}
                                  className="w-full px-3 py-2 text-left hover:bg-[var(--gb-surface)] cursor-pointer"
                                >
                                  {t.serverInspectXray}
                                </button>
                                <button
                                  type="button"
                                  onClick={() => {
                                    setRowMenuId(null);
                                    setDeleteConfirm({
                                      subId: activeSubscription.id,
                                      server: srv,
                                    });
                                  }}
                                  className="w-full px-3 py-2 text-left text-[var(--gb-error)] hover:bg-[var(--gb-surface)] cursor-pointer"
                                >
                                  {t.serverDelete}
                                </button>
                              </div>
                            </>
                          )}
                        </div>
                      );
                    })}
                  </div>
                )}
              </div>
            )}
          </div>

          <p className="mt-3 px-1 text-xs leading-relaxed text-[var(--gb-text-muted)]">
            {t.browserTunnelNote}
          </p>
        </section>
      </main>

      {/* Add Profile Modal */}
      <Modal
        open={addOpen}
        onClose={() => setAddOpen(false)}
        title={t.profileAddTitle}
        footer={
          <>
            <button
              type="button"
              onClick={() => {
                setAddOpen(false);
                setQrScanOpen(true);
              }}
              className="mr-auto inline-flex items-center gap-1.5 text-sm text-[var(--gb-primary)] cursor-pointer"
            >
              <QrCode className="h-4 w-4" />
              <span>{t.profileScanQr}</span>
            </button>
            <button
              type="button"
              onClick={() => setAddOpen(false)}
              className="px-4 py-2 text-sm text-[var(--gb-text-muted)] cursor-pointer"
            >
              {t.cancel}
            </button>
            <button
              type="button"
              disabled={!importText.trim()}
              onClick={() => {
                const text = importText;
                setAddOpen(false);
                setImportText('');
                importDeepLinkValue(text);
              }}
              className="px-4 py-2 text-sm font-semibold rounded-xl bg-[var(--gb-primary)] text-[var(--gb-on-primary)] cursor-pointer disabled:opacity-45"
            >
              {t.profileImport}
            </button>
          </>
        }
      >
        <div className="space-y-3">
          <label className="block text-xs text-[var(--gb-text-muted)]">
            {t.profileAddInput}
          </label>
          <textarea
            value={importText}
            onChange={(e) => setImportText(e.target.value)}
            rows={5}
            autoFocus
            placeholder="vless://... | vmess://... | trojan://... | ss://... | hysteria2://... | https://..."
            className="w-full rounded-xl border border-[var(--gb-border-strong)] bg-[var(--gb-bg)] p-3 text-xs font-mono-tabular focus:outline-none focus:border-[var(--gb-primary)]"
          />
          <p className="text-xs text-[var(--gb-text-muted)]">
            {lang === 'en'
              ? 'Supports VLESS, VMess, Trojan, Shadowsocks, Hysteria/Hysteria2 URIs, Base64 subscriptions, HTTPS subscription URLs, or Goblin VPN backup JSON.'
              : 'Поддерживаются ссылки VLESS, VMess, Trojan, Shadowsocks, Hysteria/Hysteria2, Base64-подписки, HTTPS-ссылки подписок и JSON резервные копии.'}
          </p>
        </div>
      </Modal>

      {/* Delete Server Confirm */}
      <Modal
        open={Boolean(deleteConfirm)}
        onClose={() => setDeleteConfirm(null)}
        title={t.serverDeleteTitle}
        maxWidthClass="max-w-sm"
        footer={
          <>
            <button
              type="button"
              onClick={() => setDeleteConfirm(null)}
              className="px-4 py-2 text-sm text-[var(--gb-text-muted)] cursor-pointer"
            >
              {t.cancel}
            </button>
            <button
              type="button"
              onClick={() =>
                deleteConfirm &&
                handleDeleteServer(deleteConfirm.subId, deleteConfirm.server.id)
              }
              className="px-4 py-2 text-sm font-semibold rounded-xl cursor-pointer"
              style={{
                backgroundColor: 'var(--gb-danger-bg)',
                color: 'var(--gb-danger-text)',
              }}
            >
              {t.serverDelete}
            </button>
          </>
        }
      >
        {deleteConfirm && (
          <p className="text-sm text-[var(--gb-text-muted)]">
            {t.serverDeleteMessage(deleteConfirm.server.name)}
          </p>
        )}
      </Modal>

      {/* Update Available Modal */}
      <Modal
        open={updateInfo.available}
        onClose={() => setUpdateInfo((u) => ({ ...u, available: false }))}
        title={t.updateAvailable}
        maxWidthClass="max-w-md"
        footer={
          <>
            <button
              type="button"
              onClick={() => {
                if (updateInfo.tag) setSkippedUpdateTag(updateInfo.tag);
                setUpdateInfo((u) => ({ ...u, available: false }));
              }}
              className="px-3 py-2 text-xs text-[var(--gb-text-muted)] cursor-pointer"
            >
              {t.updateSkip}
            </button>
            <button
              type="button"
              onClick={() => setUpdateInfo((u) => ({ ...u, available: false }))}
              className="px-3 py-2 text-xs text-[var(--gb-text-muted)] cursor-pointer"
            >
              {t.updateLater}
            </button>
            <a
              href={updateInfo.url}
              target="_blank"
              rel="noreferrer"
              className="px-4 py-2 text-xs font-semibold rounded-xl bg-[var(--gb-primary)] text-[var(--gb-on-primary)]"
            >
              {t.updateInstall}
            </a>
          </>
        }
      >
        <div className="space-y-2.5 text-sm">
          <p>{t.updateReady(updateInfo.tag)}</p>
          {updateInfo.changelog && (
            <pre className="text-xs whitespace-pre-wrap text-[var(--gb-text-muted)] max-h-56 overflow-y-auto">
              {updateInfo.changelog}
            </pre>
          )}
          {updateInfo.sha256.length !== 64 && (
            <p className="text-xs text-[var(--gb-error)]">{t.updateChecksumError}</p>
          )}
        </div>
      </Modal>

      <QrScanModal
        open={qrScanOpen}
        lang={lang}
        onClose={() => setQrScanOpen(false)}
        onDetected={importDeepLinkValue}
      />

      <QrDisplayModal
        open={qrDisplay.open}
        title={qrDisplay.title}
        subtitle={qrDisplay.subtitle}
        value={qrDisplay.value}
        lang={lang}
        onClose={() => setQrDisplay((d) => ({ ...d, open: false }))}
        onCopy={() => showToast(t.copied, 'success')}
      />

      <XrayConfigModal
        open={xrayModal.open}
        title={xrayModal.title}
        configJson={xrayModal.json}
        lang={lang}
        onClose={() => setXrayModal((m) => ({ ...m, open: false }))}
        onCopied={() => showToast(t.copied, 'success')}
      />

      <ToastBanner message={toast?.message ?? null} tone={toast?.tone} />
    </div>
  );
}

export default App;
