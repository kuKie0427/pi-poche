import test from 'node:test';
import assert from 'node:assert/strict';
import WebSocket from 'ws';
import {
  generateX25519KeyPair,
  deriveSharedAesKey,
  encryptEnvelope,
  decryptEnvelope,
  type RelayWireMessage,
} from '@pi-pocket/shared';
import { startRelayServer } from '../src/server.js';

function nextMsg(ws: WebSocket): Promise<RelayWireMessage> {
  return new Promise((resolve, reject) => {
    ws.once('message', (raw) => resolve(JSON.parse(raw.toString()) as RelayWireMessage));
    ws.once('error', reject);
  });
}

test('relay routes E2EE envelopes between host and client and rejects wrong token', async () => {
  const relay = await startRelayServer({ port: 0, host: '127.0.0.1' });
  try {
    const url = `ws://127.0.0.1:${relay.port}`;
    const hostWs = new WebSocket(url);
    await new Promise((r) => hostWs.once('open', r));
    hostWs.send(JSON.stringify({ type: 'register', role: 'host', hostId: 'mbp-1', peerId: 'host', roomToken: 'secret-123' }));
    const hostReg = await nextMsg(hostWs);
    assert.equal(hostReg.type, 'registered');

    // Wrong token should be rejected
    const badWs = new WebSocket(url);
    await new Promise((r) => badWs.once('open', r));
    badWs.send(JSON.stringify({ type: 'register', role: 'client', hostId: 'mbp-1', peerId: 'intruder', roomToken: 'wrong' }));
    const badErr = await nextMsg(badWs);
    assert.equal(badErr.type, 'error');
    badWs.close();

    // Legit client registers
    const clientWs = new WebSocket(url);
    await new Promise((r) => clientWs.once('open', r));
    const hostPeerNotifPromise = nextMsg(hostWs);
    clientWs.send(JSON.stringify({ type: 'register', role: 'client', hostId: 'mbp-1', peerId: 'pixel-9', roomToken: 'secret-123' }));
    const clientReg = await nextMsg(clientWs);
    assert.equal(clientReg.type, 'registered');
    const peerNotif = await hostPeerNotifPromise;
    assert.equal(peerNotif.type, 'peer_status');

    // End-to-end encrypted forward
    const hostKeys = generateX25519KeyPair();
    const clientKeys = generateX25519KeyPair();
    const key = deriveSharedAesKey(clientKeys.privateKeyPkcs8Base64, hostKeys.publicKeySpkiBase64);
    const env = encryptEnvelope(key, { type: 'fs_list', path: '/Users' }, 7);

    const hostRecvPromise = nextMsg(hostWs);
    clientWs.send(JSON.stringify({ type: 'forward', hostId: 'mbp-1', fromPeerId: 'pixel-9', envelope: env }));
    const forwarded = await hostRecvPromise;
    assert.equal(forwarded.type, 'forward');
    if (forwarded.type === 'forward') {
      const hostKey = deriveSharedAesKey(hostKeys.privateKeyPkcs8Base64, clientKeys.publicKeySpkiBase64);
      const plain = decryptEnvelope<{ type: string; path: string }>(hostKey, forwarded.envelope);
      assert.deepEqual(plain, { type: 'fs_list', path: '/Users' });
    }

    hostWs.close();
    clientWs.close();
  } finally {
    await relay.close();
  }
});
