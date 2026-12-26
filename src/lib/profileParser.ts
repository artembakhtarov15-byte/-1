import { decodeBase64ToUtf8 } from './base64';
import type { ServerItem, SubscriptionUsage, VlessProfile } from './types';

function isValidHost(host: string): boolean {
  return (
    host.length > 0 &&
    host.length <= 253 &&
    !/[\s/\\]/.test(host)
  );
}

function safeDecodeComponent(value: string): string {
  try {
    return decodeURIComponent(value.replace(/\+/g, ' '));
  } catch {
    return value;
  }
}

function parseQueryParams(rawQuery: string): Record<string, string> {
  const params: Record<string, string> = {};
  if (!rawQuery) return params;
  for (const item of rawQuery.split('&')) {
    if (!item) continue;
    const eq = item.indexOf('=');
    if (eq === -1) {
      params[item] = '';
    } else {
      const k = item.slice(0, eq);
      const v = item.slice(eq + 1);
      params[k] = safeDecodeComponent(v);
    }
  }
  return params;
}

function parseStandard(
  uri: string,
  protocol: VlessProfile['protocol']
): VlessProfile | null {
  try {
    // Normalize custom schemes so WHATWG URL parses authority cleanly
    const schemeEnd = uri.indexOf('://');
    if (schemeEnd === -1) return null;
    const rest = uri.slice(schemeEnd + 3);
    const hashIdx = rest.indexOf('#');
    const fragment = hashIdx !== -1 ? rest.slice(hashIdx + 1) : '';
    const beforeHash = hashIdx !== -1 ? rest.slice(0, hashIdx) : rest;
    const queryIdx = beforeHash.indexOf('?');
    const rawQuery = queryIdx !== -1 ? beforeHash.slice(queryIdx + 1) : '';
    const authority = queryIdx !== -1 ? beforeHash.slice(0, queryIdx) : beforeHash;

    const atIdx = authority.lastIndexOf('@');
    const userInfo = atIdx !== -1 ? safeDecodeComponent(authority.slice(0, atIdx)) : '';
    const hostPort = atIdx !== -1 ? authority.slice(atIdx + 1) : authority;

    let host = '';
    let portStr = '';
    if (hostPort.startsWith('[')) {
      const closeBracket = hostPort.indexOf(']');
      if (closeBracket === -1) return null;
      host = hostPort.slice(1, closeBracket);
      portStr = hostPort.slice(closeBracket + 1).replace(/^:/, '');
    } else {
      const colonIdx = hostPort.lastIndexOf(':');
      if (colonIdx === -1) return null;
      host = hostPort.slice(0, colonIdx);
      portStr = hostPort.slice(colonIdx + 1);
    }

    const port = Number(portStr);
    if (!isValidHost(host) || !Number.isInteger(port) || port < 1 || port > 65535) {
      return null;
    }
    if (protocol === 'vless' && !userInfo) return null;

    const name = fragment ? safeDecodeComponent(fragment) : `${host}:${port}`;
    const params = parseQueryParams(rawQuery);
    if (protocol !== 'vless' && userInfo) {
      params.password = userInfo;
    }

    return {
      uuid: userInfo,
      host,
      port,
      name,
      rawUri: uri,
      params,
      protocol,
    };
  } catch {
    return null;
  }
}

function parseVmess(uri: string): VlessProfile | null {
  try {
    const encoded = uri.slice(uri.indexOf('://') + 3).split('#')[0];
    const text = decodeBase64ToUtf8(encoded);
    if (!text) return null;
    const json = JSON.parse(text) as Record<string, unknown>;
    const str = (key: string) =>
      json[key] !== undefined && json[key] !== null ? String(json[key]) : '';

    const host = str('add');
    const port = Number(str('port'));
    if (!isValidHost(host) || !Number.isInteger(port) || port < 1 || port > 65535) {
      return null;
    }

    const uuid = str('id');
    const name = str('ps') || `${host}:${port}`;
    const hostHeader = str('host') || host;
    const params: Record<string, string> = {
      security: str('tls') || 'none',
      type: str('net') || 'tcp',
      path: str('path') || '/',
      host: hostHeader,
      sni: str('sni') || hostHeader,
      cipher: str('scy') || 'auto',
    };
    return {
      uuid,
      host,
      port,
      name,
      rawUri: uri,
      params,
      protocol: 'vmess',
    };
  } catch {
    return null;
  }
}

function parseShadowsocks(uri: string): VlessProfile | null {
  try {
    const rest = uri.slice(uri.indexOf('://') + 3);
    const hashIdx = rest.indexOf('#');
    const fragment = hashIdx !== -1 ? safeDecodeComponent(rest.slice(hashIdx + 1)) : '';
    const beforeHash = hashIdx !== -1 ? rest.slice(0, hashIdx) : rest;
    const beforeQuery = beforeHash.split('?')[0];

    const atIdx = beforeQuery.lastIndexOf('@');
    if (atIdx === -1) return null;
    const credsEncoded = beforeQuery.slice(0, atIdx);
    const hostPort = beforeQuery.slice(atIdx + 1);

    let decoded = decodeBase64ToUtf8(credsEncoded);
    if (!decoded || !decoded.includes(':')) {
      decoded = safeDecodeComponent(credsEncoded);
    }
    const sep = decoded.indexOf(':');
    if (sep <= 0) return null;
    const method = decoded.slice(0, sep);
    const password = decoded.slice(sep + 1);
    if (!method || !password) return null;

    let host = '';
    let portStr = '';
    if (hostPort.startsWith('[')) {
      const closeBracket = hostPort.indexOf(']');
      if (closeBracket === -1) return null;
      host = hostPort.slice(1, closeBracket);
      portStr = hostPort.slice(closeBracket + 1).replace(/^:/, '');
    } else {
      const colonIdx = hostPort.lastIndexOf(':');
      if (colonIdx === -1) return null;
      host = hostPort.slice(0, colonIdx);
      portStr = hostPort.slice(colonIdx + 1);
    }
    const port = Number(portStr);
    if (!isValidHost(host) || !Number.isInteger(port) || port < 1 || port > 65535) {
      return null;
    }

    return {
      uuid: password,
      host,
      port,
      name: fragment || host,
      rawUri: uri,
      params: { method, password },
      protocol: 'shadowsocks',
    };
  } catch {
    return null;
  }
}

export function parseProxyUri(uri: string): VlessProfile | null {
  const trimmed = uri.trim();
  const lower = trimmed.toLowerCase();
  if (lower.startsWith('vless://')) return parseStandard(trimmed, 'vless');
  if (lower.startsWith('trojan://')) return parseStandard(trimmed, 'trojan');
  if (lower.startsWith('hysteria2://') || lower.startsWith('hy2://')) {
    return parseStandard(trimmed, 'hysteria2');
  }
  if (lower.startsWith('hysteria://')) return parseStandard(trimmed, 'hysteria');
  if (lower.startsWith('vmess://')) return parseVmess(trimmed);
  if (lower.startsWith('ss://')) return parseShadowsocks(trimmed);
  return null;
}

export function parseUserInfoHeader(header: string | null): SubscriptionUsage | null {
  if (!header || !header.trim()) return null;
  const values: Record<string, number> = {};
  for (const entry of header.split(';')) {
    const eq = entry.indexOf('=');
    if (eq === -1) continue;
    const key = entry.slice(0, eq).trim().toLowerCase();
    const num = Number(entry.slice(eq + 1).trim());
    if (Number.isFinite(num)) {
      values[key] = num;
    }
  }
  const hasAny = ['upload', 'download', 'total', 'expire'].some((k) => k in values);
  if (!hasAny) return null;

  const upload = Math.max(0, values.upload ?? 0);
  const download = Math.max(0, values.download ?? 0);
  const used = upload + download;
  const total = values.total && values.total > 0 ? values.total : null;
  let expiresAt: string | null = null;
  if (values.expire && values.expire > 0) {
    const d = new Date(values.expire * 1000);
    const pad = (n: number) => String(n).padStart(2, '0');
    expiresAt = `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`;
  }
  return { uploadBytes: upload, downloadBytes: download, usedBytes: used, totalBytes: total, expiresAt };
}

export function decodeSubscriptionPayload(payload: string): string {
  const trimmed = payload.trim();
  if (trimmed.startsWith('{') || trimmed.includes('://')) return trimmed;
  const compact = trimmed.replace(/\s+/g, '');
  if (compact.length < 8) return trimmed;
  const decoded = decodeBase64ToUtf8(compact);
  if (decoded && /[a-zA-Z0-9]/.test(decoded)) {
    return decoded;
  }
  return trimmed;
}

function collectJsonStrings(value: unknown, candidates: Set<string>): void {
  if (!value) return;
  if (typeof value === 'string') {
    if (value.includes('://')) {
      for (const c of extractCandidates(value)) candidates.add(c);
    }
  } else if (Array.isArray(value)) {
    for (const child of value) collectJsonStrings(child, candidates);
  } else if (typeof value === 'object') {
    for (const child of Object.values(value as Record<string, unknown>)) {
      collectJsonStrings(child, candidates);
    }
  }
}

export function extractCandidates(payload: string): string[] {
  const candidates = new Set<string>();
  const uriPattern = /(?:vless|vmess|trojan|hysteria2?|hy2|ss):\/\/[^\s"'<>]+/gi;
  const matches = payload.match(uriPattern);
  if (matches) {
    for (const m of matches) {
      candidates.add(m.replace(/[,;)\]}]+$/, ''));
    }
  }
  for (const rawLine of payload.split(/\r?\n/)) {
    const line = rawLine.trim();
    const l = line.toLowerCase();
    if (
      l.startsWith('vless://') ||
      l.startsWith('vmess://') ||
      l.startsWith('trojan://') ||
      l.startsWith('hysteria://') ||
      l.startsWith('hysteria2://') ||
      l.startsWith('hy2://') ||
      l.startsWith('ss://')
    ) {
      candidates.add(line);
    }
  }
  try {
    const parsed = JSON.parse(payload);
    collectJsonStrings(parsed, candidates);
  } catch {
    // not JSON
  }
  return Array.from(candidates);
}

export function subscriptionCandidateCount(payload: string): number {
  const trimmed = payload.trim();
  const decoded = decodeSubscriptionPayload(trimmed);
  const all = new Set([...extractCandidates(trimmed), ...extractCandidates(decoded)]);
  return all.size;
}

export function buildProtocolLabel(profile: VlessProfile): string {
  const proto =
    profile.protocol === 'hysteria2' ? 'HYSTERIA2' : profile.protocol.toUpperCase();
  const params = profile.params;
  const rawType = params.type?.toUpperCase() || '';
  const transport = rawType && rawType !== 'TCP' ? rawType : null;
  const secRaw = params.security?.toLowerCase() || '';
  let security: string | null = null;
  if (secRaw === 'reality') security = 'REALITY';
  else if (secRaw === 'tls') security = 'TLS';
  else if (!secRaw || secRaw === 'none') {
    security = profile.protocol.startsWith('hysteria') ? 'TLS' : null;
  } else {
    security = params.security.toUpperCase();
  }
  const parts: string[] = [proto];
  if (profile.protocol.startsWith('hysteria')) parts.push('HYSTERIA');
  if (transport) parts.push(transport);
  if (security) parts.push(security);
  if (profile.protocol === 'vmess' || profile.protocol.startsWith('hysteria')) {
    parts.push('JSON');
  }
  return parts.join(' | ');
}

function serverNameParts(rawName: string): {
  flag: string | null;
  countryCode: string | null;
  name: string;
} {
  const name = rawName.trim() || 'Сервер';
  const lower = name.toLowerCase();
  const countryMap: Array<[string, string, string]> = [
    ['франц', 'FR', '🇫🇷'],
    ['france', 'FR', '🇫🇷'],
    ['герман', 'DE', '🇩🇪'],
    ['germany', 'DE', '🇩🇪'],
    ['сша', 'US', '🇺🇸'],
    ['usa', 'US', '🇺🇸'],
    ['united states', 'US', '🇺🇸'],
    ['нидерланд', 'NL', '🇳🇱'],
    ['nether', 'NL', '🇳🇱'],
    ['пол', 'PL', '🇵🇱'],
    ['poland', 'PL', '🇵🇱'],
    ['росси', 'RU', '🇷🇺'],
    ['russia', 'RU', '🇷🇺'],
    ['финлянд', 'FI', '🇫🇮'],
    ['finland', 'FI', '🇫🇮'],
    ['швец', 'SE', '🇸🇪'],
    ['sweden', 'SE', '🇸🇪'],
    ['великобрит', 'GB', '🇬🇧'],
    ['united kingdom', 'GB', '🇬🇧'],
    ['турци', 'TR', '🇹🇷'],
    ['turkey', 'TR', '🇹🇷'],
    ['япон', 'JP', '🇯🇵'],
    ['japan', 'JP', '🇯🇵'],
    ['сингапур', 'SG', '🇸🇬'],
    ['singapore', 'SG', '🇸🇬'],
  ];
  for (const [needle, code, flag] of countryMap) {
    if (lower.includes(needle)) {
      return { flag, countryCode: code, name };
    }
  }
  // Check regional indicator emoji pair
  const codePoints = Array.from(name).map((ch) => ch.codePointAt(0) ?? 0);
  for (let i = 0; i < codePoints.length - 1; i++) {
    const a = codePoints[i];
    const b = codePoints[i + 1];
    if (a >= 0x1f1e6 && a <= 0x1f1ff && b >= 0x1f1e6 && b <= 0x1f1ff) {
      const flag = String.fromCodePoint(a) + String.fromCodePoint(b);
      const code =
        String.fromCharCode(a - 0x1f1e6 + 65) +
        String.fromCharCode(b - 0x1f1e6 + 65);
      return { flag, countryCode: code, name };
    }
  }
  if (lower.includes('auto') || lower.includes('авто')) {
    return { flag: '🔵', countryCode: null, name: 'Автовыбор' };
  }
  return { flag: null, countryCode: null, name };
}

function stableHash16(input: string): string {
  // Fast deterministic SHA-like 64-bit hex fingerprint for synchronous server IDs
  let h1 = 0xdeadbeef ^ input.length;
  let h2 = 0x41c6ce57 ^ input.length;
  for (let i = 0; i < input.length; i++) {
    const ch = input.charCodeAt(i);
    h1 = Math.imul(h1 ^ ch, 2654435761);
    h2 = Math.imul(h2 ^ ch, 1597334677);
  }
  h1 =
    Math.imul(h1 ^ (h1 >>> 16), 2246822507) ^
    Math.imul(h2 ^ (h2 >>> 13), 3266489909);
  h2 =
    Math.imul(h2 ^ (h2 >>> 16), 2246822507) ^
    Math.imul(h1 ^ (h1 >>> 13), 3266489909);
  return (h2 >>> 0).toString(16).padStart(8, '0') + (h1 >>> 0).toString(16).padStart(8, '0');
}

export function decodeAndParseSubscription(payload: string): ServerItem[] {
  const trimmed = payload.trim();
  const decoded = decodeSubscriptionPayload(trimmed);
  const candidates = Array.from(
    new Set([...extractCandidates(trimmed), ...extractCandidates(decoded)])
  );
  const seen = new Set<string>();
  const result: ServerItem[] = [];

  for (const candidate of candidates) {
    if (seen.has(candidate)) continue;
    const profile = parseProxyUri(candidate);
    if (!profile) continue;
    seen.add(candidate);
    const { flag, countryCode, name } = serverNameParts(profile.name);
    result.push({
      id: stableHash16(candidate),
      name,
      countryCode,
      flagEmoji: flag,
      protocolLabel: buildProtocolLabel(profile),
      host: profile.host,
      port: profile.port,
      rawConfig: candidate,
      pingMs: null,
      isFavorite: false,
    });
  }
  return result;
}
