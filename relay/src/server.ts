import http from 'node:http';
import crypto from 'node:crypto';
import { WebSocketServer, WebSocket } from 'ws';
import { MAX_RELAY_FRAME_BYTES, type RelayWireMessage } from '@pi-pocket/shared';

interface PeerConn {
  ws: WebSocket;
  role: 'host' | 'client';
  hostId: string;
  peerId: string;
  alive: boolean;
  publicKeySpkiBase64?: string;
}

interface Room {
  hostId: string;
  roomTokenHash: Buffer;
  peers: Map<string, PeerConn>;
}

export interface RelayServerHandle {
  server: http.Server;
  wss: WebSocketServer;
  port: number;
  close: () => Promise<void>;
}

function sha256(val: string): Buffer {
  return crypto.createHash('sha256').update(val, 'utf8').digest();
}

function safeTokenEqual(a: Buffer, b: Buffer): boolean {
  return a.length === b.length && crypto.timingSafeEqual(a, b);
}

export async function startRelayServer(options?: {
  port?: number;
  host?: string;
  heartbeatMs?: number;
}): Promise<RelayServerHandle> {
  const port = options?.port ?? Number(process.env.PORT || 8787);
  const host = options?.host ?? process.env.HOST ?? '0.0.0.0';
  const heartbeatMs = options?.heartbeatMs ?? 25_000;

  const rooms = new Map<string, Room>();

  const server = http.createServer((req, res) => {
    if (req.url === '/health') {
      res.writeHead(200, { 'content-type': 'application/json' });
      res.end(JSON.stringify({ ok: true, rooms: rooms.size }));
      return;
    }
    res.writeHead(404);
    res.end('Not found');
  });

  const wss = new WebSocketServer({
    server,
    maxPayload: MAX_RELAY_FRAME_BYTES,
  });

  function sendJson(ws: WebSocket, msg: RelayWireMessage): void {
    if (ws.readyState === WebSocket.OPEN) {
      ws.send(JSON.stringify(msg));
    }
  }

  function broadcastPeerStatus(room: Room, peer: PeerConn, online: boolean): void {
    for (const other of room.peers.values()) {
      if (other.peerId === peer.peerId) continue;
      sendJson(other.ws, {
        type: 'peer_status',
        hostId: room.hostId,
        peerId: peer.peerId,
        role: peer.role,
        online,
        publicKeySpkiBase64: peer.publicKeySpkiBase64,
      });
    }
  }

  wss.on('error', (err) => {
    console.error('[pi-pocket-relay] wss error:', err.message);
  });

  wss.on('connection', (ws) => {
    let registered: PeerConn | null = null;

    ws.on('error', (err) => {
      console.error('[pi-pocket-relay] ws client error:', err.message);
      try {
        ws.terminate();
      } catch {}
    });

    ws.on('pong', () => {
      if (registered) registered.alive = true;
    });

    ws.on('message', (raw) => {
      const size = typeof raw === 'string'
        ? Buffer.byteLength(raw)
        : Array.isArray(raw)
          ? raw.reduce((n, b) => n + b.byteLength, 0)
          : raw.byteLength;
      if (size > MAX_RELAY_FRAME_BYTES) {
        sendJson(ws, { type: 'error', code: 'frame_too_large', message: 'Frame exceeds 16MB limit' });
        ws.close(1009, 'Frame too large');
        return;
      }

      let msg: RelayWireMessage;
      try {
        msg = JSON.parse(raw.toString()) as RelayWireMessage;
      } catch {
        sendJson(ws, { type: 'error', code: 'invalid_json', message: 'Malformed JSON' });
        return;
      }

      if (msg.type === 'ping') {
        if (registered) registered.alive = true;
        sendJson(ws, { type: 'pong', ts: msg.ts });
        return;
      }

      if (msg.type === 'register') {
        if (!msg.hostId || !msg.peerId || !msg.roomToken) {
          sendJson(ws, { type: 'error', code: 'invalid_register', message: 'Missing hostId, peerId, or roomToken' });
          ws.close(1008);
          return;
        }
        const tokenHash = sha256(msg.roomToken);
        let room = rooms.get(msg.hostId);
        if (!room) {
          room = { hostId: msg.hostId, roomTokenHash: tokenHash, peers: new Map() };
          rooms.set(msg.hostId, room);
        } else if (!safeTokenEqual(room.roomTokenHash, tokenHash)) {
          sendJson(ws, { type: 'error', code: 'unauthorized', message: 'Invalid room token' });
          ws.close(1008, 'Unauthorized');
          return;
        }

        // Replace stale connection with same peerId
        const existing = room.peers.get(msg.peerId);
        if (existing && existing.ws !== ws) {
          existing.ws.close(1000, 'Replaced by new connection');
        }

        registered = {
          ws,
          role: msg.role,
          hostId: msg.hostId,
          peerId: msg.peerId,
          alive: true,
          publicKeySpkiBase64: msg.publicKeySpkiBase64,
        };
        room.peers.set(msg.peerId, registered);

        const peersOnline = [...room.peers.keys()].filter((id) => id !== msg.peerId);
        sendJson(ws, { type: 'registered', hostId: msg.hostId, peerId: msg.peerId, peersOnline });
        // Notify newly registered host of any already-connected clients' public keys
        if (msg.role === 'host') {
          for (const other of room.peers.values()) {
            if (other.role === 'client') {
              sendJson(ws, {
                type: 'peer_status',
                hostId: room.hostId,
                peerId: other.peerId,
                role: other.role,
                online: true,
                publicKeySpkiBase64: other.publicKeySpkiBase64,
              });
            }
          }
        }
        broadcastPeerStatus(room, registered, true);
        return;
      }

      if (!registered) {
        sendJson(ws, { type: 'error', code: 'not_registered', message: 'Must register before forwarding' });
        return;
      }

      if (msg.type === 'forward') {
        const room = rooms.get(registered.hostId);
        if (!room) return;

        const outbound: RelayWireMessage = {
          type: 'forward',
          hostId: registered.hostId,
          fromPeerId: registered.peerId,
          toPeerId: msg.toPeerId,
          envelope: msg.envelope,
        };

        if (msg.toPeerId) {
          const target = room.peers.get(msg.toPeerId);
          if (target) sendJson(target.ws, outbound);
        } else {
          // Route host -> all clients, client -> host
          for (const peer of room.peers.values()) {
            if (peer.peerId === registered.peerId) continue;
            if (registered.role === 'client' && peer.role !== 'host') continue;
            if (registered.role === 'host' && peer.role !== 'client') continue;
            sendJson(peer.ws, outbound);
          }
        }
      }
    });

    ws.on('close', () => {
      if (!registered) return;
      const room = rooms.get(registered.hostId);
      if (!room) return;
      if (room.peers.get(registered.peerId)?.ws === ws) {
        room.peers.delete(registered.peerId);
        broadcastPeerStatus(room, registered, false);
        if (room.peers.size === 0) {
          rooms.delete(registered.hostId);
        }
      }
    });
  });

  const interval = setInterval(() => {
    for (const room of rooms.values()) {
      for (const peer of room.peers.values()) {
        if (!peer.alive) {
          peer.ws.terminate();
          continue;
        }
        peer.alive = false;
        peer.ws.ping();
      }
    }
  }, heartbeatMs);
  interval.unref();

  await new Promise<void>((resolve) => {
    server.listen(port, host, () => resolve());
  });

  const addr = server.address();
  const actualPort = typeof addr === 'object' && addr ? addr.port : port;

  return {
    server,
    wss,
    port: actualPort,
    close: async () => {
      clearInterval(interval);
      for (const client of wss.clients) client.terminate();
      await new Promise<void>((resolve) => wss.close(() => resolve()));
      await new Promise<void>((resolve) => server.close(() => resolve()));
    },
  };
}
