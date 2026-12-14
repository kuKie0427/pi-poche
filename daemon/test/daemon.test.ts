import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import http from 'node:http';
import { EventLog } from '../src/event-log.js';
import {
  ChunkedUploadManager,
  forwardLocalHttpRequest,
  listDirectory,
  readWorkspaceFile,
} from '../src/workspace.js';

test('EventLog persists monotonic seq numbers and replays missed events', () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'pi-pocket-log-'));
  const logFile = path.join(tmpDir, 'events.jsonl');

  const log1 = new EventLog(logFile);
  log1.append({ type: 'pi_rpc_event', sessionId: 's1', event: { step: 1 } });
  log1.append({ type: 'pi_rpc_event', sessionId: 's1', event: { step: 2 } });
  log1.append({ type: 'pi_rpc_event', sessionId: 's1', event: { step: 3 } });
  assert.equal(log1.latestSeq, 3);

  // Simulate daemon restart
  const log2 = new EventLog(logFile);
  assert.equal(log2.latestSeq, 3);
  const missed = log2.since(1);
  assert.equal(missed.length, 2);
  assert.equal(missed[0].seq, 2);
  assert.equal(missed[1].seq, 3);
});

test('ChunkedUploadManager assembles file inside .pi-pocket/uploads and enforces 20MB limit', () => {
  const ws = fs.mkdtempSync(path.join(os.tmpdir(), 'pi-pocket-ws-'));
  const mgr = new ChunkedUploadManager();

  const p1 = mgr.handleChunk({
    workspacePath: ws,
    uploadId: 'u1',
    fileName: 'crash.log',
    chunkIndex: 0,
    totalChunks: 2,
    totalBytes: 10,
    dataBase64: Buffer.from('hello').toString('base64'),
  });
  assert.equal(p1.completed, false);

  const p2 = mgr.handleChunk({
    workspacePath: ws,
    uploadId: 'u1',
    fileName: 'crash.log',
    chunkIndex: 1,
    totalChunks: 2,
    totalBytes: 10,
    dataBase64: Buffer.from('world').toString('base64'),
  });
  assert.equal(p2.completed, true);
  assert.equal(p2.remoteRelativePath, path.join('.pi-pocket', 'uploads', 'crash.log'));
  assert.equal(fs.readFileSync(path.join(ws, p2.remoteRelativePath!), 'utf8'), 'helloworld');

  assert.throws(() =>
    mgr.handleChunk({
      workspacePath: ws,
      uploadId: 'u2',
      fileName: 'huge.bin',
      chunkIndex: 0,
      totalChunks: 1,
      totalBytes: 25 * 1024 * 1024,
      dataBase64: '',
    }),
  );
});

test('workspace FS listing, file reading, and localhost HTTP tunnel work', async () => {
  const ws = fs.mkdtempSync(path.join(os.tmpdir(), 'pi-pocket-fs-'));
  fs.mkdirSync(path.join(ws, 'sub-a'));
  fs.writeFileSync(path.join(ws, 'demo.txt'), 'line1\nline2\nline3');

  const listed = await listDirectory(ws);
  assert.equal(listed.entries.length, 1);
  assert.equal(listed.entries[0].name, 'sub-a');

  const read = await readWorkspaceFile(ws, 'demo.txt', 2);
  assert.equal(read.truncated, true);
  assert.equal(read.totalLines, 3);
  assert.equal(read.content, 'line1\nline2');

  const srv = http.createServer((_, res) => {
    res.writeHead(200, { 'content-type': 'text/plain' });
    res.end('local-demo-ok');
  });
  await new Promise<void>((r) => srv.listen(0, '127.0.0.1', () => r()));
  const port = (srv.address() as any).port;
  try {
    const resp = await forwardLocalHttpRequest({ port, method: 'GET', path: '/', headers: {} });
    assert.equal(resp.status, 200);
    assert.equal(Buffer.from(resp.bodyBase64, 'base64').toString('utf8'), 'local-demo-ok');
  } finally {
    await new Promise<void>((r) => srv.close(() => r()));
  }
});
