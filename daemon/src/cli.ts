#!/usr/bin/env node
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import WebSocket from 'ws';
import qrcode from 'qrcode-terminal';
import {
  deriveSharedAesKey,
  encryptEnvelope,
  decryptEnvelope,
  type ClientToHostMessage,
  type HostToClientMessage,
  type PairingPayload,
  type RelayWireMessage,
} from '@pi-pocket/shared';
import { getConfigDir, loadOrCreateConfig, saveConfig } from './config.js';
import { EventLog } from './event-log.js';
import {
  ChunkedUploadManager,
  forwardLocalHttpRequest,
  getWorkspaceChanges,
  listDirectory,
  readWorkspaceFile,
  searchWorkspaceFiles,
} from './workspace.js';
import {
  listLocalPiSessions,
  PiRpcManager,
  renameLocalPiSession,
  trashLocalPiSession,
} from './pi-manager.js';
import { installBackgroundService } from './service-installer.js';

const args = process.argv.slice(2);
const cmd = args[0] || 'start';

function getFlag(name: string): string | undefined {
  const idx = args.indexOf(name);
  return idx >= 0 ? args[idx + 1] : undefined;
}

if (cmd === 'init') {
  const relayUrl = getFlag('--relay');
  const config = loadOrCreateConfig(relayUrl);
  console.log('Initialized Pi Pocket Daemon config:');
  console.log(`  hostId:   ${config.hostId}`);
  console.log(`  hostName: ${config.hostName}`);
  console.log(`  relayUrl: ${config.relayUrl}`);
  process.exit(0);
}

if (cmd === 'pair') {
  const config = loadOrCreateConfig(getFlag('--relay'));
  const payload: PairingPayload = {
    v: 1,
    relayUrl: config.relayUrl,
    hostId: config.hostId,
    hostName: config.hostName,
    roomToken: config.roomToken,
    hostPublicKeySpkiBase64: config.keys.publicKeySpkiBase64,
  };
  const encoded = Buffer.from(JSON.stringify(payload), 'utf8').toString('base64url');
  console.log('\nScan this QR code in Pi Pocket Android App:\n');
  qrcode.generate(`pipocket://pair?d=${encoded}`, { small: true });
  console.log(`\nManual pairing URI:\npipocket://pair?d=${encoded}\n`);
  process.exit(0);
}

if (cmd === 'install-service') {
  const cliPath = fileURLToPath(import.meta.url);
  const serviceFile = installBackgroundService(cliPath);
  console.log(`Installed background service: ${serviceFile}`);
  process.exit(0);
}

if (cmd === 'start') {
  const config = loadOrCreateConfig(getFlag('--relay'));
  const eventLog = new EventLog(path.join(getConfigDir(), 'events.jsonl'));
  const uploads = new ChunkedUploadManager();

  let ws: WebSocket | null = null;
  const sharedKeys = new Map<string, Buffer>();

  function getClientKey(peerId: string): Buffer | null {
    if (sharedKeys.has(peerId)) return sharedKeys.get(peerId)!;
    const client = config.clients[peerId];
    if (!client) return null;
    const key = deriveSharedAesKey(config.keys.privateKeyPkcs8Base64, client.publicKeySpkiBase64);
    sharedKeys.set(peerId, key);
    return key;
  }

  function sendToPeer(peerId: string, msg: HostToClientMessage, persistSeq = true): void {
    const key = getClientKey(peerId);
    if (!key) return;
    const seq = persistSeq ? eventLog.append(msg).seq : eventLog.latestSeq;
    if (!ws || ws.readyState !== WebSocket.OPEN) return;
    const envelope = encryptEnvelope(key, msg, seq);
    const wire: RelayWireMessage = {
      type: 'forward',
      hostId: config.hostId,
      fromPeerId: 'host',
      toPeerId: peerId,
      envelope,
    };
    ws.send(JSON.stringify(wire));
  }

  function broadcastToClients(msg: HostToClientMessage): void {
    const entry = eventLog.append(msg);
    if (!ws || ws.readyState !== WebSocket.OPEN) return;
    for (const peerId of Object.keys(config.clients)) {
      const key = getClientKey(peerId);
      if (!key) continue;
      const envelope = encryptEnvelope(key, msg, entry.seq);
      ws.send(
        JSON.stringify({
          type: 'forward',
          hostId: config.hostId,
          fromPeerId: 'host',
          toPeerId: peerId,
          envelope,
        } satisfies RelayWireMessage),
      );
    }
  }

  const piManager = new PiRpcManager((event) => broadcastToClients(event));

  async function handleClientMessage(peerId: string, msg: ClientToHostMessage): Promise<void> {
    try {
      switch (msg.type) {
        case 'sync_since': {
          const missed = eventLog.since(msg.lastSeq);
          const key = getClientKey(peerId);
          if (key && ws && ws.readyState === WebSocket.OPEN) {
            for (const item of missed) {
              const envelope = encryptEnvelope(key, item.payload, item.seq);
              ws.send(
                JSON.stringify({
                  type: 'forward',
                  hostId: config.hostId,
                  fromPeerId: 'host',
                  toPeerId: peerId,
                  envelope,
                } satisfies RelayWireMessage),
              );
            }
          }
          sendToPeer(
            peerId,
            { replyTo: msg.id, type: 'sync_complete', latestSeq: eventLog.latestSeq, replayedCount: missed.length },
            false,
          );
          break;
        }
        case 'fs_list': {
          const res = await listDirectory(msg.path);
          sendToPeer(peerId, { replyTo: msg.id, type: 'fs_list_result', ...res }, false);
          break;
        }
        case 'fs_read_file': {
          const res = await readWorkspaceFile(msg.workspacePath, msg.relativePath, msg.maxLines);
          sendToPeer(peerId, { replyTo: msg.id, type: 'fs_read_file_result', ...res }, false);
          break;
        }
        case 'fs_search_files': {
          const files = await searchWorkspaceFiles(msg.workspacePath, msg.query, msg.limit);
          sendToPeer(peerId, { replyTo: msg.id, type: 'fs_search_files_result', workspacePath: msg.workspacePath, files }, false);
          break;
        }
        case 'sessions_list': {
          const sessions = listLocalPiSessions(msg.workspacePath, piManager.getActiveSessionIds());
          sendToPeer(peerId, { replyTo: msg.id, type: 'sessions_list_result', workspacePath: msg.workspacePath, sessions }, false);
          break;
        }
        case 'session_create':
        case 'session_open': {
          const res = await piManager.openOrCreateSession(
            msg.type === 'session_create'
              ? { workspacePath: msg.workspacePath, model: msg.model, thinkingLevel: msg.thinkingLevel, name: msg.name }
              : { workspacePath: msg.workspacePath, sessionId: msg.sessionId, sessionFile: msg.sessionFile },
          );
          sendToPeer(peerId, { replyTo: msg.id, type: 'session_ready', ...res }, false);
          break;
        }
        case 'session_rename': {
          await piManager.setSessionName(msg.sessionId, msg.title);
          renameLocalPiSession(msg.workspacePath, msg.sessionId, msg.title, msg.sessionFile);
          const sessions = listLocalPiSessions(msg.workspacePath, piManager.getActiveSessionIds());
          sendToPeer(peerId, { replyTo: msg.id, type: 'sessions_list_result', workspacePath: msg.workspacePath, sessions }, false);
          break;
        }
        case 'session_delete': {
          await piManager.closeSession(msg.sessionId);
          trashLocalPiSession(msg.workspacePath, msg.sessionId, msg.sessionFile);
          const sessions = listLocalPiSessions(msg.workspacePath, piManager.getActiveSessionIds());
          sendToPeer(peerId, { replyTo: msg.id, type: 'sessions_list_result', workspacePath: msg.workspacePath, sessions }, false);
          break;
        }
        case 'session_prompt':
          await piManager.sendPrompt(msg.sessionId, msg.message, msg.images, msg.streamingBehavior);
          break;
        case 'session_abort':
          await piManager.abort(msg.sessionId);
          break;
        case 'session_set_model':
          await piManager.setModel(msg.sessionId, msg.provider, msg.modelId);
          break;
        case 'session_set_thinking':
          await piManager.setThinking(msg.sessionId, msg.level);
          break;
        case 'session_set_approval_gate':
          piManager.setApprovalGate(msg.sessionId, msg.enabled);
          break;
        case 'approval_response':
          piManager.respondApproval(msg.sessionId, msg.requestId, msg.confirmed);
          break;
        case 'extension_ui_response':
          piManager.respondExtensionUi(msg.sessionId, msg.requestId, {
            value: msg.value,
            confirmed: msg.confirmed,
            cancelled: msg.cancelled,
          });
          break;
        case 'session_fork':
          await piManager.fork(msg.sessionId, msg.entryId);
          break;
        case 'session_get_changes': {
          const res = await getWorkspaceChanges(msg.workspacePath);
          sendToPeer(peerId, { replyTo: msg.id, type: 'session_changes_result', workspacePath: msg.workspacePath, ...res }, false);
          break;
        }
        case 'upload_chunk': {
          const res = uploads.handleChunk(msg);
          sendToPeer(
            peerId,
            {
              replyTo: msg.id,
              type: 'upload_ack',
              uploadId: msg.uploadId,
              chunkIndex: msg.chunkIndex,
              completed: res.completed,
              remoteRelativePath: res.remoteRelativePath,
            },
            false,
          );
          break;
        }
        case 'http_tunnel_request': {
          const res = await forwardLocalHttpRequest(msg);
          sendToPeer(peerId, { replyTo: msg.id, type: 'http_tunnel_response', tunnelId: msg.tunnelId, ...res }, false);
          break;
        }
      }
    } catch (err) {
      sendToPeer(
        peerId,
        { replyTo: msg.id, type: 'error', code: 'daemon_error', message: err instanceof Error ? err.message : String(err) },
        false,
      );
    }
  }

  let reconnectMs = 1500;
  function connectRelay(): void {
    console.log(`[pi-pocket-daemon] connecting to ${config.relayUrl} as ${config.hostId}...`);
    ws = new WebSocket(config.relayUrl);

    ws.on('open', () => {
      reconnectMs = 1500;
      ws?.send(
        JSON.stringify({
          type: 'register',
          role: 'host',
          hostId: config.hostId,
          peerId: 'host',
          roomToken: config.roomToken,
        } satisfies RelayWireMessage),
      );
    });

    ws.on('message', (raw) => {
      let wire: RelayWireMessage;
      try {
        wire = JSON.parse(raw.toString()) as RelayWireMessage;
      } catch {
        return;
      }
      if (wire.type === 'registered') {
        console.log(`[pi-pocket-daemon] registered on relay (peers online: ${wire.peersOnline.length})`);
        return;
      }
      if (wire.type === 'peer_status') {
        console.log(`[pi-pocket-daemon] peer_status ${wire.peerId} role=${wire.role} online=${wire.online} hasPubKey=${Boolean(wire.publicKeySpkiBase64)}`);
      }
      if (wire.type === 'peer_status' && wire.role === 'client' && wire.online && wire.publicKeySpkiBase64) {
        if (!config.clients[wire.peerId] || config.clients[wire.peerId].publicKeySpkiBase64 !== wire.publicKeySpkiBase64) {
          config.clients[wire.peerId] = {
            peerId: wire.peerId,
            name: wire.peerId,
            publicKeySpkiBase64: wire.publicKeySpkiBase64,
            pairedAt: Date.now(),
          };
          saveConfig(config);
          sharedKeys.delete(wire.peerId);
          console.log(`[pi-pocket-daemon] paired client ${wire.peerId} via room-authenticated X25519 key`);
        }
        return;
      }
      if (wire.type === 'forward') {
        // Auto-trust first-time client public key if sent in unencrypted bootstrap? No: clients pair via QR + register key.
        const key = getClientKey(wire.fromPeerId);
        if (!key) {
          // Support initial client public key registration envelope check
          console.warn(`[pi-pocket-daemon] unknown peer ${wire.fromPeerId}; pair client key first`);
          return;
        }
        try {
          const decrypted = decryptEnvelope<ClientToHostMessage>(key, wire.envelope);
          void handleClientMessage(wire.fromPeerId, decrypted);
        } catch (err) {
          console.error('[pi-pocket-daemon] failed to decrypt message:', err);
        }
      }
    });

    ws.on('close', () => {
      console.log(`[pi-pocket-daemon] disconnected, reconnecting in ${reconnectMs}ms...`);
      setTimeout(connectRelay, reconnectMs);
      reconnectMs = Math.min(reconnectMs * 2, 30_000);
    });

    ws.on('error', (err) => {
      console.error('[pi-pocket-daemon] ws error:', err.message);
    });
  }

  process.on('SIGINT', () => {
    piManager.shutdownAll();
    process.exit(0);
  });

  // Expose helper for adding paired client keys via CLI if needed
  if (getFlag('--add-client-id') && getFlag('--add-client-pub')) {
    const peerId = getFlag('--add-client-id')!;
    config.clients[peerId] = {
      peerId,
      name: getFlag('--add-client-name') || peerId,
      publicKeySpkiBase64: getFlag('--add-client-pub')!,
      pairedAt: Date.now(),
    };
    saveConfig(config);
  }

  connectRelay();
}
