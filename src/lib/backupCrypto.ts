import { decodeBase64ToBytes, encodeBytesToBase64 } from './base64';

const FORMAT = 'goblin-encrypted-backup-v1';
const ITERATIONS = 210_000;
const MIN_ITERATIONS = 100_000;
const MAX_ITERATIONS = 500_000;
const SALT_LENGTH_BYTES = 16;
const IV_LENGTH_BYTES = 12;
const MAX_CIPHERTEXT_BYTES = 50 * 1024 * 1024;

export function isEncryptedBackup(value: string): boolean {
  try {
    const parsed = JSON.parse(value) as Record<string, unknown>;
    return parsed?.format === FORMAT;
  } catch {
    return false;
  }
}

async function deriveAesKey(
  password: string,
  salt: Uint8Array,
  iterations: number,
  usage: KeyUsage[]
): Promise<CryptoKey> {
  const passwordBytes = new TextEncoder().encode(password);
  const keyMaterial = await crypto.subtle.importKey(
    'raw',
    passwordBytes,
    'PBKDF2',
    false,
    ['deriveKey']
  );
  return crypto.subtle.deriveKey(
    {
      name: 'PBKDF2',
      salt: salt as BufferSource,
      iterations,
      hash: 'SHA-256',
    },
    keyMaterial,
    { name: 'AES-GCM', length: 256 },
    false,
    usage
  );
}

export async function encryptBackup(
  plainText: string,
  password: string
): Promise<string> {
  if (password.length < 8) {
    throw new Error('Backup password must contain at least 8 characters');
  }
  const salt = crypto.getRandomValues(new Uint8Array(SALT_LENGTH_BYTES));
  const iv = crypto.getRandomValues(new Uint8Array(IV_LENGTH_BYTES));
  const key = await deriveAesKey(password, salt, ITERATIONS, ['encrypt']);
  const encoded = new TextEncoder().encode(plainText);
  const ciphertext = new Uint8Array(
    await crypto.subtle.encrypt({ name: 'AES-GCM', iv }, key, encoded)
  );
  return JSON.stringify({
    format: FORMAT,
    kdf: 'PBKDF2WithHmacSHA256',
    iterations: ITERATIONS,
    salt: encodeBytesToBase64(salt),
    iv: encodeBytesToBase64(iv),
    ciphertext: encodeBytesToBase64(ciphertext),
  });
}

export async function decryptBackup(
  envelope: string,
  password: string
): Promise<string> {
  const root = JSON.parse(envelope) as Record<string, unknown>;
  if (root.format !== FORMAT) {
    throw new Error('Unsupported encrypted backup format');
  }
  if (root.kdf !== 'PBKDF2WithHmacSHA256') {
    throw new Error('Unsupported backup KDF');
  }
  const iterations = Number(root.iterations ?? -1);
  if (
    !Number.isInteger(iterations) ||
    iterations < MIN_ITERATIONS ||
    iterations > MAX_ITERATIONS
  ) {
    throw new Error('Invalid backup KDF parameters');
  }
  const salt = decodeBase64ToBytes(String(root.salt ?? ''));
  const iv = decodeBase64ToBytes(String(root.iv ?? ''));
  const ciphertext = decodeBase64ToBytes(String(root.ciphertext ?? ''));
  if (!salt || !iv || !ciphertext) {
    throw new Error('Invalid encrypted backup encoding');
  }
  if (ciphertext.length > MAX_CIPHERTEXT_BYTES) {
    throw new Error('Encrypted backup is too large');
  }
  if (salt.length !== SALT_LENGTH_BYTES || iv.length !== IV_LENGTH_BYTES) {
    throw new Error('Invalid encrypted backup parameters');
  }
  const key = await deriveAesKey(password, salt, iterations, ['decrypt']);
  const plainBuffer = await crypto.subtle.decrypt(
    { name: 'AES-GCM', iv: iv as BufferSource },
    key,
    ciphertext as BufferSource
  );
  return new TextDecoder('utf-8').decode(plainBuffer);
}
