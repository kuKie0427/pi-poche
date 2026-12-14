import test from 'node:test';
import assert from 'node:assert/strict';
import {
  generateX25519KeyPair,
  deriveSharedAesKey,
  encryptEnvelope,
  decryptEnvelope,
} from '../src/e2ee.js';

test('X25519 key agreement and AES-256-GCM envelope roundtrip', () => {
  const hostKeys = generateX25519KeyPair();
  const phoneKeys = generateX25519KeyPair();

  const hostShared = deriveSharedAesKey(hostKeys.privateKeyPkcs8Base64, phoneKeys.publicKeySpkiBase64);
  const phoneShared = deriveSharedAesKey(phoneKeys.privateKeyPkcs8Base64, hostKeys.publicKeySpkiBase64);

  assert.equal(hostShared.length, 32);
  assert.deepEqual(hostShared, phoneShared);

  const payload = { type: 'session_prompt', message: '你好 pi-pocket', seq: 42 };
  const envelope = encryptEnvelope(hostShared, payload, 42);
  assert.equal(envelope.v, 1);
  assert.equal(envelope.seq, 42);

  const decrypted = decryptEnvelope<typeof payload>(phoneShared, envelope);
  assert.deepEqual(decrypted, payload);
});

test('AES-256-GCM rejects tampered ciphertext', () => {
  const a = generateX25519KeyPair();
  const b = generateX25519KeyPair();
  const key = deriveSharedAesKey(a.privateKeyPkcs8Base64, b.publicKeySpkiBase64);
  const env = encryptEnvelope(key, { hello: 'world' }, 1);
  const tamperedBuf = Buffer.from(env.data, 'base64');
  tamperedBuf[0] ^= 0xff;
  const tampered = { ...env, data: tamperedBuf.toString('base64') };

  assert.throws(() => decryptEnvelope(key, tampered));
});
