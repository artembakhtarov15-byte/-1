import { parseProxyUri } from './profileParser';
import { sanitizeText } from './sanitizer';
import type {
  SessionRecord,
  SettingsUiState,
  SubscriptionProfile,
  TrafficRecord,
  TunnelLogEntry,
  VlessProfile,
} from './types';

const KEYS = {
  profiles: 'goblin_profiles',
  qrHistory: 'goblin_qr_history',
  subscriptions: 'goblin_subscriptions',
  selectedUri: 'goblin_selected_profile_uri',
  settings: 'goblin_settings',
  pinHash: 'goblin_app_pin_hash',
  pinSalt: 'goblin_app_pin_salt',
  sessions: 'goblin_sessions',
  currentSession: 'goblin_current_session',
  traffic: 'goblin_traffic',
  tunnelLogs: 'goblin_tunnel_logs',
  crashConsent: 'goblin_crash_consent',
  crashEndpoint: 'goblin_crash_endpoint',
  lastCrash: 'goblin_last_crash',
  skippedUpdateTag: 'goblin_skipped_update_tag',
  hwidSeed: 'goblin_hwid_seed',
};

function randomHex(byteLen: number): string {
  const bytes = crypto.getRandomValues(new Uint8Array(byteLen));
  return Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('');
}

function readJson<T>(key: string, fallback: T): T {
  try {
    const raw = localStorage.getItem(key);
    if (!raw) return fallback;
    return JSON.parse(raw) as T;
  } catch {
    return fallback;
  }
}

function writeJson(key: string, value: unknown): void {
  try {
    localStorage.setItem(key, JSON.stringify(value));
  } catch {
    // storage quota full
  }
}

export function createDefaultSettings(): SettingsUiState {
  const suffix = randomHex(4);
  const password = randomHex(16);
  return {
    appProxyEnabled: false,
    proxiedApps: [],
    theme: 'Зелёная',
    materialYou: false,
    amoledBlack: false,
    textSize: 1,
    connectionStyle: 'Классический',
    pinConnectButton: true,
    language: 'Русский',
    appIcon: 'default',
    vibration: true,
    autoConnect: false,
    autoConnectOnBoot: false,
    tileShowStatus: true,
    killSwitch: false,
    allowLan: true,
    hotspotAccess: false,
    lanViaProxy: false,
    tunnelMode: 'TUN + Proxy',
    routingProfilesEnabled: false,
    notificationSpeed: false,
    keepAwake: false,
    fragmentation: false,
    mux: false,
    blockIpv6: true,
    autoRefreshSubscription: false,
    subscriptionRefreshHours: 6,
    primaryDns: '1.1.1.1',
    secondaryDns: '1.0.0.1',
    ipType: 'Авто',
    dnsMode: 'Внутренний (скрытый)',
    tunnelMtu: 'Авто',
    memoryLimit: 100,
    unlimitedMemory: false,
    proxyOnly: false,
    socksAuthEnabled: true,
    socksUsername: `goblin_${suffix}`,
    socksPassword: password,
    socksAddress: '127.0.0.1',
    socksPort: 10808,
    provider: 'Авто',
    pingProvider: 'Cloudflare',
    disconnectOnLock: false,
    memoryMonitoring: false,
    core: 'Xray Core',
    logLevel: 'None',
    logDuration: '1 час',
    idleTimeout: 300,
    maxTcpConnections: 256,
    maxUdpConnections: 128,
    sniffing: true,
    excludedRoutes: '',
  };
}

export const settingsStore = {
  load(): SettingsUiState {
    const defaults = createDefaultSettings();
    const saved = readJson<Partial<SettingsUiState>>(KEYS.settings, {});
    const merged: SettingsUiState = {
      ...defaults,
      ...saved,
      proxiedApps: Array.isArray(saved.proxiedApps) ? saved.proxiedApps : [],
    };
    if (!merged.socksUsername) merged.socksUsername = defaults.socksUsername;
    if (!merged.socksPassword) merged.socksPassword = defaults.socksPassword;
    if (!saved.socksUsername || !saved.socksPassword) {
      writeJson(KEYS.settings, merged);
    }
    return merged;
  },
  save(settings: SettingsUiState): void {
    writeJson(KEYS.settings, settings);
  },
  reset(): SettingsUiState {
    const fresh = createDefaultSettings();
    writeJson(KEYS.settings, fresh);
    return fresh;
  },
};

export const profileStore = {
  all(): VlessProfile[] {
    const rawList = readJson<string[]>(KEYS.profiles, []);
    const result: VlessProfile[] = [];
    for (const uri of rawList) {
      const parsed = parseProxyUri(uri);
      if (parsed && !result.some((p) => p.rawUri === parsed.rawUri)) {
        result.push(parsed);
      }
    }
    return result;
  },
  add(profile: VlessProfile): VlessProfile[] {
    const list = readJson<string[]>(KEYS.profiles, []);
    if (!list.includes(profile.rawUri)) {
      list.unshift(profile.rawUri);
      writeJson(KEYS.profiles, list);
    }
    return this.all();
  },
  remove(rawUri: string): VlessProfile[] {
    const list = readJson<string[]>(KEYS.profiles, []).filter((u) => u !== rawUri);
    writeJson(KEYS.profiles, list);
    return this.all();
  },
  selectedUri(): string {
    return localStorage.getItem(KEYS.selectedUri) || '';
  },
  setSelectedUri(uri: string): void {
    if (uri) localStorage.setItem(KEYS.selectedUri, uri);
    else localStorage.removeItem(KEYS.selectedUri);
  },
  qrHistory(): string[] {
    return readJson<string[]>(KEYS.qrHistory, []);
  },
  recordQr(value: string): void {
    const list = [value, ...this.qrHistory().filter((v) => v !== value)].slice(0, 30);
    writeJson(KEYS.qrHistory, list);
  },
};

export const subscriptionStore = {
  load(): SubscriptionProfile[] {
    return readJson<SubscriptionProfile[]>(KEYS.subscriptions, []);
  },
  save(subs: SubscriptionProfile[]): void {
    writeJson(KEYS.subscriptions, subs);
  },
};

export const sessionHistoryStore = {
  start(profileName: string): number {
    const startedAt = Date.now();
    writeJson(KEYS.currentSession, { profileName, startedAt });
    return startedAt;
  },
  stop(status: string): SessionRecord[] {
    const current = readJson<{ profileName: string; startedAt: number } | null>(
      KEYS.currentSession,
      null
    );
    if (!current || !current.startedAt) return this.all();
    const record: SessionRecord = {
      profileName: current.profileName || 'Goblin VPN',
      startedAt: current.startedAt,
      endedAt: Date.now(),
      status,
    };
    const all = [record, ...this.all()].slice(0, 100);
    writeJson(KEYS.sessions, all);
    localStorage.removeItem(KEYS.currentSession);
    return all;
  },
  all(): SessionRecord[] {
    return readJson<SessionRecord[]>(KEYS.sessions, []);
  },
};

function todayKey(): string {
  const d = new Date();
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

export const trafficHistoryStore = {
  record(uploadDelta: number, downloadDelta: number): TrafficRecord[] {
    const date = todayKey();
    const list = this.all();
    const idx = list.findIndex((r) => r.date === date);
    if (idx >= 0) {
      list[idx] = {
        date,
        uploadBytes: Math.max(0, list[idx].uploadBytes + Math.max(0, uploadDelta)),
        downloadBytes: Math.max(0, list[idx].downloadBytes + Math.max(0, downloadDelta)),
      };
    } else {
      list.unshift({
        date,
        uploadBytes: Math.max(0, uploadDelta),
        downloadBytes: Math.max(0, downloadDelta),
      });
    }
    const trimmed = list.slice(0, 90);
    writeJson(KEYS.traffic, trimmed);
    return trimmed;
  },
  all(): TrafficRecord[] {
    return readJson<TrafficRecord[]>(KEYS.traffic, []);
  },
  totals(days: number): TrafficRecord {
    const slice = this.all().slice(0, days);
    return {
      date: todayKey(),
      uploadBytes: slice.reduce((acc, r) => acc + r.uploadBytes, 0),
      downloadBytes: slice.reduce((acc, r) => acc + r.downloadBytes, 0),
    };
  },
};

function logRetentionMs(duration: string): number | null {
  switch (duration.toLowerCase()) {
    case '1 час':
    case '1 hour':
      return 60 * 60 * 1000;
    case '6 часов':
    case '6 hours':
      return 6 * 60 * 60 * 1000;
    case '24 часа':
    case '24 hours':
      return 24 * 60 * 60 * 1000;
    case '7 дней':
    case '7 days':
      return 7 * 24 * 60 * 60 * 1000;
    case 'всегда':
    case 'always':
      return null;
    default:
      return 60 * 60 * 1000;
  }
}

export const tunnelLogStore = {
  append(message: string, duration: string): TunnelLogEntry[] {
    const entry: TunnelLogEntry = {
      timestamp: Date.now(),
      message: sanitizeText(message).slice(0, 4000),
    };
    const retention = logRetentionMs(duration);
    const cutoff = retention !== null ? Date.now() - retention : null;
    const next = [...this.rawAll(), entry]
      .filter((e) => cutoff === null || e.timestamp >= cutoff)
      .slice(-500);
    writeJson(KEYS.tunnelLogs, next);
    return next;
  },
  rawAll(): TunnelLogEntry[] {
    return readJson<TunnelLogEntry[]>(KEYS.tunnelLogs, []);
  },
  readFormatted(duration: string): string {
    const retention = logRetentionMs(duration);
    const cutoff = retention !== null ? Date.now() - retention : null;
    const entries = this.rawAll().filter((e) => cutoff === null || e.timestamp >= cutoff);
    const pad = (n: number) => String(n).padStart(2, '0');
    return entries
      .map((e) => {
        const d = new Date(e.timestamp);
        const ts = `${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`;
        return `${ts}  ${e.message}`;
      })
      .join('\n');
  },
  clear(): void {
    writeJson(KEYS.tunnelLogs, []);
  },
};

export const crashReportStore = {
  consent(): boolean {
    return localStorage.getItem(KEYS.crashConsent) === 'true';
  },
  setConsent(enabled: boolean): void {
    localStorage.setItem(KEYS.crashConsent, enabled ? 'true' : 'false');
  },
  endpoint(): string {
    return localStorage.getItem(KEYS.crashEndpoint) || '';
  },
  setEndpoint(value: string): void {
    localStorage.setItem(KEYS.crashEndpoint, value.trim());
  },
  lastCrash(): string {
    return localStorage.getItem(KEYS.lastCrash) || '';
  },
  saveCrash(text: string): void {
    localStorage.setItem(KEYS.lastCrash, sanitizeText(text));
  },
};

async function sha256Hex(value: string): Promise<string> {
  const bytes = new TextEncoder().encode(value);
  const hash = await crypto.subtle.digest('SHA-256', bytes);
  return Array.from(new Uint8Array(hash), (b) => b.toString(16).padStart(2, '0')).join('');
}

export const pinLockStore = {
  hasPin(): boolean {
    return Boolean(localStorage.getItem(KEYS.pinHash) && localStorage.getItem(KEYS.pinSalt));
  },
  async setPin(pin: string): Promise<void> {
    const salt = randomHex(16);
    const hash = await sha256Hex(`${salt}:${pin}`);
    localStorage.setItem(KEYS.pinSalt, salt);
    localStorage.setItem(KEYS.pinHash, hash);
  },
  async verifyPin(pin: string): Promise<boolean> {
    const salt = localStorage.getItem(KEYS.pinSalt);
    const stored = localStorage.getItem(KEYS.pinHash);
    if (!salt || !stored) return false;
    const candidate = await sha256Hex(`${salt}:${pin}`);
    return candidate === stored;
  },
  clearPin(): void {
    localStorage.removeItem(KEYS.pinSalt);
    localStorage.removeItem(KEYS.pinHash);
  },
};

export function getSkippedUpdateTag(): string {
  return localStorage.getItem(KEYS.skippedUpdateTag) || '';
}

export function setSkippedUpdateTag(tag: string): void {
  localStorage.setItem(KEYS.skippedUpdateTag, tag);
}

export async function getDeviceHwid(): Promise<string> {
  let seed = localStorage.getItem(KEYS.hwidSeed);
  if (!seed) {
    seed = randomHex(16);
    localStorage.setItem(KEYS.hwidSeed, seed);
  }
  const digest = await sha256Hex(seed);
  return digest.slice(0, 24).toUpperCase().match(/.{1,4}/g)?.join('-') || digest.slice(0, 24);
}

export function createBackupJson(
  includeSettings: boolean,
  includeRoutes: boolean
): string {
  const profiles = profileStore.all().map((p) => ({
    rawUri: p.rawUri,
    name: p.name,
    host: p.host,
    port: p.port,
    protocol: p.protocol,
  }));
  const subscriptions = subscriptionStore.load();
  const settings = settingsStore.load();

  const payload: Record<string, unknown> = {
    version: '0.3.15',
    exportedAt: new Date().toISOString(),
    profiles,
    subscriptions,
  };

  if (includeSettings) {
    // Strip SOCKS5 credentials just like Android SettingsActivity backup
    const { socksPassword: _pw, socksUsername: _u, ...safeSettings } = settings;
    payload.settings = safeSettings;
  }
  if (includeRoutes) {
    payload.routing = {
      enabled: settings.routingProfilesEnabled,
      excludedRoutes: settings.excludedRoutes,
    };
  }
  return JSON.stringify(payload, null, 2);
}

export function restoreBackupJson(raw: string): {
  importedProfiles: number;
  importedSettings: number;
  importedSubscriptions: number;
} {
  const root = JSON.parse(raw) as Record<string, unknown>;
  let importedProfiles = 0;
  let importedSettings = 0;
  let importedSubscriptions = 0;

  if (Array.isArray(root.profiles)) {
    for (const item of root.profiles) {
      const rawUri =
        typeof item === 'string'
          ? item
          : typeof item === 'object' && item !== null
            ? String((item as Record<string, unknown>).rawUri ?? '')
            : '';
      const parsed = parseProxyUri(rawUri);
      if (parsed) {
        profileStore.add(parsed);
        importedProfiles++;
      }
    }
  }

  if (Array.isArray(root.subscriptions)) {
    const existing = subscriptionStore.load();
    const map = new Map<string, SubscriptionProfile>();
    for (const s of existing) map.set(s.id, s);
    for (const sub of root.subscriptions as SubscriptionProfile[]) {
      if (sub && sub.id && Array.isArray(sub.servers)) {
        map.set(sub.id, sub);
        importedSubscriptions++;
      }
    }
    subscriptionStore.save(Array.from(map.values()));
  }

  if (root.settings && typeof root.settings === 'object') {
    const current = settingsStore.load();
    const incoming = root.settings as Partial<SettingsUiState>;
    const merged: SettingsUiState = {
      ...current,
      ...incoming,
      socksUsername: current.socksUsername,
      socksPassword: current.socksPassword,
    };
    settingsStore.save(merged);
    importedSettings += Object.keys(incoming).length;
  }

  if (root.routing && typeof root.routing === 'object') {
    const current = settingsStore.load();
    const r = root.routing as { enabled?: boolean; excludedRoutes?: string };
    settingsStore.save({
      ...current,
      routingProfilesEnabled: r.enabled ?? current.routingProfilesEnabled,
      excludedRoutes: typeof r.excludedRoutes === 'string' ? r.excludedRoutes : current.excludedRoutes,
    });
    importedSettings += 1;
  }

  return { importedProfiles, importedSettings, importedSubscriptions };
}
