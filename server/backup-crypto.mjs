import crypto from 'node:crypto';

/**
 * Byte-for-byte compatible with composeApp's Export.kt + RouteCrypto:
 *
 * v2 (default for all new backups):
 *   prefix   = "BAKI-BACKUP-2:"
 *   key      = PBKDF2-HMAC-SHA256(UTF-8(passphrase), salt, iterations=210000, keyLen=32)
 *   envelope = "BK2" | saltLen (1B = 16) | salt (16B) | iterations (4B BE uint32)
 *            | ivLen (1B = 12) | iv (12B) | ciphertext | authTag (16B)
 *
 * v1 (legacy decrypt-only compatibility):
 *   prefix   = "BAKI-BACKUP-1:"
 *   key      = SHA-256(UTF-8(passphrase))
 *   envelope = "RT1" | ivLen (1B = 12) | iv (12B) | ciphertext | authTag (16B)
 */
export const ENCRYPTED_BACKUP_PREFIX_V1 = 'BAKI-BACKUP-1:';
export const ENCRYPTED_BACKUP_PREFIX = 'BAKI-BACKUP-2:';
const MAGIC_V1 = Buffer.from('RT1', 'utf8');
const MAGIC_V2 = Buffer.from('BK2', 'utf8');
const DEFAULT_SALT_LEN = 16;
const DEFAULT_ITERATIONS = 210_000;
const MIN_ITERATIONS = 10_000;
const MAX_ITERATIONS = 2_000_000;

function deriveKeyV1(passphrase) {
  const secret = String(passphrase || '');
  if (!secret.trim()) throw new Error('backup passphrase must not be blank');
  return crypto.createHash('sha256').update(secret, 'utf8').digest();
}

function deriveKeyV2(passphrase, salt, iterations) {
  const secret = String(passphrase || '');
  if (!secret.trim()) throw new Error('backup passphrase must not be blank');
  return crypto.pbkdf2Sync(Buffer.from(secret, 'utf8'), salt, iterations, 32, 'sha256');
}

export function encryptBackup(plainJson, passphrase) {
  const salt = crypto.randomBytes(DEFAULT_SALT_LEN);
  const iv = crypto.randomBytes(12);
  const key = deriveKeyV2(passphrase, salt, DEFAULT_ITERATIONS);
  const cipher = crypto.createCipheriv('aes-256-gcm', key, iv);
  const ciphertext = Buffer.concat([cipher.update(String(plainJson), 'utf8'), cipher.final()]);
  const tag = cipher.getAuthTag();
  const iterBuf = Buffer.alloc(4);
  iterBuf.writeUInt32BE(DEFAULT_ITERATIONS, 0);
  const envelope = Buffer.concat([
    MAGIC_V2,
    Buffer.from([salt.length]),
    salt,
    iterBuf,
    Buffer.from([iv.length]),
    iv,
    ciphertext,
    tag,
  ]);
  return ENCRYPTED_BACKUP_PREFIX + envelope.toString('base64');
}

/** Legacy v1 helper kept solely for backwards-compatibility round-trip tests. */
export function encryptBackupV1Legacy(plainJson, passphrase) {
  const key = deriveKeyV1(passphrase);
  const iv = crypto.randomBytes(12);
  const cipher = crypto.createCipheriv('aes-256-gcm', key, iv);
  const ciphertext = Buffer.concat([cipher.update(String(plainJson), 'utf8'), cipher.final()]);
  const tag = cipher.getAuthTag();
  const envelope = Buffer.concat([MAGIC_V1, Buffer.from([iv.length]), iv, ciphertext, tag]);
  return ENCRYPTED_BACKUP_PREFIX_V1 + envelope.toString('base64');
}

export function decryptBackup(encoded, passphrase) {
  const trimmed = String(encoded || '').trimStart();
  if (trimmed.startsWith(ENCRYPTED_BACKUP_PREFIX)) {
    const envelope = Buffer.from(trimmed.slice(ENCRYPTED_BACKUP_PREFIX.length), 'base64');
    if (envelope.length < MAGIC_V2.length + 1) throw new Error('truncated encrypted backup');
    if (!envelope.subarray(0, MAGIC_V2.length).equals(MAGIC_V2)) throw new Error('invalid BK2 magic');
    const saltLen = envelope[MAGIC_V2.length];
    if (saltLen < 8 || saltLen > 64) throw new Error('invalid salt length');
    const iterPos = MAGIC_V2.length + 1 + saltLen;
    if (envelope.length < iterPos + 5) throw new Error('truncated BK2 header');
    const salt = envelope.subarray(MAGIC_V2.length + 1, iterPos);
    const iterations = envelope.readUInt32BE(iterPos);
    if (iterations < MIN_ITERATIONS || iterations > MAX_ITERATIONS) throw new Error('invalid PBKDF2 iterations');
    const ivLen = envelope[iterPos + 4];
    const ivPos = iterPos + 5;
    if (ivLen <= 0 || envelope.length < ivPos + ivLen + 16) throw new Error('invalid IV length');
    const iv = envelope.subarray(ivPos, ivPos + ivLen);
    const body = envelope.subarray(ivPos + ivLen);
    const ciphertext = body.subarray(0, body.length - 16);
    const tag = body.subarray(body.length - 16);
    const key = deriveKeyV2(passphrase, salt, iterations);
    const decipher = crypto.createDecipheriv('aes-256-gcm', key, iv);
    decipher.setAuthTag(tag);
    return Buffer.concat([decipher.update(ciphertext), decipher.final()]).toString('utf8');
  }
  if (trimmed.startsWith(ENCRYPTED_BACKUP_PREFIX_V1)) {
    const envelope = Buffer.from(trimmed.slice(ENCRYPTED_BACKUP_PREFIX_V1.length), 'base64');
    if (envelope.length < MAGIC_V1.length + 1 + 12 + 16) {
      throw new Error('truncated encrypted backup');
    }
    if (!envelope.subarray(0, MAGIC_V1.length).equals(MAGIC_V1)) {
      throw new Error('invalid RT1 magic');
    }
    const ivLen = envelope[MAGIC_V1.length];
    if (ivLen <= 0 || envelope.length < MAGIC_V1.length + 1 + ivLen + 16) {
      throw new Error('invalid IV length');
    }
    const ivStart = MAGIC_V1.length + 1;
    const iv = envelope.subarray(ivStart, ivStart + ivLen);
    const body = envelope.subarray(ivStart + ivLen);
    const ciphertext = body.subarray(0, body.length - 16);
    const tag = body.subarray(body.length - 16);
    const key = deriveKeyV1(passphrase);
    const decipher = crypto.createDecipheriv('aes-256-gcm', key, iv);
    decipher.setAuthTag(tag);
    return Buffer.concat([decipher.update(ciphertext), decipher.final()]).toString('utf8');
  }
  throw new Error('not a BAKI-BACKUP-1 or BAKI-BACKUP-2 envelope');
}
