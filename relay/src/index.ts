import { startRelayServer } from './server.js';

const port = Number(process.env.PORT || 8787);
const host = process.env.HOST || '0.0.0.0';

const handle = await startRelayServer({ port, host });
console.log(`[pi-pocket-relay] listening on ws://${host}:${handle.port} (health: /health)`);
