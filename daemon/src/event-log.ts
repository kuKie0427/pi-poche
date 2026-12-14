import fs from 'node:fs';
import path from 'node:path';
import type { HostToClientMessage } from '@pi-pocket/shared';

export interface SequencedEvent {
  seq: number;
  ts: number;
  payload: HostToClientMessage;
}

/**
 * Append-only local event log (Source of Truth on host daemon)
 * Enables stateless Relay + lossless reconnect catchup via `sync_since(lastSeq)`.
 */
export class EventLog {
  private seq = 0;
  private readonly filePath: string;
  private readonly ring: SequencedEvent[] = [];
  private readonly maxRingSize: number;

  constructor(filePath: string, maxRingSize = 5000) {
    this.filePath = filePath;
    this.maxRingSize = maxRingSize;
    fs.mkdirSync(path.dirname(filePath), { recursive: true });
    this.loadExisting();
  }

  private loadExisting(): void {
    if (!fs.existsSync(this.filePath)) return;
    const raw = fs.readFileSync(this.filePath, 'utf8');
    const lines = raw.split('\n').filter(Boolean);
    const tail = lines.slice(-this.maxRingSize);
    for (const line of tail) {
      try {
        const entry = JSON.parse(line) as SequencedEvent;
        if (typeof entry.seq === 'number') {
          this.ring.push(entry);
          if (entry.seq > this.seq) this.seq = entry.seq;
        }
      } catch {
        // Ignore partial trailing line
      }
    }
  }

  get latestSeq(): number {
    return this.seq;
  }

  append(payload: HostToClientMessage): SequencedEvent {
    const entry: SequencedEvent = {
      seq: ++this.seq,
      ts: Date.now(),
      payload,
    };
    this.ring.push(entry);
    if (this.ring.length > this.maxRingSize) {
      this.ring.shift();
    }
    fs.appendFileSync(this.filePath, `${JSON.stringify(entry)}\n`, 'utf8');
    return entry;
  }

  since(lastSeq: number): SequencedEvent[] {
    return this.ring.filter((e) => e.seq > lastSeq);
  }
}
