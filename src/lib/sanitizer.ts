export function sanitizeText(value: string): string {
  let clean = value;
  clean = clean.replace(
    /(vless|vmess|trojan|ss|hysteria2?):\/\/[^\s]+/gi,
    '$1://[hidden]'
  );
  clean = clean.replace(
    /(uuid|password|secret|subscription)["'=:\s]+[^\s,&]+/gi,
    '$1=[hidden]'
  );
  clean = clean.replace(/\b(?:\d{1,3}\.){3}\d{1,3}\b/g, '[ip-hidden]');
  clean = clean.replace(/[\w.-]+@[\w.-]+/g, '[email-hidden]');
  return clean;
}

export function normalizeCidrForRoute(value: string): string | null {
  const trimmed = value.trim();
  const slashIdx = trimmed.indexOf('/');
  if (slashIdx <= 0) return null;
  const address = trimmed.slice(0, slashIdx);
  const prefixStr = trimmed.slice(slashIdx + 1);
  if (!/^\d+$/.test(prefixStr)) return null;
  const prefix = Number(prefixStr);
  if (!Number.isInteger(prefix)) return null;

  if (address.includes(':')) {
    if (prefix < 0 || prefix > 128) return null;
    if (!/^[0-9a-fA-F:]+$/.test(address)) return null;
    return `${address}/${prefix}`;
  }

  if (prefix < 0 || prefix > 32) return null;
  const parts = address.split('.');
  if (parts.length !== 4) return null;
  const allValid = parts.every((part) => {
    if (!/^\d+$/.test(part)) return false;
    const n = Number(part);
    return n >= 0 && n <= 255;
  });
  return allValid ? `${address}/${prefix}` : null;
}
