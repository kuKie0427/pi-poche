import type { EncryptedEnvelope } from './e2ee.js';

export const MAX_UPLOAD_BYTES = 20 * 1024 * 1024; // 20MB limit
export const MAX_RELAY_FRAME_BYTES = 16 * 1024 * 1024; // 16MB per WS frame

/** Outer unencrypted frame routed by the stateless Relay */
export type RelayWireMessage =
  | {
      type: 'register';
      role: 'host' | 'client';
      hostId: string;
      peerId: string;
      /** Optional pairing/room auth token checked by relay */
      roomToken: string;
      /** Client X25519 public key (SPKI base64) for zero-friction E2EE handshake */
      publicKeySpkiBase64?: string;
    }
  | {
      type: 'registered';
      hostId: string;
      peerId: string;
      peersOnline: string[];
    }
  | {
      type: 'peer_status';
      hostId: string;
      peerId: string;
      role: 'host' | 'client';
      online: boolean;
      publicKeySpkiBase64?: string;
    }
  | {
      type: 'forward';
      hostId: string;
      fromPeerId: string;
      toPeerId?: string;
      envelope: EncryptedEnvelope;
    }
  | {
      type: 'ping';
      ts: number;
    }
  | {
      type: 'pong';
      ts: number;
    }
  | {
      type: 'error';
      code: string;
      message: string;
    };

/** QR / Manual Pairing Payload printed by host daemon */
export interface PairingPayload {
  v: 1;
  relayUrl: string;
  hostId: string;
  hostName: string;
  roomToken: string;
  hostPublicKeySpkiBase64: string;
}

export interface FsEntry {
  name: string;
  path: string;
  isDir: boolean;
  gitBranch: string | null;
}

export interface SessionSummary {
  id: string;
  sessionFile?: string;
  title: string;
  workspacePath: string;
  model?: string;
  thinkingLevel?: string;
  updatedAt: number;
  source: 'daemon' | 'terminal';
  lockedByOtherProcess: boolean;
}

export interface GitChangedFile {
  path: string;
  status: string;
  additions: number;
  deletions: number;
  diff: string;
}

export interface AvailableModelInfo {
  provider: string;
  id: string;
  name?: string;
  contextWindow?: number;
}

export interface SessionTelemetry {
  sessionId: string;
  modelProvider?: string;
  modelId?: string;
  thinkingLevel?: string;
  inputTokens: number;
  outputTokens: number;
  cacheReadTokens: number;
  contextTokens: number;
  contextWindow: number;
  ttftMs: number | null;
  tps: number | null;
}

/** Decrypted Client -> Host Daemon commands */
export type ClientToHostMessage =
  | { id: string; type: 'sync_since'; lastSeq: number }
  | { id: string; type: 'fs_list'; path: string }
  | { id: string; type: 'fs_read_file'; workspacePath: string; relativePath: string; maxLines?: number }
  | { id: string; type: 'fs_search_files'; workspacePath: string; query: string; limit?: number }
  | { id: string; type: 'sessions_list'; workspacePath: string }
  | {
      id: string;
      type: 'session_create';
      workspacePath: string;
      model?: string;
      thinkingLevel?: string;
      name?: string;
    }
  | { id: string; type: 'session_open'; workspacePath: string; sessionId: string; sessionFile?: string }
  | { id: string; type: 'session_rename'; workspacePath: string; sessionId: string; sessionFile?: string; title: string }
  | { id: string; type: 'session_delete'; workspacePath: string; sessionId: string; sessionFile?: string }
  | { id: string; type: 'session_fork'; sessionId: string; entryId: string }
  | {
      id: string;
      type: 'session_prompt';
      sessionId: string;
      message: string;
      images?: Array<{ type: 'image'; data: string; mimeType: string }>;
      streamingBehavior?: 'steer' | 'followUp';
    }
  | { id: string; type: 'session_abort'; sessionId: string }
  | { id: string; type: 'session_set_model'; sessionId: string; provider: string; modelId: string }
  | { id: string; type: 'session_set_thinking'; sessionId: string; level: string }
  | { id: string; type: 'session_set_approval_gate'; sessionId: string; enabled: boolean }
  | { id: string; type: 'session_get_commands'; sessionId: string }
  | { id: string; type: 'session_get_changes'; workspacePath: string }
  | { id: string; type: 'approval_response'; sessionId: string; requestId: string; confirmed: boolean }
  | {
      id: string;
      type: 'extension_ui_response';
      sessionId: string;
      requestId: string;
      value?: string;
      confirmed?: boolean;
      cancelled?: boolean;
    }
  | {
      id: string;
      type: 'upload_chunk';
      workspacePath: string;
      uploadId: string;
      fileName: string;
      chunkIndex: number;
      totalChunks: number;
      totalBytes: number;
      dataBase64: string;
    }
  | {
      id: string;
      type: 'http_tunnel_request';
      tunnelId: string;
      port: number;
      method: string;
      path: string;
      headers: Record<string, string>;
      bodyBase64?: string;
    };

/** Decrypted Host Daemon -> Client responses & streaming events */
export type HostToClientMessage =
  | { replyTo?: string; type: 'fs_list_result'; path: string; entries: FsEntry[] }
  | { replyTo?: string; type: 'fs_read_file_result'; relativePath: string; content: string; truncated: boolean; totalLines: number }
  | { replyTo?: string; type: 'fs_search_files_result'; workspacePath: string; files: string[] }
  | { replyTo?: string; type: 'sessions_list_result'; workspacePath: string; sessions: SessionSummary[] }
  | {
      replyTo?: string;
      type: 'session_ready';
      session: SessionSummary;
      messages: unknown[];
      commands: unknown[];
      availableModels: AvailableModelInfo[];
      availableThinkingLevels: string[];
      telemetry: SessionTelemetry;
    }
  | { replyTo?: string; type: 'session_telemetry'; telemetry: SessionTelemetry }
  | { replyTo?: string; type: 'session_changes_result'; workspacePath: string; branch: string | null; files: GitChangedFile[] }
  | { replyTo?: string; type: 'upload_ack'; uploadId: string; chunkIndex: number; completed: boolean; remoteRelativePath?: string }
  | { replyTo?: string; type: 'pi_rpc_event'; sessionId: string; event: unknown }
  | {
      replyTo?: string;
      type: 'approval_request';
      sessionId: string;
      requestId: string;
      title: string;
      command: string;
    }
  | {
      replyTo?: string;
      type: 'extension_ui_request';
      sessionId: string;
      requestId: string;
      method: 'select' | 'confirm' | 'input' | 'editor' | 'notify';
      title?: string;
      message?: string;
      options?: string[];
      placeholder?: string;
      prefill?: string;
      notifyType?: 'info' | 'warning' | 'error';
    }
  | {
      replyTo?: string;
      type: 'http_tunnel_response';
      tunnelId: string;
      status: number;
      headers: Record<string, string>;
      bodyBase64: string;
    }
  | { replyTo?: string; type: 'sync_complete'; latestSeq: number; replayedCount: number }
  | { replyTo?: string; type: 'error'; code: string; message: string };
