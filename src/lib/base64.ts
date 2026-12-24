export function decodeBase64ToBytes(value: string): Uint8Array | null {
  try {
    const compact = value.replace(/\s+/g, '');
    if (!compact) return null;
    const normalized = compact.replace(/-/g, '+').replace(/_/g, '/');
    const padLen = normalized.length % 4 === 0 ? 0 : 4 - (normalized.length % 4);
    const padded = normalized + '='.repeat(padLen);
    const binary = atob(padded);
    const bytes = new Uint8Array(binary.length);
    for (let i = 0; i < binary.length; i++) {
      bytes[i] = binary.charCodeAt(i);
    }
    return bytes;
  } catch {
    return null;
  }
}

export function encodeBytesToBase64(bytes: Uint8Array): string {
  let binary = '';
  const chunkSize = 0x8000;
  for (let i = 0; i < bytes.length; i += chunkSize) {
    binary += String.fromCharCode(...bytes.subarray(i, i + chunkSize));
  }
  return btoa(binary);
}

export function encodeUtf8ToBase64Url(value: string): string {
  const bytes = new TextEncoder().encode(value);
  return encodeBytesToBase64(bytes)
    .replace(/\+/g, '-')
    .replace(/\//g, '_')
    .replace(/=+$/, '');
}

export function decodeBase64ToUtf8(value: string): string | null {
  const bytes = decodeBase64ToBytes(value);
  if (!bytes) return null;
  try {
    return new TextDecoder('utf-8', { fatal: false }).decode(bytes);
  } catch {
    return null;
  }
}

export function decodeDeepLinkPayload(payload: string): string | null {
  if (!payload.trim()) return null;
  return decodeBase64ToUtf8(payload)?.trim() || null;
}
