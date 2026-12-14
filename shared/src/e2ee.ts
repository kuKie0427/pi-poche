import crypto from 'node:crypto';

const AAD = Buffer.from('pi-pocket-v1', 'utf8');
const HKDF_INFO = Buffer.from('pi-pocket-e2ee-aes256gcm-v1', 'utf8');
const HKDF_SALT = Buffer.from('pi-pocket-salt-v1', 'utf8');

export interface X25519KeyPair {
  /** Base64-encoded SPKI DER public key (interoperable with Java/Android X509EncodedKeySpec) */
  publicKeySpkiBase64: string;
  /** Base64-encoded PKCS8 DER private key */
  privateKeyPkcs8Base64: string;
}

export interface EncryptedEnvelope {
  v: 1;
  /** Monotonic sequence number assigned by host daemon (0 for client->host control frames) */
  seq: number;
  /** Base64 12-byte GCM IV */
  iv: string;
  /** Base64 16-byte GCM auth tag */
  tag: string;
  /** Base64 ciphertext */
  data: string;
}

export function generateX25519KeyPair(): X25519KeyPair {
  const { publicKey, privateKey } = crypto.generateKeyPairSync('x25519', {
    publicKeyEncoding: { type: 'spki', format: 'der' },
    privateKeyEncoding: { type: 'pkcs8', format: 'der' },
  });
  return {
    publicKeySpkiBase64: publicKey.toString('base64'),
    privateKeyPkcs8Base64: privateKey.toString('base64'),
  };
}

export function deriveSharedAesKey(
  localPrivateKeyPkcs8Base64: string,
  remotePublicKeySpkiBase64: string,
): Buffer {
  const privKey = crypto.createPrivateKey({
    key: Buffer.from(localPrivateKeyPkcs8Base64, 'base64'),
    format: 'der',
    type: 'pkcs8',
  });
  const pubKey = crypto.createPublicKey({
    key: Buffer.from(remotePublicKeySpkiBase64, 'base64'),
    format: 'der',
    type: 'spki',
  });
  const sharedSecret = crypto.diffieHellman({ privateKey: privKey, publicKey: pubKey });
  const derived = crypto.hkdfSync('sha256', sharedSecret, HKDF_SALT, HKDF_INFO, 32);
  return Buffer.from(derived);
}

export function encryptEnvelope<T>(aesKey: Buffer, payload: T, seq = 0): EncryptedEnvelope {
  if (aesKey.length !== 32) {
    throw new Error('AES-256-GCM key must be 32 bytes');
  }
  const iv = crypto.randomBytes(12);
  const cipher = crypto.createCipheriv('aes-256-gcm', aesKey, iv);
  cipher.setAAD(AAD);
  const plaintext = Buffer.from(JSON.stringify(payload), 'utf8');
  const encrypted = Buffer.concat([cipher.update(plaintext), cipher.final()]);
  const tag = cipher.getAuthTag();
  return {
    v: 1,
    seq,
    iv: iv.toString('base64'),
    tag: tag.toString('base64'),
    data: encrypted.toString('base64'),
  };
}

export function decryptEnvelope<T = unknown>(aesKey: Buffer, envelope: EncryptedEnvelope): T {
  if (aesKey.length !== 32) {
    throw new Error('AES-256-GCM key must be 32 bytes');
  }
  if (envelope.v !== undefined && envelope.v !== 1) {
    throw new Error(`Unsupported envelope version: ${String(envelope.v)}`);
  }
  const iv = Buffer.from(envelope.iv, 'base64');
  const tag = Buffer.from(envelope.tag, 'base64');
  const ciphertext = Buffer.from(envelope.data, 'base64');
  const decipher = crypto.createDecipheriv('aes-256-gcm', aesKey, iv);
  decipher.setAAD(AAD);
  decipher.setAuthTag(tag);
  const decrypted = Buffer.concat([decipher.update(ciphertext), decipher.final()]);
  return JSON.parse(decrypted.toString('utf8')) as T;
}
