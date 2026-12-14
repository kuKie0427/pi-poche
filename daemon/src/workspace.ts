import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import http from 'node:http';
import { execFile } from 'node:child_process';
import { promisify } from 'node:util';
import { MAX_UPLOAD_BYTES, type FsEntry, type GitChangedFile } from '@pi-pocket/shared';

const execFileAsync = promisify(execFile);

function resolveSafeInside(workspacePath: string, relativePath: string): string {
  const root = path.resolve(workspacePath);
  const full = path.resolve(root, relativePath);
  if (full !== root && !full.startsWith(root + path.sep)) {
    throw new Error('Path escapes workspace boundary');
  }
  return full;
}

export async function detectGitBranch(dirPath: string): Promise<string | null> {
  try {
    const { stdout } = await execFileAsync('git', ['rev-parse', '--abbrev-ref', 'HEAD'], {
      cwd: dirPath,
      timeout: 2000,
    });
    return stdout.trim() || null;
  } catch {
    return null;
  }
}

export async function listDirectory(targetPath: string): Promise<{ path: string; entries: FsEntry[] }> {
  const resolved = targetPath === '~' || !targetPath ? os.homedir() : path.resolve(targetPath.replace(/^~\//, `${os.homedir()}/`));
  const dirents = await fs.promises.readdir(resolved, { withFileTypes: true });
  const dirs = dirents
    .filter((d) => d.isDirectory() && !d.name.startsWith('.'))
    .sort((a, b) => a.name.localeCompare(b.name));

  const entries: FsEntry[] = await Promise.all(
    dirs.map(async (d) => {
      const fullPath = path.join(resolved, d.name);
      const gitBranch = fs.existsSync(path.join(fullPath, '.git')) ? await detectGitBranch(fullPath) : null;
      return { name: d.name, path: fullPath, isDir: true, gitBranch };
    }),
  );

  return { path: resolved, entries };
}

export async function readWorkspaceFile(
  workspacePath: string,
  relativePath: string,
  maxLines = 500,
): Promise<{ relativePath: string; content: string; truncated: boolean; totalLines: number }> {
  const full = resolveSafeInside(workspacePath, relativePath);
  const raw = await fs.promises.readFile(full, 'utf8');
  const lines = raw.split('\n');
  const truncated = lines.length > maxLines;
  return {
    relativePath,
    content: truncated ? lines.slice(0, maxLines).join('\n') : raw,
    truncated,
    totalLines: lines.length,
  };
}

export async function searchWorkspaceFiles(
  workspacePath: string,
  query: string,
  limit = 30,
): Promise<string[]> {
  const root = path.resolve(workspacePath);
  const q = query.toLowerCase();
  const results: string[] = [];

  async function walk(dir: string, depth: number): Promise<void> {
    if (results.length >= limit || depth > 5) return;
    let items: fs.Dirent[];
    try {
      items = await fs.promises.readdir(dir, { withFileTypes: true });
    } catch {
      return;
    }
    for (const item of items) {
      if (results.length >= limit) break;
      if (item.name === 'node_modules' || item.name === '.git' || item.name === 'dist' || item.name === 'build') {
        continue;
      }
      const full = path.join(dir, item.name);
      const rel = path.relative(root, full);
      if (item.isDirectory()) {
        await walk(full, depth + 1);
      } else if (!q || rel.toLowerCase().includes(q)) {
        results.push(rel);
      }
    }
  }

  await walk(root, 0);
  return results;
}

export async function getWorkspaceChanges(workspacePath: string): Promise<{
  branch: string | null;
  files: GitChangedFile[];
}> {
  const branch = await detectGitBranch(workspacePath);
  if (!branch) return { branch: null, files: [] };

  try {
    const { stdout: statusOut } = await execFileAsync('git', ['status', '--porcelain'], {
      cwd: workspacePath,
      timeout: 5000,
    });
    const lines = statusOut.split('\n').filter(Boolean);
    const files: GitChangedFile[] = [];

    for (const line of lines.slice(0, 50)) {
      const status = line.slice(0, 2).trim() || 'M';
      const filePath = line.slice(3).trim();
      let diff = '';
      let additions = 0;
      let deletions = 0;
      try {
        const { stdout: diffOut } = await execFileAsync('git', ['diff', '--', filePath], {
          cwd: workspacePath,
          timeout: 4000,
        });
        diff = diffOut;
        for (const dl of diffOut.split('\n')) {
          if (dl.startsWith('+') && !dl.startsWith('+++')) additions++;
          if (dl.startsWith('-') && !dl.startsWith('---')) deletions++;
        }
      } catch {
        // Untracked or binary file
      }
      files.push({ path: filePath, status, additions, deletions, diff });
    }
    return { branch, files };
  } catch {
    return { branch, files: [] };
  }
}

interface PendingUpload {
  targetPath: string;
  remoteRelativePath: string;
  totalChunks: number;
  receivedChunks: Map<number, Buffer>;
  receivedBytes: number;
}

export class ChunkedUploadManager {
  private readonly pending = new Map<string, PendingUpload>();

  handleChunk(params: {
    workspacePath: string;
    uploadId: string;
    fileName: string;
    chunkIndex: number;
    totalChunks: number;
    totalBytes: number;
    dataBase64: string;
  }): { completed: boolean; remoteRelativePath?: string } {
    if (params.totalBytes > MAX_UPLOAD_BYTES) {
      throw new Error(`File exceeds ${MAX_UPLOAD_BYTES} bytes limit`);
    }

    const safeFileName = path.basename(params.fileName).replace(/[^a-zA-Z0-9._-]/g, '_');
    const remoteRelativePath = path.join('.pi-pocket', 'uploads', safeFileName);
    const targetPath = resolveSafeInside(params.workspacePath, remoteRelativePath);

    let entry = this.pending.get(params.uploadId);
    if (!entry) {
      entry = {
        targetPath,
        remoteRelativePath,
        totalChunks: params.totalChunks,
        receivedChunks: new Map(),
        receivedBytes: 0,
      };
      this.pending.set(params.uploadId, entry);
    }

    const chunkBuf = Buffer.from(params.dataBase64, 'base64');
    if (!entry.receivedChunks.has(params.chunkIndex)) {
      entry.receivedBytes += chunkBuf.length;
      if (entry.receivedBytes > MAX_UPLOAD_BYTES) {
        this.pending.delete(params.uploadId);
        throw new Error(`Upload exceeded ${MAX_UPLOAD_BYTES} bytes limit`);
      }
      entry.receivedChunks.set(params.chunkIndex, chunkBuf);
    }

    if (entry.receivedChunks.size === entry.totalChunks) {
      fs.mkdirSync(path.dirname(entry.targetPath), { recursive: true });
      const ordered: Buffer[] = [];
      for (let i = 0; i < entry.totalChunks; i++) {
        const part = entry.receivedChunks.get(i);
        if (!part) throw new Error(`Missing chunk ${i}`);
        ordered.push(part);
      }
      fs.writeFileSync(entry.targetPath, Buffer.concat(ordered));
      this.pending.delete(params.uploadId);
      return { completed: true, remoteRelativePath: entry.remoteRelativePath };
    }

    return { completed: false };
  }
}

/** Localhost HTTP tunnel forwarder for inline Web Demo previews */
export async function forwardLocalHttpRequest(params: {
  port: number;
  method: string;
  path: string;
  headers: Record<string, string>;
  bodyBase64?: string;
}): Promise<{ status: number; headers: Record<string, string>; bodyBase64: string }> {
  return new Promise((resolve, reject) => {
    const req = http.request(
      {
        hostname: '127.0.0.1',
        port: params.port,
        method: params.method,
        path: params.path,
        headers: { ...params.headers, host: `127.0.0.1:${params.port}` },
        timeout: 10_000,
      },
      (res) => {
        const chunks: Buffer[] = [];
        res.on('data', (c: Buffer) => chunks.push(c));
        res.on('end', () => {
          const outHeaders: Record<string, string> = {};
          for (const [k, v] of Object.entries(res.headers)) {
            if (typeof v === 'string') outHeaders[k] = v;
            else if (Array.isArray(v)) outHeaders[k] = v.join(', ');
          }
          resolve({
            status: res.statusCode ?? 200,
            headers: outHeaders,
            bodyBase64: Buffer.concat(chunks).toString('base64'),
          });
        });
      },
    );
    req.on('error', reject);
    if (params.bodyBase64) {
      req.write(Buffer.from(params.bodyBase64, 'base64'));
    }
    req.end();
  });
}
