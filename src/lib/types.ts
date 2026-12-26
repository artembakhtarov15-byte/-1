export interface VlessProfile {
  uuid: string;
  host: string;
  port: number;
  name: string;
  rawUri: string;
  params: Record<string, string>;
  protocol: 'vless' | 'vmess' | 'trojan' | 'shadowsocks' | 'hysteria' | 'hysteria2';
}

export interface ServerItem {
  id: string;
  name: string;
  countryCode: string | null;
  flagEmoji: string | null;
  protocolLabel: string;
  host: string;
  port: number;
  rawConfig: string;
  pingMs: number | null;
  isFavorite: boolean;
}

export interface SubscriptionProfile {
  id: string;
  name: string;
  url: string | null;
  servers: ServerItem[];
  activeServerId: string | null;
  expiresAt: string | null;
  trafficUsedBytes: number | null;
  trafficTotalBytes: number | null;
  autoUpdateHours: number | null;
}

export interface SubscriptionUsage {
  uploadBytes: number;
  downloadBytes: number;
  usedBytes: number;
  totalBytes: number | null;
  expiresAt: string | null;
}

export interface XrayRuntimeOptions {
  socksPort: number;
  socksAuthEnabled: boolean;
  socksUsername: string;
  socksPassword: string;
  socksAddress: string;
  sniffing: boolean;
  logLevel: string;
  muxEnabled: boolean;
  lanViaProxy: boolean;
}

export interface SessionRecord {
  profileName: string;
  startedAt: number;
  endedAt: number | null;
  status: string;
}

export interface TrafficRecord {
  date: string;
  uploadBytes: number;
  downloadBytes: number;
}

export interface TunnelLogEntry {
  timestamp: number;
  message: string;
}

export interface SettingsUiState {
  appProxyEnabled: boolean;
  proxiedApps: string[];
  theme: 'Авто' | 'Зелёная' | 'Светлая' | 'Тёмная';
  materialYou: boolean;
  amoledBlack: boolean;
  textSize: number;
  connectionStyle: 'Классический' | 'Компактный';
  pinConnectButton: boolean;
  language: 'Русский' | 'English';
  appIcon: string;
  vibration: boolean;
  autoConnect: boolean;
  autoConnectOnBoot: boolean;
  tileShowStatus: boolean;
  killSwitch: boolean;
  allowLan: boolean;
  hotspotAccess: boolean;
  lanViaProxy: boolean;
  tunnelMode: 'TUN + Proxy' | 'TUN' | 'Proxy-only';
  routingProfilesEnabled: boolean;
  notificationSpeed: boolean;
  keepAwake: boolean;
  fragmentation: boolean;
  mux: boolean;
  blockIpv6: boolean;
  autoRefreshSubscription: boolean;
  subscriptionRefreshHours: number;
  primaryDns: string;
  secondaryDns: string;
  ipType: 'Авто' | 'IPv4' | 'IPv6';
  dnsMode: 'Внутренний (скрытый)' | 'Cloudflare' | 'Google' | 'Quad9';
  tunnelMtu: 'Авто' | '1280' | '1400' | '1500';
  memoryLimit: number;
  unlimitedMemory: boolean;
  proxyOnly: boolean;
  socksAuthEnabled: boolean;
  socksUsername: string;
  socksPassword: string;
  socksAddress: string;
  socksPort: number;
  provider: 'Авто' | 'Ручной';
  pingProvider: 'Cloudflare' | 'Google';
  disconnectOnLock: boolean;
  memoryMonitoring: boolean;
  core: string;
  logLevel: 'None' | 'Error' | 'Warning' | 'Info' | 'Debug';
  logDuration: '1 час' | '6 часов' | '24 часа' | '7 дней' | 'Всегда';
  idleTimeout: number;
  maxTcpConnections: number;
  maxUdpConnections: number;
  sniffing: boolean;
  excludedRoutes: string;
}

export interface UpdateInfo {
  available: boolean;
  tag: string;
  url: string;
  sha256: string;
  changelog: string;
  checking: boolean;
  error?: string;
}
