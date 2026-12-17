import crypto from 'node:crypto';

/**
 * Byte-for-byte compatible with composeApp's Export.kt + RouteCrypto:
 *   prefix   = "BAKI-BACKUP-1:"
 *   key      = SHA-256(UTF-8(passphrase))
 *   envelope = "RT1" | ivLen (1 byte = 12) | iv (12 bytes) | ciphertext | authTag (16 bytes)
 *   output   = prefix + base64(envelope)
 *
 * Any .bakienc file written by baki-server can be restored directly via
 * Baki -> Settings -> Restore backup on Android or Desktop.
 */
export const ENCRYPTED_BACKUP_PREFIX = 'BAKI-BACKUP-1:';
const MAGIC = Buffer.from('RT1', 'utf8');

function deriveKey(passphrase) {
  const secret = String(passphrase || '');
  if (!secret.trim()) throw new Error('backup passphrase must not be blank');
  return crypto.createHash('sha256').update(secret, 'utf8').digest();
}

export function encryptBackup(plainJson, passphrase) {
  const key = deriveKey(passphrase);
  const iv = crypto.randomBytes(12);
  const cipher = crypto.createCipheriv('aes-256-gcm', key, iv);
  const ciphertext = Buffer.concat([cipher.update(String(plainJson), 'utf8'), cipher.final()]);
  const tag = cipher.getAuthTag();
  const envelope = Buffer.concat([MAGIC, Buffer.from([iv.length]), iv, ciphertext, tag]);
  return ENCRYPTED_BACKUP_PREFIX + envelope.toString('base64');
}

export function decryptBackup(encoded, passphrase) {
  const trimmed = String(encoded || '').trimStart();
  if (!trimmed.startsWith(ENCRYPTED_BACKUP_PREFIX)) {
    throw new Error('not a BAKI-BACKUP-1 envelope');
  }
  const envelope = Buffer.from(trimmed.slice(ENCRYPTED_BACKUP_PREFIX.length), 'base64');
  if (envelope.length < MAGIC.length + 1 + 12 + 16) {
    throw new Error('truncated encrypted backup');
  }
  if (!envelope.subarray(0, MAGIC.length).equals(MAGIC)) {
    throw new Error('invalid RT1 magic');
  }
  const ivLen = envelope[MAGIC.length];
  if (ivLen <= 0 || envelope.length < MAGIC.length + 1 + ivLen + 16) {
    throw new Error('invalid IV length');
  }
  const ivStart = MAGIC.length + 1;
  const iv = envelope.subarray(ivStart, ivStart + ivLen);
  const body = envelope.subarray(ivStart + ivLen);
  const ciphertext = body.subarray(0, body.length - 16);
  const tag = body.subarray(body.length - 16);
  const key = deriveKey(passphrase);
  const decipher = crypto.createDecipheriv('aes-256-gcm', key, iv);
  decipher.setAuthTag(tag);
  return Buffer.concat([decipher.update(ciphertext), decipher.final()]).toString('utf8');
}
