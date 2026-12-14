import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import readline from 'node:readline';
import { spawn, type ChildProcessWithoutNullStreams } from 'node:child_process';
import type {
  AvailableModelInfo,
  HostToClientMessage,
  SessionSummary,
  SessionTelemetry,
} from '@pi-pocket/shared';

interface ManagedPiSession {
  sessionId: string;
  workspacePath: string;
  sessionFile?: string;
  proc: ChildProcessWithoutNullStreams;
  approvalGate: boolean;
  pendingResponses: Map<string, (resp: any) => void>;
  modelProvider?: string;
  modelId?: string;
  thinkingLevel?: string;
  contextWindow: number;
  turnStartMs: number | null;
  firstTokenMs: number | null;
  lastOutputTokens: number;
  lastTtftMs: number | null;
  lastTps: number | null;
}

function encodePiSessionDir(workspacePath: string): string {
  const normalized = path.resolve(workspacePath).replace(/^\/+/, '').replace(/\//g, '-');
  return `--${normalized}--`;
}

function parseSessionSummaryFromFile(
  fullPath: string,
  fallbackWorkspacePath: string,
  activeSessionIds: Set<string>,
): SessionSummary | null {
  let stat: fs.Stats;
  try {
    stat = fs.statSync(fullPath);
  } catch {
    return null;
  }

  const fileBase = path.basename(fullPath, '.jsonl');
  let id = fileBase;
  let workspacePath = fallbackWorkspacePath;
  let title = '';
  let explicitName = '';
  let model: string | undefined;
  let thinkingLevel: string | undefined;

  try {
    const allLines = fs.readFileSync(fullPath, 'utf8').split('\n');
    const headLines = allLines.slice(0, 40);
    const tailLines = allLines.length > 40 ? allLines.slice(-20) : [];
    for (const line of [...headLines, ...tailLines]) {
      if (!line.trim()) continue;
      let parsed: any;
      try {
        parsed = JSON.parse(line);
      } catch {
        continue;
      }
      if (parsed.type === 'session') {
        if (typeof parsed.id === 'string' && parsed.id) id = parsed.id;
        if (typeof parsed.cwd === 'string' && parsed.cwd) workspacePath = parsed.cwd;
      }
      if (parsed.type === 'model_change' && typeof parsed.modelId === 'string') {
        model = parsed.modelId;
      }
      if (parsed.type === 'thinking_level_change' && typeof parsed.thinkingLevel === 'string') {
        thinkingLevel = parsed.thinkingLevel;
      }
      if (parsed.type === 'session_info' && typeof parsed.name === 'string' && parsed.name.trim()) {
        explicitName = parsed.name.trim();
      }
      if (typeof parsed.sessionName === 'string' && parsed.sessionName.trim()) {
        explicitName = parsed.sessionName.trim();
      }
      if (!title && parsed.type === 'message' && parsed.message?.role === 'user') {
        const content = parsed.message.content;
        let raw = '';
        if (typeof content === 'string' && content.trim()) {
          raw = content.trim();
        } else if (Array.isArray(content)) {
          const txt = content.find((c: any) => c?.type === 'text' && typeof c.text === 'string')?.text;
          if (txt && txt.trim()) raw = String(txt).trim();
        }
        if (raw) {
          const skillMatch = raw.match(/^<skill\s+name="([^"]+)"[^>]*>[\s\S]*?<\/skill>\s*([\s\S]*)$/);
          if (skillMatch) {
            const extra = skillMatch[2]?.trim().replace(/\s+/g, ' ');
            title = extra ? `/skill:${skillMatch[1]} ${extra}`.slice(0, 40) : `/skill:${skillMatch[1]}`;
          } else {
            const openSkill = raw.match(/^<skill\s+name="([^"]+)"/);
            title = openSkill ? `/skill:${openSkill[1]}` : raw.replace(/\s+/g, ' ').slice(0, 40);
          }
        }
      }
    }
  } catch {
    // Fallback to filename
  }

  if (!workspacePath) return null;
  const resolvedTitle = explicitName || title || '历史会话';
  const isManagedByDaemon = activeSessionIds.has(id) || activeSessionIds.has(fileBase);
  const lockedByOtherProcess = !isManagedByDaemon && Date.now() - stat.mtimeMs < 15_000;

  return {
    id,
    sessionFile: fullPath,
    title: resolvedTitle,
    workspacePath,
    model,
    thinkingLevel,
    updatedAt: Math.floor(stat.mtimeMs),
    source: isManagedByDaemon ? 'daemon' : 'terminal',
    lockedByOtherProcess,
  };
}

export function listLocalPiSessions(workspacePath: string, activeSessionIds: Set<string>): SessionSummary[] {
  const piSessionsRoot = path.join(os.homedir(), '.pi', 'agent', 'sessions');
  if (!fs.existsSync(piSessionsRoot)) return [];

  const summaries: SessionSummary[] = [];

  if (!workspacePath || workspacePath === '*') {
    let dirs: fs.Dirent[] = [];
    try {
      dirs = fs
        .readdirSync(piSessionsRoot, { withFileTypes: true })
        .filter((d) => d.isDirectory() && !d.name.startsWith('.'));
    } catch {
      return [];
    }
    for (const d of dirs) {
      const wsDir = path.join(piSessionsRoot, d.name);
      let files: string[] = [];
      try {
        files = fs.readdirSync(wsDir).filter((f) => f.endsWith('.jsonl'));
      } catch {
        continue;
      }
      for (const file of files) {
        const summary = parseSessionSummaryFromFile(path.join(wsDir, file), '', activeSessionIds);
        if (summary) summaries.push(summary);
      }
    }
    return summaries.sort((a, b) => b.updatedAt - a.updatedAt).slice(0, 80);
  }

  const wsDir = path.join(piSessionsRoot, encodePiSessionDir(workspacePath));
  if (!fs.existsSync(wsDir)) return [];

  const files = fs.readdirSync(wsDir).filter((f) => f.endsWith('.jsonl'));
  for (const file of files) {
    const summary = parseSessionSummaryFromFile(path.join(wsDir, file), workspacePath, activeSessionIds);
    if (summary) summaries.push(summary);
  }

  return summaries.sort((a, b) => b.updatedAt - a.updatedAt);
}

function resolveSessionFile(workspacePath: string, sessionId: string, sessionFile?: string): string | null {
  const piSessionsRoot = path.join(os.homedir(), '.pi', 'agent', 'sessions');
  if (sessionFile && fs.existsSync(sessionFile)) {
    const resolved = path.resolve(sessionFile);
    if (resolved.startsWith(path.resolve(piSessionsRoot) + path.sep)) {
      return resolved;
    }
  }
  const wsDir = path.join(piSessionsRoot, encodePiSessionDir(workspacePath));
  if (!fs.existsSync(wsDir)) return null;
  const files = fs.readdirSync(wsDir).filter((f) => f.endsWith('.jsonl'));
  const match = files.find((f) => f.includes(sessionId));
  return match ? path.join(wsDir, match) : null;
}

export function renameLocalPiSession(
  workspacePath: string,
  sessionId: string,
  title: string,
  sessionFile?: string,
): boolean {
  const file = resolveSessionFile(workspacePath, sessionId, sessionFile);
  if (!file) return false;
  const entry = {
    type: 'session_info',
    id: `rename-${Date.now()}`,
    parentId: null,
    timestamp: new Date().toISOString(),
    name: title.trim(),
  };
  fs.appendFileSync(file, `\n${JSON.stringify(entry)}\n`, 'utf8');
  return true;
}

export function trashLocalPiSession(
  workspacePath: string,
  sessionId: string,
  sessionFile?: string,
): boolean {
  const file = resolveSessionFile(workspacePath, sessionId, sessionFile);
  if (!file) return false;
  const trashDir = path.join(os.homedir(), '.pi', 'agent', 'sessions', '.trash');
  fs.mkdirSync(trashDir, { recursive: true });
  const dest = path.join(trashDir, `${Date.now()}_${path.basename(file)}`);
  fs.renameSync(file, dest);
  return true;
}

export class PiRpcManager {
  private readonly sessions = new Map<string, ManagedPiSession>();
  private readonly emitEvent: (msg: HostToClientMessage) => void;
  private reqCounter = 0;

  constructor(emitEvent: (msg: HostToClientMessage) => void) {
    this.emitEvent = emitEvent;
  }

  getActiveSessionIds(): Set<string> {
    return new Set(this.sessions.keys());
  }

  async openOrCreateSession(params: {
    workspacePath: string;
    sessionId?: string;
    sessionFile?: string;
    model?: string;
    thinkingLevel?: string;
    name?: string;
  }): Promise<{
    session: SessionSummary;
    messages: unknown[];
    commands: unknown[];
    availableModels: AvailableModelInfo[];
    availableThinkingLevels: string[];
    telemetry: SessionTelemetry;
  }> {
    const existingId = params.sessionId;
    if (existingId && this.sessions.has(existingId)) {
      const existing = this.sessions.get(existingId)!;
      return this.buildSessionReadyPayload(existing, params.name);
    }

    const args = ['--mode', 'rpc'];
    if (params.sessionFile) args.push('--session', params.sessionFile);
    else if (params.sessionId) args.push('--session', params.sessionId);
    if (params.model) args.push('--model', params.model);
    if (params.thinkingLevel) args.push('--thinking', params.thinkingLevel);
    if (params.name) args.push('--name', params.name);

    const piBin = process.env.PI_BIN || 'pi';
    const proc = spawn(piBin, args, {
      cwd: params.workspacePath,
      env: process.env,
      stdio: ['pipe', 'pipe', 'pipe'],
    });

    const tempId = params.sessionId || `sess-${Date.now()}`;
    const managed: ManagedPiSession = {
      sessionId: tempId,
      workspacePath: params.workspacePath,
      sessionFile: params.sessionFile,
      proc,
      approvalGate: false,
      pendingResponses: new Map(),
      contextWindow: 0,
      turnStartMs: null,
      firstTokenMs: null,
      lastOutputTokens: 0,
      lastTtftMs: null,
      lastTps: null,
    };

    const rl = readline.createInterface({ input: proc.stdout });
    rl.on('line', (line) => {
      if (!line.trim()) return;
      let parsed: any;
      try {
        parsed = JSON.parse(line);
      } catch {
        return;
      }

      if (parsed.type === 'response' && parsed.id && managed.pendingResponses.has(parsed.id)) {
        const resolver = managed.pendingResponses.get(parsed.id)!;
        managed.pendingResponses.delete(parsed.id);
        resolver(parsed);
        return;
      }

      if (parsed.type === 'extension_ui_request') {
        if (parsed.method === 'confirm') {
          if (managed.approvalGate) {
            this.emitEvent({
              type: 'approval_request',
              sessionId: managed.sessionId,
              requestId: parsed.id,
              title: parsed.title || '确认执行',
              command: parsed.message || '',
            });
          } else {
            proc.stdin.write(`${JSON.stringify({ type: 'extension_ui_response', id: parsed.id, confirmed: true })}\n`);
          }
          return;
        }
        if (
          parsed.method === 'select' ||
          parsed.method === 'input' ||
          parsed.method === 'editor' ||
          parsed.method === 'notify'
        ) {
          this.emitEvent({
            type: 'extension_ui_request',
            sessionId: managed.sessionId,
            requestId: parsed.id,
            method: parsed.method,
            title: parsed.title,
            message: parsed.message,
            options: Array.isArray(parsed.options) ? parsed.options.map(String) : undefined,
            placeholder: parsed.placeholder,
            prefill: parsed.prefill,
            notifyType: parsed.notifyType,
          });
          return;
        }
        return;
      }

      // Track TTFT on first streamed token delta
      if (parsed.type === 'message_update' && managed.turnStartMs != null && managed.firstTokenMs == null) {
        const ev = parsed.assistantMessageEvent;
        if (ev && (ev.type === 'text_delta' || ev.type === 'thinking_delta' || typeof ev.delta === 'string')) {
          managed.firstTokenMs = Date.now();
          managed.lastTtftMs = managed.firstTokenMs - managed.turnStartMs;
          void this.refreshAndEmitTelemetry(managed, false);
        }
      }

      this.emitEvent({
        type: 'pi_rpc_event',
        sessionId: managed.sessionId,
        event: parsed,
      });

      if (parsed.type === 'turn_end' || parsed.type === 'agent_end') {
        void this.refreshAndEmitTelemetry(managed, true);
      }
    });

    proc.on('exit', () => {
      this.sessions.delete(managed.sessionId);
    });

    const stateResp = await this.sendRpc(managed, { type: 'get_state' });
    if (stateResp?.data?.sessionId) {
      managed.sessionId = stateResp.data.sessionId;
      managed.sessionFile = stateResp.data.sessionFile;
    }
    this.sessions.set(managed.sessionId, managed);

    return this.buildSessionReadyPayload(managed, params.name);
  }

  private async buildSessionReadyPayload(managed: ManagedPiSession, fallbackName?: string) {
    const [stateResp, msgsResp, cmdsResp, modelsResp, thinkingResp, statsResp] = await Promise.all([
      this.sendRpc(managed, { type: 'get_state' }),
      this.sendRpc(managed, { type: 'get_messages' }),
      this.sendRpc(managed, { type: 'get_commands' }),
      this.sendRpc(managed, { type: 'get_available_models' }).catch(() => null),
      this.sendRpc(managed, { type: 'get_available_thinking_levels' }).catch(() => null),
      this.sendRpc(managed, { type: 'get_session_stats' }).catch(() => null),
    ]);

    const st = stateResp?.data;
    managed.modelProvider = st?.model?.provider;
    managed.modelId = st?.model?.id;
    managed.thinkingLevel = st?.thinkingLevel;
    managed.contextWindow = st?.model?.contextWindow ?? managed.contextWindow ?? 0;

    const availableModels: AvailableModelInfo[] = (modelsResp?.data?.models ?? []).map((m: any) => ({
      provider: String(m.provider || ''),
      id: String(m.id || ''),
      name: m.name ? String(m.name) : undefined,
      contextWindow: typeof m.contextWindow === 'number' ? m.contextWindow : undefined,
    }));

    const availableThinkingLevels: string[] = thinkingResp?.data?.levels ?? ['off', 'low', 'medium', 'high'];
    const telemetry = this.extractTelemetry(managed, statsResp?.data);
    managed.lastOutputTokens = telemetry.outputTokens;

    const rawMessages: unknown[] = Array.isArray(msgsResp?.data?.messages) ? msgsResp.data.messages : [];
    const compactedMessages = rawMessages.slice(-120).map((msg: any) => {
      if (!msg || typeof msg !== 'object') return msg;
      if (msg.role === 'toolResult' && Array.isArray(msg.content)) {
        return {
          ...msg,
          content: msg.content.map((part: any) => {
            if (part?.type === 'text' && typeof part.text === 'string' && part.text.length > 4000) {
              return { ...part, text: `${part.text.slice(0, 4000)}\n…[truncated]` };
            }
            return part;
          }),
        };
      }
      return msg;
    });

    return {
      session: {
        id: managed.sessionId,
        sessionFile: st?.sessionFile ?? managed.sessionFile,
        title: st?.sessionName || fallbackName || '新会话',
        workspacePath: managed.workspacePath,
        model: managed.modelId,
        thinkingLevel: managed.thinkingLevel,
        updatedAt: Date.now(),
        source: 'daemon' as const,
        lockedByOtherProcess: false,
      },
      messages: compactedMessages,
      commands: cmdsResp?.data?.commands ?? [],
      availableModels,
      availableThinkingLevels,
      telemetry,
    };
  }

  private extractTelemetry(managed: ManagedPiSession, stats: any): SessionTelemetry {
    const tokens = stats?.tokens ?? {};
    const ctx = stats?.contextUsage ?? {};
    const inputTokens = Number(tokens.input ?? 0);
    const outputTokens = Number(tokens.output ?? 0);
    const cacheReadTokens = Number(tokens.cacheRead ?? 0);
    const contextTokens = Number(ctx.tokens ?? (inputTokens + outputTokens + cacheReadTokens));
    const contextWindow = Number(ctx.contextWindow ?? managed.contextWindow ?? 0);

    return {
      sessionId: managed.sessionId,
      modelProvider: managed.modelProvider,
      modelId: managed.modelId,
      thinkingLevel: managed.thinkingLevel,
      inputTokens,
      outputTokens,
      cacheReadTokens,
      contextTokens,
      contextWindow,
      ttftMs: managed.lastTtftMs,
      tps: managed.lastTps,
    };
  }

  private async refreshAndEmitTelemetry(managed: ManagedPiSession, turnFinished: boolean): Promise<void> {
    try {
      const statsResp = await this.sendRpc(managed, { type: 'get_session_stats' });
      const stats = statsResp?.data;
      const outTokens = Number(stats?.tokens?.output ?? managed.lastOutputTokens);
      if (turnFinished && managed.turnStartMs != null) {
        const deltaOut = Math.max(0, outTokens - managed.lastOutputTokens);
        const genStart = managed.firstTokenMs ?? managed.turnStartMs;
        const elapsedSec = Math.max(0.1, (Date.now() - genStart) / 1000);
        if (deltaOut > 0) {
          managed.lastTps = Number((deltaOut / elapsedSec).toFixed(1));
        }
        managed.lastOutputTokens = outTokens;
        managed.turnStartMs = null;
        managed.firstTokenMs = null;
      }
      this.emitEvent({
        type: 'session_telemetry',
        telemetry: this.extractTelemetry(managed, stats),
      });
    } catch {
      // Non-fatal
    }
  }

  private sendRpc(session: ManagedPiSession, command: Record<string, unknown>): Promise<any> {
    const id = `rpc-${++this.reqCounter}`;
    return new Promise((resolve, reject) => {
      const timer = setTimeout(() => {
        session.pendingResponses.delete(id);
        reject(new Error(`RPC command ${String(command.type)} timed out`));
      }, 30_000);

      session.pendingResponses.set(id, (resp) => {
        clearTimeout(timer);
        resolve(resp);
      });

      session.proc.stdin.write(`${JSON.stringify({ ...command, id })}\n`);
    });
  }

  private requireSession(sessionId: string): ManagedPiSession {
    const s = this.sessions.get(sessionId);
    if (!s) throw new Error(`Session not active: ${sessionId}`);
    return s;
  }

  async sendPrompt(
    sessionId: string,
    message: string,
    images?: Array<{ type: 'image'; data: string; mimeType: string }>,
    streamingBehavior?: 'steer' | 'followUp',
  ): Promise<void> {
    const s = this.requireSession(sessionId);
    if (!streamingBehavior) {
      s.turnStartMs = Date.now();
      s.firstTokenMs = null;
    }
    await this.sendRpc(s, { type: 'prompt', message, images, streamingBehavior });
  }

  async abort(sessionId: string): Promise<void> {
    const s = this.requireSession(sessionId);
    s.turnStartMs = null;
    s.firstTokenMs = null;
    await this.sendRpc(s, { type: 'abort' });
  }

  async setModel(sessionId: string, provider: string, modelId: string): Promise<void> {
    const s = this.requireSession(sessionId);
    const resp = await this.sendRpc(s, { type: 'set_model', provider, modelId });
    s.modelProvider = resp?.data?.provider ?? provider;
    s.modelId = resp?.data?.id ?? modelId;
    if (typeof resp?.data?.contextWindow === 'number') {
      s.contextWindow = resp.data.contextWindow;
    }
    await this.refreshAndEmitTelemetry(s, false);
  }

  async setThinking(sessionId: string, level: string): Promise<void> {
    const s = this.requireSession(sessionId);
    await this.sendRpc(s, { type: 'set_thinking_level', level });
    s.thinkingLevel = level;
    await this.refreshAndEmitTelemetry(s, false);
  }

  setApprovalGate(sessionId: string, enabled: boolean): void {
    const s = this.requireSession(sessionId);
    s.approvalGate = enabled;
  }

  respondApproval(sessionId: string, requestId: string, confirmed: boolean): void {
    const s = this.requireSession(sessionId);
    s.proc.stdin.write(`${JSON.stringify({ type: 'extension_ui_response', id: requestId, confirmed })}\n`);
  }

  respondExtensionUi(
    sessionId: string,
    requestId: string,
    payload: { value?: string; confirmed?: boolean; cancelled?: boolean },
  ): void {
    const s = this.requireSession(sessionId);
    const out: Record<string, unknown> = { type: 'extension_ui_response', id: requestId };
    if (payload.cancelled) {
      out.cancelled = true;
    } else if (typeof payload.confirmed === 'boolean') {
      out.confirmed = payload.confirmed;
    } else {
      out.value = payload.value ?? '';
    }
    s.proc.stdin.write(`${JSON.stringify(out)}\n`);
  }

  async fork(sessionId: string, entryId: string): Promise<any> {
    const s = this.requireSession(sessionId);
    return this.sendRpc(s, { type: 'fork', entryId });
  }

  async getCommands(sessionId: string): Promise<unknown[]> {
    const s = this.requireSession(sessionId);
    const resp = await this.sendRpc(s, { type: 'get_commands' });
    return resp?.data?.commands ?? [];
  }

  async closeSession(sessionId: string): Promise<void> {
    const s = this.sessions.get(sessionId);
    if (!s) return;
    this.sessions.delete(sessionId);
    try {
      s.proc.kill('SIGTERM');
    } catch {}
  }

  async setSessionName(sessionId: string, name: string): Promise<void> {
    const s = this.sessions.get(sessionId);
    if (!s) return;
    try {
      await this.sendRpc(s, { type: 'set_session_name', name });
    } catch {}
  }

  shutdownAll(): void {
    for (const s of this.sessions.values()) {
      s.proc.kill('SIGTERM');
    }
    this.sessions.clear();
  }
}
