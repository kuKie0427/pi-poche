import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import crypto from 'node:crypto';
import { generateX25519KeyPair, type X25519KeyPair } from '@pi-pocket/shared';

export interface PairedClient {
  peerId: string;
  name: string;
  publicKeySpkiBase64: string;
  pairedAt: number;
}

export interface DaemonConfig {
  hostId: string;
  hostName: string;
  relayUrl: string;
  roomToken: string;
  keys: X25519KeyPair;
  clients: Record<string, PairedClient>;
}

export function getConfigDir(): string {
  return process.env.PI_POCKET_HOME || path.join(os.homedir(), '.pi-pocket');
}

export function getConfigPath(): string {
  return path.join(getConfigDir(), 'daemon.json');
}

export function loadOrCreateConfig(relayUrlOverride?: string): DaemonConfig {
  const dir = getConfigDir();
  fs.mkdirSync(dir, { recursive: true });
  const cfgPath = getConfigPath();

  if (fs.existsSync(cfgPath)) {
    const parsed = JSON.parse(fs.readFileSync(cfgPath, 'utf8')) as DaemonConfig;
    if (relayUrlOverride && parsed.relayUrl !== relayUrlOverride) {
      parsed.relayUrl = relayUrlOverride;
      saveConfig(parsed);
    }
    return parsed;
  }

  const config: DaemonConfig = {
    hostId: `host-${crypto.randomBytes(6).toString('hex')}`,
    hostName: os.hostname(),
    relayUrl: relayUrlOverride || process.env.PI_POCKET_RELAY || 'ws://127.0.0.1:8787',
    roomToken: crypto.randomBytes(24).toString('base64url'),
    keys: generateX25519KeyPair(),
    clients: {},
  };
  saveConfig(config);
  return config;
}

export function saveConfig(config: DaemonConfig): void {
  fs.mkdirSync(getConfigDir(), { recursive: true });
  fs.writeFileSync(getConfigPath(), JSON.stringify(config, null, 2), { mode: 0o600 });
}
