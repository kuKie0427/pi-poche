// Interactive Mobile UI Demo for Pi Pocket
// Calm, cardless execution rows + collapsible thinking trace + soft skill pills + rich Markdown

const ICONS = {
  starFilled: '<svg class="svg-icon filled" viewBox="0 0 24 24"><polygon points="12 2 15.09 8.26 22 9.27 17 14.14 18.18 21.02 12 17.77 5.82 21.02 7 14.14 2 9.27 8.91 8.26 12 2"/></svg>',
  starOutline: '<svg class="svg-icon" viewBox="0 0 24 24"><polygon points="12 2 15.09 8.26 22 9.27 17 14.14 18.18 21.02 12 17.77 5.82 21.02 7 14.14 2 9.27 8.91 8.26 12 2"/></svg>',
  folder: '<svg class="svg-icon" viewBox="0 0 24 24"><path d="M22 19a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h5l2 3h9a2 2 0 0 1 2 2z"/></svg>',
  gitBranch: '<svg class="svg-icon" viewBox="0 0 24 24"><line x1="6" y1="3" x2="6" y2="15"/><circle cx="18" cy="6" r="3"/><circle cx="6" cy="18" r="3"/><path d="M18 9a9 9 0 0 1-9 9"/></svg>',
  terminal: '<svg class="svg-icon sm" viewBox="0 0 24 24"><polyline points="4 17 10 11 4 5"/><line x1="12" y1="19" x2="20" y2="19"/></svg>',
  fileText: '<svg class="svg-icon sm" viewBox="0 0 24 24"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><polyline points="14 2 14 8 20 8"/></svg>',
  penLine: '<svg class="svg-icon sm" viewBox="0 0 24 24"><path d="M12 20h9"/><path d="M16.5 3.5a2.12 2.12 0 0 1 3 3L7 19l-4 1 1-4Z"/></svg>',
  phone: '<svg class="svg-icon" viewBox="0 0 24 24"><rect x="5" y="2" width="14" height="20" rx="2"/><line x1="12" y1="18" x2="12.01" y2="18"/></svg>',
  lock: '<svg class="svg-icon" viewBox="0 0 24 24"><rect x="3" y="11" width="18" height="11" rx="2"/><path d="M7 11V7a5 5 0 0 1 10 0v4"/></svg>',
  image: '<svg class="svg-icon" viewBox="0 0 24 24"><rect x="3" y="3" width="18" height="18" rx="2"/><circle cx="8.5" cy="8.5" r="1.5"/><polyline points="21 15 16 10 5 21"/></svg>',
  paperclip: '<svg class="svg-icon" viewBox="0 0 24 24"><path d="m21.44 11.05-9.19 9.19a6 6 0 0 1-8.49-8.49l8.57-8.57A4 4 0 1 1 18 8.84l-8.59 8.57a2 2 0 0 1-2.83-2.83l8.49-8.48"/></svg>',
  zap: '<svg class="svg-icon" viewBox="0 0 24 24"><polygon points="13 2 3 14 12 14 11 22 21 10 12 10 13 2"/></svg>',
  shield: '<svg class="svg-icon" viewBox="0 0 24 24"><path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/></svg>',
  clock: '<svg class="svg-icon" viewBox="0 0 24 24"><circle cx="12" cy="12" r="10"/><polyline points="12 6 12 12 16 14"/></svg>',
  chevron: '<svg class="svg-icon sm chev" viewBox="0 0 24 24"><polyline points="9 18 15 12 9 6"/></svg>',
  sparkle: '<svg class="svg-icon sm" viewBox="0 0 24 24"><path d="M12 3l1.9 5.7L20 10.6l-6.1 1.9L12 18.2l-1.9-5.7L4 10.6l6.1-1.9L12 3z"/></svg>',
  arrowUp: '<svg class="svg-icon" viewBox="0 0 24 24"><line x1="12" y1="19" x2="12" y2="5"/><polyline points="5 12 12 5 19 12"/></svg>',
  stopSquare: '<svg class="svg-icon" viewBox="0 0 24 24"><rect x="6" y="6" width="12" height="12" rx="2"/></svg>',
  copy: '<svg class="svg-icon sm" viewBox="0 0 24 24"><rect x="9" y="9" width="13" height="13" rx="2"/><path d="M5 15H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1"/></svg>',
  check: '<svg class="svg-icon sm" viewBox="0 0 24 24"><polyline points="20 6 9 17 4 12"/></svg>',
  gitFork: '<svg class="svg-icon sm" viewBox="0 0 24 24"><circle cx="12" cy="18" r="3"/><circle cx="6" cy="6" r="3"/><circle cx="18" cy="6" r="3"/><path d="M18 9v1a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2V9"/><line x1="12" y1="12" x2="12" y2="15"/></svg>',
  globe: '<svg class="svg-icon sm" viewBox="0 0 24 24"><circle cx="12" cy="12" r="10"/><line x1="2" y1="12" x2="22" y2="12"/><path d="M12 2a15.3 15.3 0 0 1 4 10 15.3 15.3 0 0 1-4 10 15.3 15.3 0 0 1-4-10 15.3 15.3 0 0 1 4-10z"/></svg>',
};

const MOCK_FILE_CONTENTS = {
  'daemon/src/e2ee.ts': `import crypto from 'node:crypto';

const AAD = Buffer.from('pi-pocket-v1');

export function encryptEnvelope(key: Buffer, payload: unknown) {
  const iv = crypto.randomBytes(12);
  const cipher = crypto.createCipheriv('aes-256-gcm', key, iv);
  cipher.setAAD(AAD);
  const data = Buffer.concat([cipher.update(JSON.stringify(payload), 'utf8'), cipher.final()]);
  return { iv: iv.toString('base64'), tag: cipher.getAuthTag().toString('base64'), data: data.toString('base64') };
}`,
  'relay/src/server.ts': `const HEARTBEAT_MS = 25_000;
const MAX_FRAME_BYTES = 512 * 1024;

ws.on('message', (raw) => {
  if (raw.byteLength > MAX_FRAME_BYTES) return ws.close(1009);
  forwardToRoom(roomId, raw);
});`,
  'shared/src/protocol.ts': `export interface Envelope {
  seq: number;
  iv: string;
  tag: string;
  data: string;
}`,
};

const MOCK_LATENCY_SVG = 'data:image/svg+xml;charset=utf-8,' + encodeURIComponent(`<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 400 180">
  <rect width="400" height="180" fill="#17191d"/>
  <text x="20" y="28" fill="#888c96" font-family="monospace" font-size="11">Relay P50 / P95 Latency (ms)</text>
  <line x1="20" y1="145" x2="380" y2="145" stroke="#2c303a" stroke-width="1"/>
  <line x1="20" y1="95" x2="380" y2="95" stroke="#2c303a" stroke-dasharray="3 4" stroke-width="1"/>
  <polyline fill="none" stroke="#6ec49c" stroke-width="2.2" points="24,126 74,118 124,121 174,110 224,114 274,104 324,108 374,98"/>
  <polyline fill="none" stroke="#d4b48c" stroke-width="1.8" points="24,96 74,84 124,90 174,76 224,80 274,66 324,72 374,62"/>
  <text x="24" y="164" fill="#5e626c" font-family="monospace" font-size="10">00:00</text>
  <text x="184" y="164" fill="#5e626c" font-family="monospace" font-size="10">12:00</text>
  <text x="342" y="164" fill="#5e626c" font-family="monospace" font-size="10">24:00</text>
  <text x="300" y="28" fill="#6ec49c" font-family="monospace" font-size="10">P50 24ms</text>
</svg>`);

const MOCK_LOCALHOST_HTML = `<!doctype html><html><head><meta charset="utf-8"><style>
  body{margin:0;padding:16px;font-family:-apple-system,sans-serif;background:#131417;color:#e6e7ea;font-size:13px;}
  .top{display:flex;justify-content:space-between;align-items:center;margin-bottom:14px;}
  .pill{font-family:monospace;font-size:11px;padding:2px 8px;border-radius:99px;background:rgba(110,196,156,.14);color:#6ec49c;}
  .row{display:flex;gap:8px;align-items:center;margin-top:12px;}
  button{border:1px solid rgba(255,255,255,.12);background:#1f2229;color:#e6e7ea;padding:6px 12px;border-radius:8px;cursor:pointer;font-size:12px;}
  button:active{transform:scale(.97);}
  .val{font-family:monospace;font-size:20px;font-weight:600;min-width:36px;text-align:center;}
</style></head><body>
  <div class="top"><strong>本地 Web Demo</strong><span class="pill">HMR Live</span></div>
  <div style="color:#888c96;font-size:12px;">通过本机环回 E2EE 隧道直接交互：</div>
  <div class="row">
    <button onclick="u(-1)">-1</button>
    <span id="v" class="val">1</span>
    <button onclick="u(1)">+1</button>
    <button onclick="document.getElementById('s').textContent='Ping 21ms · OK'">测延迟</button>
  </div>
  <div id="s" style="margin-top:12px;font-family:monospace;font-size:11px;color:#888c96;">localhost:5173 就绪</div>
  <script>let n=1;function u(d){n+=d;document.getElementById('v').textContent=n;}</script>
</body></html>`;

const TOOL_META = {
  read: { verb: '读取', icon: ICONS.fileText },
  edit: { verb: '编辑', icon: ICONS.penLine },
  bash: { verb: '执行', icon: ICONS.terminal },
  diff: { verb: '变更', icon: ICONS.penLine },
};

const MOCK_HOSTS = [
  { id: 'mbp', name: 'MacBook Pro', online: true, os: 'macOS arm64' },
  { id: 'linux', name: 'Home Linux Rig', online: true, os: 'Linux x64' },
];

const MOCK_FS = {
  '/': [
    { name: 'Users', path: '/Users', git: null },
    { name: 'opt', path: '/opt', git: null },
    { name: 'var', path: '/var', git: null },
  ],
  '/Users': [{ name: 'lanf', path: '/Users/lanf', git: null }],
  '/Users/lanf': [
    { name: 'Projects', path: '/Users/lanf/Projects', git: null },
    { name: 'work', path: '/Users/lanf/work', git: null },
    { name: 'Desktop', path: '/Users/lanf/Desktop', git: null },
  ],
  '/Users/lanf/Projects': [
    { name: 'pi-pocket', path: '/Users/lanf/Projects/pi-pocket', git: 'main' },
    { name: 'orca-chat', path: '/Users/lanf/Projects/orca-chat', git: 'feat/ws-relay' },
    { name: 'notes-cli', path: '/Users/lanf/Projects/notes-cli', git: 'main' },
  ],
  '/Users/lanf/work': [
    { name: 'gateway-service', path: '/Users/lanf/work/gateway-service', git: 'fix/token-refresh' },
  ],
};

const WORKSPACE_FILES = {
  '/Users/lanf/Projects/pi-pocket': [
    'shared/src/protocol.ts',
    'relay/src/server.ts',
    'daemon/src/rpc-manager.ts',
    'daemon/src/e2ee.ts',
    'android/app/MainActivity.kt',
    'README.md',
  ],
  '/Users/lanf/Projects/orca-chat': ['src/ws/client.ts', 'src/ui/ChatStream.tsx', 'package.json'],
  '/Users/lanf/work/gateway-service': ['src/auth/jwt.ts', 'src/auth/jwt.test.ts', 'Dockerfile'],
};

const SLASH_COMMANDS = [
  { cmd: '/model', desc: '切换模型' },
  { cmd: '/thinking', desc: '思考深度' },
  { cmd: '/compact', desc: '压缩上下文' },
  { cmd: '/new', desc: '新建会话' },
  { cmd: '/skill:tdd', desc: 'TDD Skill' },
  { cmd: '/skill:code-review', desc: 'Code Review' },
  { cmd: '/subagent', desc: '派发并行子 Agent' },
];

const INITIAL_SESSIONS = {
  '/Users/lanf/Projects/pi-pocket': [
    {
      id: 'sess-101',
      title: '重构鉴权与中继心跳',
      model: 'claude-sonnet-4-6',
      thinking: 'medium',
      updated: '刚刚',
      source: 'daemon',
      lockedByTerminal: false,
      changes: [
        {
          file: 'daemon/src/e2ee.ts',
          add: 14,
          del: 3,
          diff: [
            '@@ -18,7 +18,18 @@ export function encryptEnvelope(key: Buffer, payload: unknown) {',
            '-  const iv = crypto.randomBytes(12);',
            '+  const iv = crypto.randomBytes(12);',
            '+  const aad = Buffer.from("pi-pocket-v1");',
            '   const cipher = crypto.createCipheriv("aes-256-gcm", key, iv);',
            '+  cipher.setAAD(aad);',
          ],
        },
        {
          file: 'relay/src/server.ts',
          add: 8,
          del: 2,
          diff: [
            '@@ -41,5 +41,11 @@ ws.on("message", (raw) => {',
            '-  forwardToRoom(roomId, raw);',
            '+  if (raw.byteLength > 1024 * 512) return ws.close(1009);',
            '+  forwardToRoom(roomId, raw);',
          ],
        },
      ],
      messages: [
        {
          role: 'user',
          text: '用 /skill:tdd 检查 @daemon/src/e2ee.ts 的 AES-GCM 封装，加上 AAD 校验并跑单测。',
        },
        {
          role: 'assistant',
          thinking: {
            duration: '2.4s',
            live: false,
            text: '先确认 e2ee.ts 当前是否已经对协议版本和设备 ID 做认证关联数据（AAD）绑定。\n如果只在 cipher 侧设置而忘了在 decipher 侧校验，解密会直接抛 auth tag 失败。\n按 TDD 流程先补一条篡改密文与错误 AAD 的失败用例，再补实现并回归全部单测。',
          },
          skill: {
            name: 'tdd',
            meta: '红-绿-重构',
            detail: '已载入技能规则：先写失败测试验证 AAD 校验与密文防篡改，再修改加密实现并确保零回归。',
          },
          tools: [
            {
              kind: 'read',
              label: 'daemon/src/e2ee.ts',
              stat: '42 行',
              lines: ['export function encryptEnvelope(key: Buffer, payload: unknown) {', '  // X25519 derived AES-256-GCM key', '}'],
            },
            {
              kind: 'edit',
              label: 'daemon/src/e2ee.ts',
              add: 14,
              del: 3,
              diff: [
                '-  const iv = crypto.randomBytes(12);',
                '+  const iv = crypto.randomBytes(12);',
                '+  const aad = Buffer.from("pi-pocket-v1");',
                '+  cipher.setAAD(aad);',
              ],
            },
            {
              kind: 'bash',
              label: 'npm test -- e2ee.test.ts',
              stat: 'exit 0',
              lines: ['✓ encrypts & decrypts envelope with AAD (4ms)', '✓ rejects tampered ciphertext (2ms)', 'Test Files  1 passed (1)'],
            },
          ],
          text: `### 变更摘要\n\n已更新 \`daemon/src/e2ee.ts\` 并完成测试验证：\n\n- **AAD 绑定**：在加解密两端统一传入 \`pi-pocket-v1\`，防止跨协议密文重放\n- **帧大小限制**：在 \`relay/src/server.ts\` 增加 512KB 上限保护\n\n| 模块 | 状态 | 耗时 |\n| --- | --- | --- |\n| e2ee.test.ts | PASS | 6ms |\n| protocol.test.ts | PASS | 4ms |\n\n\`\`\`ts\nconst aad = Buffer.from("pi-pocket-v1");\ncipher.setAAD(aad);\n\`\`\``,
        },
        {
          role: 'user',
          text: '顺便把中继的心跳超时从 60s 改成 25s，断线更快感知。',
        },
        {
          role: 'assistant',
          thinking: {
            duration: '1.6s',
            live: false,
            text: '检查 relay/src/server.ts 中的 ping/pong 定时器，把心跳周期调整为 25s，并同步更新客户端重连阈值。',
          },
          tools: [
            {
              kind: 'edit',
              label: 'relay/src/server.ts',
              add: 4,
              del: 2,
              diff: [
                '-const HEARTBEAT_MS = 60_000;',
                '+const HEARTBEAT_MS = 25_000;',
              ],
            },
          ],
          text: '已将中继心跳间隔调整为 `25s`，客户端在连续丢包两次后会主动触发重连并按 `lastSeq` 补发增量事件。',
        },
        {
          role: 'user',
          text: '确认一下 Android 端前台保活服务在弱网下会不会重复建连。',
        },
        {
          role: 'assistant',
          thinking: {
            duration: '1.9s',
            live: false,
            text: '核对连接状态机：需要保证 Connecting 状态下忽略重复的 reconnect 触发，避免同时挂起两条 WebSocket。',
          },
          skill: {
            name: 'code-review',
            meta: '并发检查',
            detail: '已检查弱网重连状态机与幂等锁，确认单实例连接约束。',
          },
          subagents: [
            {
              role: '代码检索',
              model: 'flash',
              status: 'done',
              meta: '4 文件 · 3.1s',
              summary: '定位到 `RelayClient.kt` 与 `ReconnectMutex.kt`，确认所有建连入口均经过同一把协程互斥锁。',
              thinking: '先扫描 android/ 目录下所有引用 WebSocket.newWebSocket 的调用点，确认不存在绕过锁的旁路。',
              tools: [
                { kind: 'read', label: 'android/app/MainActivity.kt', stat: '84 行', lines: ['// RelayClient singleton bound to ForegroundService'] },
              ],
            },
            {
              role: '安全审查',
              model: 'sonnet',
              status: 'done',
              meta: '8.4s',
              summary: '弱网连续触发 `onFailure` 与 `onAvailable` 时，单飞状态机能正确丢弃重复建连请求，无泄漏风险。',
              thinking: '模拟网络抖动时序：ConnectivityManager 回调与 OkHttp onFailure 并发到达，验证 AtomicBoolean 状态转换原子性。',
              tools: [
                { kind: 'bash', label: './gradlew testDebugUnitTest', stat: 'exit 0', lines: ['✓ RelayClientTest > avoids duplicate sockets (18ms)'] },
              ],
            },
          ],
          tools: [
            {
              kind: 'read',
              label: 'android/app/MainActivity.kt',
              stat: '84 行',
              lines: ['// Single-flight WebSocket reconnect mutex verified'],
            },
          ],
          text: '已确认 `RelayClient` 使用单飞互斥锁（Single-Flight Mutex），弱网抖动时不会建立重复 WebSocket 连接。',
        },
        {
          role: 'user',
          text: '把延迟图、@daemon/src/e2ee.ts 还有本地 5173 预览页贴进来我看一下。',
        },
        {
          role: 'assistant',
          thinking: {
            duration: '1.2s',
            live: false,
            text: '生成延迟趋势图并挂载 localhost:5173 的 E2EE 隧道内联预览，同时附上 @daemon/src/e2ee.ts 引用。',
          },
          previews: [
            {
              kind: 'file',
              path: 'daemon/src/e2ee.ts',
              meta: '11 行',
            },
            {
              kind: 'image',
              src: MOCK_LATENCY_SVG,
              caption: 'relay-latency.svg · 24ms P50',
            },
            {
              kind: 'web',
              url: 'http://localhost:5173',
              tunnel: '127.0.0.1:49201 ⇄ E2EE ⇄ :5173',
              srcdoc: MOCK_LOCALHOST_HTML,
            },
          ],
          text: '已挂载内联预览：图片支持点击放大，本地 Demo 可直接点按交互，点击 @daemon/src/e2ee.ts 可直接查看源码。',
        },
      ],
    },
    {
      id: 'sess-102',
      title: '协议字段对齐',
      model: 'gemini-4-hydrogen',
      thinking: 'high',
      updated: '18m',
      source: 'terminal',
      lockedByTerminal: true,
      changes: [],
      messages: [
        { role: 'user', text: '核对 @shared/src/protocol.ts 里的 seq 字段。' },
        { role: 'assistant', text: '当前会话由 **本地终端** 独占写入中。' },
      ],
    },
  ],
  '/Users/lanf/Projects/orca-chat': [
    {
      id: 'sess-201',
      title: 'WebSocket 心跳重连修复',
      model: 'claude-sonnet-4-6',
      thinking: 'medium',
      updated: '1h',
      source: 'daemon',
      lockedByTerminal: false,
      changes: [],
      messages: [
        { role: 'user', text: '检查 @src/ws/client.ts 的重连退避逻辑。' },
        {
          role: 'assistant',
          thinking: { duration: '1.1s', live: false, text: '检查指数退避上限及重连成功后 attempt 计数器是否正确归零。' },
          text: '已确认指数退避上限为 `30s`，并补充了断网状态重置。',
        },
      ],
    },
  ],
};

const DEFAULT_SETTINGS = {
  colorScheme: 'system',             // 'system' | 'light' | 'dark'
  fontSize: 'md',                    // 'sm' | 'md' | 'lg'
  codeWrap: 'scroll',                // 'scroll' | 'wrap'
  thinkingDisplay: 'live-only',      // 'always-open' | 'live-only' | 'always-collapsed'
  toolDisplay: 'always-collapsed',   // 'always-open' | 'live-only' | 'always-collapsed'
  skillDisplay: 'always-collapsed',  // 'always-open' | 'always-collapsed'
  subagentDisplay: 'live-only',      // 'always-open' | 'live-only' | 'always-collapsed'
  showJumpRail: 'on',                // 'on' | 'off'
  defaultApproval: 'auto',           // 'auto' | 'gate'
  autoScroll: 'on',                  // 'on' | 'off'
  enterToSend: 'on',                 // 'on' | 'off'
};

function loadSettings() {
  try {
    const stored = JSON.parse(localStorage.getItem('pi-pocket-demo-settings') || '{}');
    const savedScheme = localStorage.getItem('color-scheme');
    const colorScheme = savedScheme === 'light' || savedScheme === 'dark' ? savedScheme : 'system';
    return { ...DEFAULT_SETTINGS, ...stored, colorScheme };
  } catch {
    return { ...DEFAULT_SETTINGS };
  }
}

function applyAppearanceSettings(settings) {
  const meta = document.querySelector('meta[name="color-scheme"]');
  if (meta) {
    meta.content = settings.colorScheme === 'system' ? 'light dark' : settings.colorScheme;
  }
  document.documentElement.dataset.fontSize = settings.fontSize;
  document.documentElement.dataset.codeWrap = settings.codeWrap;
}

function saveSettings(settings) {
  try {
    if (settings.colorScheme === 'system') {
      localStorage.removeItem('color-scheme');
    } else {
      localStorage.setItem('color-scheme', settings.colorScheme);
    }
    localStorage.setItem('pi-pocket-demo-settings', JSON.stringify(settings));
  } catch {}
  applyAppearanceSettings(settings);
}

let state = {
  hostId: 'mbp',
  favorites: ['/Users/lanf/Projects/pi-pocket', '/Users/lanf/Projects/orca-chat'],
  currentPath: '/Users/lanf/Projects',
  selectedWs: '/Users/lanf/Projects/pi-pocket',
  sessions: structuredClone(INITIAL_SESSIONS),
  activeSessionId: 'sess-101',
  approvalGate: false,
  isStreaming: false,
  queuedMessages: [],
  pendingAttachments: [],
  seq: 142,
  offline: false,
  settings: loadSettings(),
  returnScreenFromSettings: null,
};

const screenWorkspaces = document.getElementById('screenWorkspaces');
const screenSessions = document.getElementById('screenSessions');
const screenChat = document.getElementById('screenChat');
const screenSettings = document.getElementById('screenSettings');

let toastTimer = null;
function showToast(text) {
  const el = document.getElementById('toast');
  el.textContent = text;
  el.hidden = false;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => { el.hidden = true; }, 1800);
}

// Smooth disclosure helper (progressive enhancement via interpolate-size + aria-expanded sync)
function wireSmoothToggle(triggerBtn, collapseEl, initialOpen = false) {
  let open = initialOpen;
  triggerBtn.setAttribute('aria-expanded', String(open));
  collapseEl.classList.toggle('is-open', open);
  collapseEl.hidden = !open;

  triggerBtn.addEventListener('click', () => {
    open = !open;
    triggerBtn.setAttribute('aria-expanded', String(open));
    if (open) {
      collapseEl.hidden = false;
      requestAnimationFrame(() => collapseEl.classList.add('is-open'));
    } else {
      collapseEl.classList.remove('is-open');
      const transitions = collapseEl.getAnimations().filter((a) => a instanceof CSSTransition);
      if (transitions.length) {
        Promise.allSettled(transitions.map((t) => t.finished)).then(() => {
          if (!open) collapseEl.hidden = true;
        });
      } else {
        collapseEl.hidden = true;
      }
    }
  });
}

// Safe DOM-based Markdown Renderer
function renderInlineMarkdown(text) {
  const frag = document.createDocumentFragment();
  const tokenRe = /(\*\*[^*]+\*\*|`[^`]+`|~~[^~]+~~|\*[^*]+\*|\[[^\]]+\]\(https?:\/\/[^)]+\)|@[a-zA-Z0-9._/-]+)/g;
  let lastIdx = 0;
  let match;

  while ((match = tokenRe.exec(text)) !== null) {
    if (match.index > lastIdx) {
      frag.appendChild(document.createTextNode(text.slice(lastIdx, match.index)));
    }
    const tok = match[0];
    if (tok.startsWith('**') && tok.endsWith('**')) {
      const el = document.createElement('strong');
      el.textContent = tok.slice(2, -2);
      frag.appendChild(el);
    } else if (tok.startsWith('`') && tok.endsWith('`')) {
      const innerText = tok.slice(1, -1);
      if (MOCK_FILE_CONTENTS[innerText] || /^[a-zA-Z0-9._-]+\/[a-zA-Z0-9._/-]+\.[a-zA-Z0-9]+$/.test(innerText)) {
        const btn = document.createElement('button');
        btn.type = 'button';
        btn.className = 'file-ref-btn';
        btn.textContent = innerText;
        btn.addEventListener('click', () => openFilePreviewModal(innerText));
        frag.appendChild(btn);
      } else {
        const el = document.createElement('code');
        el.className = 'inline-code';
        el.textContent = innerText;
        frag.appendChild(el);
      }
    } else if (tok.startsWith('~~') && tok.endsWith('~~')) {
      const el = document.createElement('del');
      el.textContent = tok.slice(2, -2);
      frag.appendChild(el);
    } else if (tok.startsWith('*') && tok.endsWith('*')) {
      const el = document.createElement('em');
      el.textContent = tok.slice(1, -1);
      frag.appendChild(el);
    } else if (tok.startsWith('[')) {
      const linkMatch = tok.match(/^\[([^\]]+)\]\((https?:\/\/[^)]+)\)$/);
      if (linkMatch) {
        const a = document.createElement('a');
        a.href = linkMatch[2];
        a.target = '_blank';
        a.rel = 'noopener noreferrer';
        a.textContent = linkMatch[1];
        frag.appendChild(a);
      } else {
        frag.appendChild(document.createTextNode(tok));
      }
    } else if (tok.startsWith('@')) {
      const btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'file-ref-btn';
      btn.textContent = tok;
      const filePath = tok.slice(1);
      btn.addEventListener('click', () => openFilePreviewModal(filePath));
      frag.appendChild(btn);
    }
    lastIdx = tokenRe.lastIndex;
  }

  if (lastIdx < text.length) {
    frag.appendChild(document.createTextNode(text.slice(lastIdx)));
  }
  return frag;
}

function renderMarkdownElement(md) {
  const root = document.createElement('div');
  root.className = 'markdown-body';
  const lines = md.replace(/\r\n/g, '\n').split('\n');
  let i = 0;

  while (i < lines.length) {
    const line = lines[i];

    if (line.trim().startsWith('```')) {
      const lang = line.trim().slice(3).trim() || 'text';
      const codeLines = [];
      i++;
      while (i < lines.length && !lines[i].trim().startsWith('```')) {
        codeLines.push(lines[i]);
        i++;
      }
      i++;
      const block = document.createElement('div');
      block.className = 'md-code-block';
      const head = document.createElement('div');
      head.className = 'md-code-head';
      const langSpan = document.createElement('span');
      langSpan.textContent = lang;
      const copyBtn = document.createElement('button');
      copyBtn.type = 'button';
      copyBtn.className = 'md-copy-btn';
      copyBtn.textContent = '复制';
      const codeText = codeLines.join('\n');
      copyBtn.addEventListener('click', () => {
        navigator.clipboard?.writeText(codeText).catch(() => {});
        copyBtn.textContent = '已复制';
        setTimeout(() => { copyBtn.textContent = '复制'; }, 1200);
      });
      head.append(langSpan, copyBtn);

      const pre = document.createElement('pre');
      const codeEl = document.createElement('code');
      codeEl.textContent = codeText;
      pre.appendChild(codeEl);
      block.append(head, pre);
      root.appendChild(block);
      continue;
    }

    if (line.trim().startsWith('|') && i + 1 < lines.length && /^\|[\s:-|]+\|$/.test(lines[i + 1].trim())) {
      const parseRow = (r) => r.trim().slice(1, -1).split('|').map((c) => c.trim());
      const headers = parseRow(line);
      i += 2;
      const rows = [];
      while (i < lines.length && lines[i].trim().startsWith('|')) {
        rows.push(parseRow(lines[i]));
        i++;
      }
      const wrap = document.createElement('div');
      wrap.className = 'md-table-wrap';
      const table = document.createElement('table');
      const thead = document.createElement('thead');
      const hr = document.createElement('tr');
      headers.forEach((h) => {
        const th = document.createElement('th');
        th.appendChild(renderInlineMarkdown(h));
        hr.appendChild(th);
      });
      thead.appendChild(hr);
      const tbody = document.createElement('tbody');
      rows.forEach((r) => {
        const tr = document.createElement('tr');
        r.forEach((cell) => {
          const td = document.createElement('td');
          td.appendChild(renderInlineMarkdown(cell));
          tr.appendChild(td);
        });
        tbody.appendChild(tr);
      });
      table.append(thead, tbody);
      wrap.appendChild(table);
      root.appendChild(wrap);
      continue;
    }

    const headingMatch = line.match(/^(#{1,3})\s+(.+)$/);
    if (headingMatch) {
      const h = document.createElement(`h${headingMatch[1].length}`);
      h.appendChild(renderInlineMarkdown(headingMatch[2]));
      root.appendChild(h);
      i++;
      continue;
    }

    if (/^---+$/.test(line.trim())) {
      root.appendChild(document.createElement('hr'));
      i++;
      continue;
    }

    if (line.trim().startsWith('> ')) {
      const bq = document.createElement('blockquote');
      const quoteLines = [];
      while (i < lines.length && lines[i].trim().startsWith('> ')) {
        quoteLines.push(lines[i].trim().slice(2));
        i++;
      }
      bq.appendChild(renderInlineMarkdown(quoteLines.join(' ')));
      root.appendChild(bq);
      continue;
    }

    if (/^\s*[-*]\s+/.test(line)) {
      const ul = document.createElement('ul');
      while (i < lines.length && /^\s*[-*]\s+/.test(lines[i])) {
        const li = document.createElement('li');
        li.appendChild(renderInlineMarkdown(lines[i].replace(/^\s*[-*]\s+/, '')));
        ul.appendChild(li);
        i++;
      }
      root.appendChild(ul);
      continue;
    }

    if (/^\s*\d+\.\s+/.test(line)) {
      const ol = document.createElement('ol');
      while (i < lines.length && /^\s*\d+\.\s+/.test(lines[i])) {
        const li = document.createElement('li');
        li.appendChild(renderInlineMarkdown(lines[i].replace(/^\s*\d+\.\s+/, '')));
        ol.appendChild(li);
        i++;
      }
      root.appendChild(ol);
      continue;
    }

    if (!line.trim()) {
      i++;
      continue;
    }

    const paraLines = [];
    while (
      i < lines.length &&
      lines[i].trim() &&
      !lines[i].trim().startsWith('```') &&
      !/^(#{1,3})\s+/.test(lines[i]) &&
      !/^\s*[-*]\s+/.test(lines[i]) &&
      !/^\s*\d+\.\s+/.test(lines[i]) &&
      !lines[i].trim().startsWith('> ') &&
      !/^---+$/.test(lines[i].trim())
    ) {
      if (lines[i].trim().startsWith('|') && i + 1 < lines.length && /^\|[\s:-|]+\|$/.test(lines[i + 1].trim())) {
        break;
      }
      paraLines.push(lines[i]);
      i++;
    }
    if (paraLines.length === 0) {
      i++;
      continue;
    }
    const p = document.createElement('p');
    p.appendChild(renderInlineMarkdown(paraLines.join(' ')));
    root.appendChild(p);
  }

  return root;
}

// Dialog fallbacks per modern-web-guidance
function setupDialogFallbacks() {
  document.querySelectorAll('dialog[closedby="any"]').forEach((dialog) => {
    if (!('closedBy' in HTMLDialogElement.prototype)) {
      dialog.addEventListener('click', (event) => {
        if (event.target !== dialog) return;
        const rect = dialog.getBoundingClientRect();
        const inside =
          rect.top <= event.clientY &&
          event.clientY <= rect.top + rect.height &&
          rect.left <= event.clientX &&
          event.clientX <= rect.left + rect.width;
        if (!inside) dialog.close();
      });
    }
  });
  document.querySelectorAll('.close-dlg').forEach((btn) => {
    btn.addEventListener('click', () => {
      document.getElementById(btn.dataset.close)?.close();
    });
  });
}

function showScreen(target) {
  [screenWorkspaces, screenSessions, screenChat, screenSettings].forEach((s) => {
    const active = s === target;
    s.hidden = !active;
    s.classList.toggle('active', active);
  });
}

function openSettings(fromScreen) {
  state.returnScreenFromSettings = fromScreen;
  renderSettings();
  showScreen(screenSettings);
}

function renderSettings() {
  document.querySelectorAll('.segmented[data-setting]').forEach((group) => {
    const key = group.dataset.setting;
    const current = state.settings[key];
    group.querySelectorAll('.seg-btn').forEach((btn) => {
      const active = btn.dataset.value === current;
      btn.classList.toggle('active', active);
      btn.setAttribute('aria-checked', String(active));
    });
  });
}

function bumpSeq(delta = 1) {
  state.seq += delta;
  document.getElementById('seqBadge').textContent = `#${state.seq}`;
}

function getActiveSession() {
  const list = state.sessions[state.selectedWs] || [];
  return list.find((s) => s.id === state.activeSessionId) || list[0];
}

function findGitForPath(path) {
  for (const entries of Object.values(MOCK_FS)) {
    const found = entries.find((e) => e.path === path);
    if (found?.git) return found.git;
  }
  return null;
}

// Screen 1
function renderWorkspaces() {
  const host = MOCK_HOSTS.find((h) => h.id === state.hostId);
  document.getElementById('currentHostName').textContent = host.name;

  const favEl = document.getElementById('favoriteList');
  favEl.innerHTML = '';
  state.favorites.forEach((path) => {
    const name = path.split('/').pop();
    const git = findGitForPath(path);
    const btn = document.createElement('button');
    btn.type = 'button';
    btn.className = 'item-card';
    btn.innerHTML = `
      <div class="item-card-main">
        <div class="item-title">
          <span class="title-with-icon">${ICONS.starFilled}<span>${name}</span></span>
          ${git ? `<span class="git-pill title-with-icon">${ICONS.gitBranch}<span>${git}</span></span>` : ''}
        </div>
        <div class="item-sub mono-dim">${path}</div>
      </div>
      <span>›</span>
    `;
    btn.addEventListener('click', () => openWorkspace(path));
    favEl.appendChild(btn);
  });

  renderBreadcrumbs();
  renderFsList();
}

function renderBreadcrumbs() {
  const bc = document.getElementById('fsBreadcrumbs');
  bc.innerHTML = '';
  const parts = state.currentPath === '/' ? [''] : state.currentPath.split('/');
  let acc = '';
  parts.forEach((part, idx) => {
    const label = idx === 0 ? '/' : part;
    acc = idx === 0 ? '/' : `${acc === '/' ? '' : acc}/${part}`;
    const targetPath = acc;
    const btn = document.createElement('button');
    btn.type = 'button';
    btn.className = 'crumb-btn';
    btn.textContent = label;
    btn.addEventListener('click', () => {
      state.currentPath = targetPath;
      renderBreadcrumbs();
      renderFsList();
    });
    bc.appendChild(btn);
    if (idx < parts.length - 1 && idx > 0) {
      const sep = document.createElement('span');
      sep.textContent = '/';
      bc.appendChild(sep);
    }
  });
}

function renderFsList() {
  const listEl = document.getElementById('fsList');
  listEl.innerHTML = '';
  const entries = MOCK_FS[state.currentPath] || [];
  if (entries.length === 0) {
    const row = document.createElement('div');
    row.className = 'fs-row';
    const msg = document.createElement('span');
    msg.className = 'mono-dim';
    msg.style.fontSize = '12px';
    msg.textContent = '空目录';
    const openBtn = document.createElement('button');
    openBtn.type = 'button';
    openBtn.className = 'select-ws-btn';
    openBtn.textContent = '选为工作区';
    openBtn.addEventListener('click', () => openWorkspace(state.currentPath));
    row.append(msg, openBtn);
    listEl.appendChild(row);
    return;
  }
  entries.forEach((entry) => {
    const isFav = state.favorites.includes(entry.path);
    const row = document.createElement('div');
    row.className = 'fs-row';
    row.innerHTML = `
      <button type="button" class="fs-name-btn">
        ${ICONS.folder}
        <span>${entry.name}</span>
        ${entry.git ? `<span class="git-pill title-with-icon">${ICONS.gitBranch}<span>${entry.git}</span></span>` : ''}
      </button>
      <div class="fs-actions">
        <button type="button" class="star-btn ${isFav ? 'active' : ''}" aria-label="收藏">${isFav ? ICONS.starFilled : ICONS.starOutline}</button>
        <button type="button" class="select-ws-btn">打开</button>
      </div>
    `;
    row.querySelector('.fs-name-btn').addEventListener('click', () => {
      if (MOCK_FS[entry.path]) {
        state.currentPath = entry.path;
        renderBreadcrumbs();
        renderFsList();
      } else {
        openWorkspace(entry.path);
      }
    });
    row.querySelector('.star-btn').addEventListener('click', () => {
      if (isFav) {
        state.favorites = state.favorites.filter((p) => p !== entry.path);
      } else {
        state.favorites.push(entry.path);
      }
      renderWorkspaces();
    });
    row.querySelector('.select-ws-btn').addEventListener('click', () => openWorkspace(entry.path));
    listEl.appendChild(row);
  });
}

// Screen 2
function openWorkspace(path) {
  state.selectedWs = path;
  const name = path.split('/').pop() || '/';
  const git = findGitForPath(path);
  document.getElementById('wsTitle').textContent = name;
  document.getElementById('wsPath').textContent = path.replace('/Users/lanf', '~');
  document.getElementById('wsBranch').innerHTML = git ? `<span class="title-with-icon">${ICONS.gitBranch}<span>${git}</span></span>` : '—';
  renderSessions();
  showScreen(screenSessions);
}

function renderSessions() {
  const listEl = document.getElementById('sessionList');
  listEl.innerHTML = '';
  const list = state.sessions[state.selectedWs] || [];
  if (list.length === 0) {
    listEl.innerHTML = `<div class="item-card"><div class="item-card-main"><div class="item-title">暂无会话</div><div class="item-sub">点击右上角「+ 新建」开始</div></div></div>`;
    return;
  }
  list.forEach((sess) => {
    const btn = document.createElement('button');
    btn.type = 'button';
    btn.className = 'item-card';
    const srcIcon = sess.source === 'terminal' ? ICONS.terminal : ICONS.phone;
    btn.innerHTML = `
      <div class="item-card-main">
        <div class="item-title">
          <span class="title-with-icon">${srcIcon}<span>${sess.title}</span></span>
          ${sess.lockedByTerminal ? `<span class="lock-pill title-with-icon">${ICONS.lock}<span>占用中</span></span>` : ''}
        </div>
        <div class="item-sub mono-dim">${sess.model} · ${sess.thinking} · ${sess.updated}</div>
      </div>
      <span>›</span>
    `;
    btn.addEventListener('click', () => openSession(sess.id));
    listEl.appendChild(btn);
  });
}

function shouldExpandThinking(thinking) {
  const mode = state.settings.thinkingDisplay;
  if (mode === 'always-open') return true;
  if (mode === 'always-collapsed') return false;
  return Boolean(thinking.live);
}

function shouldExpandTool(tool, overrideOpen) {
  if (typeof overrideOpen === 'boolean') return overrideOpen;
  const mode = state.settings.toolDisplay;
  if (mode === 'always-open') return true;
  if (mode === 'always-collapsed') return false;
  return Boolean(tool.live);
}

function shouldExpandSkill() {
  return state.settings.skillDisplay === 'always-open';
}

function shouldExpandSubagent(sub) {
  const mode = state.settings.subagentDisplay;
  if (mode === 'always-open') return true;
  if (mode === 'always-collapsed') return false;
  return sub.status === 'running';
}

function openSubagentModal(sub) {
  const dlg = document.getElementById('dlgPreview');
  document.getElementById('dlgPreviewTitle').textContent = `${sub.role} · ${sub.model}`;
  const body = document.getElementById('dlgPreviewBody');
  body.innerHTML = '';

  const stack = document.createElement('div');
  stack.className = 'subagent-modal-stack';

  if (sub.thinking) {
    stack.appendChild(createThinkingBlock({ duration: sub.meta || '—', live: sub.status === 'running', text: sub.thinking }));
  }
  if (sub.tools?.length) {
    const group = document.createElement('div');
    group.className = 'tool-group';
    sub.tools.forEach((t) => group.appendChild(createToolRow(t, true)));
    stack.appendChild(group);
  }
  if (sub.summary) {
    stack.appendChild(renderMarkdownElement(sub.summary));
  }

  body.appendChild(stack);
  dlg.showModal();
}

function createSubagentRow(sub) {
  const item = document.createElement('div');
  item.className = 'subagent-item';

  const btn = document.createElement('button');
  btn.type = 'button';
  btn.className = 'subagent-row-btn';
  const dotCls = sub.status === 'running' ? 'running' : sub.status === 'error' ? 'error' : '';
  const rightText = sub.status === 'running' ? '运行中' : (sub.meta || '完成');

  btn.innerHTML = `
    <span class="subagent-left">
      <span class="sub-dot ${dotCls}"></span>
      <span class="sub-role"></span>
      <span class="sub-model"></span>
    </span>
    <span class="sub-right"><span></span>${ICONS.chevron}</span>
  `;
  btn.querySelector('.sub-role').textContent = sub.role;
  btn.querySelector('.sub-model').textContent = sub.model;
  btn.querySelector('.sub-right span').textContent = rightText;

  const collapse = document.createElement('div');
  collapse.className = 'smooth-collapse';
  const inner = document.createElement('div');
  inner.className = 'smooth-collapse-inner';
  const well = document.createElement('div');
  well.className = 'subagent-well';

  well.appendChild(renderMarkdownElement(sub.summary || '正在独立上下文中执行…'));

  const foot = document.createElement('div');
  foot.className = 'subagent-well-foot';
  const countSpan = document.createElement('span');
  countSpan.className = 'mono-dim';
  countSpan.textContent = `${sub.tools?.length || 0} 步工具`;
  const fullBtn = document.createElement('button');
  fullBtn.type = 'button';
  fullBtn.className = 'mini-ghost-btn';
  fullBtn.textContent = '完整过程 ›';
  fullBtn.addEventListener('click', () => openSubagentModal(sub));
  foot.append(countSpan, fullBtn);

  well.appendChild(foot);
  inner.appendChild(well);
  collapse.appendChild(inner);

  wireSmoothToggle(btn, collapse, shouldExpandSubagent(sub));
  item.append(btn, collapse);
  return item;
}

// Screen 3: Chat Components (Thinking + Skill Pill + Cardless Tool Rows)
function createThinkingBlock(thinking) {
  const wrap = document.createElement('div');
  wrap.className = 'thinking-block';

  const btn = document.createElement('button');
  btn.type = 'button';
  btn.className = 'thinking-trigger';
  const labelText = thinking.live ? '正在思考' : `思考了 ${thinking.duration}`;
  btn.innerHTML = `<span class="thinking-label ${thinking.live ? 'is-live' : ''}">${labelText}</span>${ICONS.chevron}`;

  const collapse = document.createElement('div');
  collapse.className = 'smooth-collapse';
  const inner = document.createElement('div');
  inner.className = 'smooth-collapse-inner';
  const body = document.createElement('div');
  body.className = 'thinking-content';
  body.textContent = thinking.text;
  inner.appendChild(body);
  collapse.appendChild(inner);

  wireSmoothToggle(btn, collapse, shouldExpandThinking(thinking));
  wrap.append(btn, collapse);
  return wrap;
}

function createSkillBlock(skill) {
  const wrap = document.createElement('div');
  wrap.className = 'skill-block';

  const pill = document.createElement('button');
  pill.type = 'button';
  pill.className = 'skill-pill';
  pill.innerHTML = `${ICONS.sparkle}<span>${skill.name}</span>${skill.meta ? `<span class="skill-meta">${skill.meta}</span>` : ''}`;

  const collapse = document.createElement('div');
  collapse.className = 'smooth-collapse';
  const inner = document.createElement('div');
  inner.className = 'smooth-collapse-inner';
  const detail = document.createElement('div');
  detail.className = 'skill-detail-well';
  detail.textContent = skill.detail;
  inner.appendChild(detail);
  collapse.appendChild(inner);

  wireSmoothToggle(pill, collapse, shouldExpandSkill());
  wrap.append(pill, collapse);
  return wrap;
}

function createToolRow(tool, overrideOpen) {
  const meta = TOOL_META[tool.kind] || { verb: tool.kind, icon: ICONS.terminal };
  const item = document.createElement('div');
  item.className = 'tool-item';

  const btn = document.createElement('button');
  btn.type = 'button';
  btn.className = 'tool-row-btn';

  let statHtml = '';
  if (typeof tool.add === 'number' || typeof tool.del === 'number') {
    statHtml = `<span class="stat-add">+${tool.add || 0}</span><span class="stat-del">-${tool.del || 0}</span>`;
  } else if (tool.stat) {
    statHtml = `<span class="stat-dim">${tool.stat}</span>`;
  }

  btn.innerHTML = `
    <span class="tool-row-left">
      ${meta.icon}
      <span class="tool-verb">${meta.verb}</span>
      <span class="tool-target"></span>
    </span>
    <span class="tool-row-right">${statHtml}${ICONS.chevron}</span>
  `;
  btn.querySelector('.tool-target').textContent = tool.label;

  const collapse = document.createElement('div');
  collapse.className = 'smooth-collapse';
  const inner = document.createElement('div');
  inner.className = 'smooth-collapse-inner';
  const well = document.createElement('div');
  well.className = 'tool-well';

  if (tool.diff) {
    tool.diff.forEach((line) => {
      const d = document.createElement('div');
      d.className = `diff-line ${line.startsWith('+') ? 'add' : line.startsWith('-') ? 'del' : ''}`;
      d.textContent = line;
      well.appendChild(d);
    });
  } else if (tool.lines) {
    well.textContent = tool.lines.join('\n');
  }

  inner.appendChild(well);
  collapse.appendChild(inner);
  wireSmoothToggle(btn, collapse, shouldExpandTool(tool, overrideOpen));

  item.append(btn, collapse);
  return item;
}

function forkSessionAt(msgIndex) {
  const sess = getActiveSession();
  const baseTitle = sess.title.replace(/^分支 · /, '');
  const newId = `fork-${Date.now().toString().slice(-4)}`;
  const forked = {
    id: newId,
    title: `分支 · ${baseTitle}`,
    model: sess.model,
    thinking: sess.thinking,
    updated: '刚刚',
    source: 'daemon',
    lockedByTerminal: false,
    changes: structuredClone(sess.changes),
    messages: structuredClone(sess.messages.slice(0, msgIndex + 1)),
  };
  const list = (state.sessions[state.selectedWs] ||= []);
  list.unshift(forked);
  bumpSeq();
  openSession(newId);
  showToast('已创建分支会话');
}

function createAssistantActions(msg, msgIndex) {
  const row = document.createElement('div');
  row.className = 'assistant-actions';

  if (msg.text) {
    const copyBtn = document.createElement('button');
    copyBtn.type = 'button';
    copyBtn.className = 'action-ghost-btn';
    copyBtn.innerHTML = `${ICONS.copy}<span>复制</span>`;
    copyBtn.addEventListener('click', () => {
      navigator.clipboard?.writeText(msg.text).catch(() => {});
      copyBtn.classList.add('done');
      copyBtn.innerHTML = `${ICONS.check}<span>已复制</span>`;
      showToast('已复制最后一条文本');
      setTimeout(() => {
        copyBtn.classList.remove('done');
        copyBtn.innerHTML = `${ICONS.copy}<span>复制</span>`;
      }, 1300);
    });
    row.appendChild(copyBtn);
  }

  const forkBtn = document.createElement('button');
  forkBtn.type = 'button';
  forkBtn.className = 'action-ghost-btn';
  forkBtn.innerHTML = `${ICONS.gitFork}<span>分支</span>`;
  forkBtn.addEventListener('click', () => forkSessionAt(msgIndex));
  row.appendChild(forkBtn);

  return row;
}

function openSession(id) {
  state.activeSessionId = id;
  const sess = getActiveSession();
  const wsName = state.selectedWs.split('/').pop();
  const git = findGitForPath(state.selectedWs);
  document.getElementById('chatTitle').textContent = sess.title;
  document.getElementById('chatModelBadge').textContent = sess.model.replace('claude-', '').replace('-4-6', '');
  document.getElementById('chatWsLabel').textContent = `${wsName}${git ? ` · ${git}` : ''}`;
  document.getElementById('changesCount').textContent = String(sess.changes.length);
  renderChatStream();
  showScreen(screenChat);
}

function buildMessageNode(msg, msgIndex, animate = false) {
  const wrap = document.createElement('div');
  wrap.className = `msg ${msg.role}${animate ? ' is-new' : ''}`;
  wrap.dataset.msgIndex = String(msgIndex);

  if (msg.role === 'user') {
    wrap.dataset.userText = msg.text;
    if (msg.attachments?.length) {
      msg.attachments.forEach((att) => {
        if (att.kind === 'image' && att.url) {
          const btn = createInlinePreview({ kind: 'image', src: att.url, caption: att.name });
          if (btn) wrap.appendChild(btn);
        } else {
          const attDiv = document.createElement('div');
          attDiv.className = 'msg-img-preview mono-dim title-with-icon';
          attDiv.innerHTML = `${att.kind === 'image' ? ICONS.image : ICONS.paperclip}<span></span>`;
          attDiv.querySelector('span').textContent = att.kind === 'image' ? att.name : att.remotePath;
          wrap.appendChild(attDiv);
        }
      });
    }
    const bubble = document.createElement('div');
    bubble.className = 'bubble-user';
    const userRe = /(@[a-zA-Z0-9._/-]+)/g;
    let last = 0;
    let m;
    while ((m = userRe.exec(msg.text)) !== null) {
      if (m.index > last) bubble.appendChild(document.createTextNode(msg.text.slice(last, m.index)));
      const btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'file-ref-btn';
      btn.textContent = m[0];
      const fp = m[0].slice(1);
      btn.addEventListener('click', () => openFilePreviewModal(fp));
      bubble.appendChild(btn);
      last = userRe.lastIndex;
    }
    if (last < msg.text.length) bubble.appendChild(document.createTextNode(msg.text.slice(last)));
    wrap.appendChild(bubble);
    if (msg.queued) {
      const tag = document.createElement('span');
      tag.className = 'msg-tag title-with-icon';
      tag.innerHTML = `${ICONS.clock}<span>Steer 排队</span>`;
      wrap.appendChild(tag);
    }
  } else {
    populateAssistantNode(wrap, msg, msgIndex);
  }
  return wrap;
}

function buildCodeLinesPre(filePath) {
  const content = MOCK_FILE_CONTENTS[filePath] || `// ${filePath}\n// 演示模式：实际运行时由 Daemon 经 E2EE 拉取本地文件内容`;
  const pre = document.createElement('pre');
  pre.className = 'file-code-view';
  content.split('\n').forEach((line, idx) => {
    const row = document.createElement('div');
    const num = document.createElement('span');
    num.className = 'file-line-num';
    num.textContent = String(idx + 1);
    row.append(num, document.createTextNode(line));
    pre.appendChild(row);
  });
  return pre;
}

function openFilePreviewModal(filePath) {
  const dlg = document.getElementById('dlgPreview');
  document.getElementById('dlgPreviewTitle').textContent = filePath;
  const body = document.getElementById('dlgPreviewBody');
  body.innerHTML = '';
  body.appendChild(buildCodeLinesPre(filePath));
  dlg.showModal();
}

function openImagePreviewModal(src, caption) {
  const dlg = document.getElementById('dlgPreview');
  document.getElementById('dlgPreviewTitle').textContent = caption || '图片预览';
  const body = document.getElementById('dlgPreviewBody');
  body.innerHTML = '';
  const img = document.createElement('img');
  img.src = src;
  img.alt = caption || '预览图片';
  body.appendChild(img);
  dlg.showModal();
}

function openWebPreviewModal(url, srcdoc) {
  const dlg = document.getElementById('dlgPreview');
  document.getElementById('dlgPreviewTitle').textContent = url;
  const body = document.getElementById('dlgPreviewBody');
  body.innerHTML = '';
  const iframe = document.createElement('iframe');
  iframe.setAttribute('sandbox', 'allow-scripts');
  iframe.srcdoc = srcdoc;
  body.appendChild(iframe);
  dlg.showModal();
}

function createInlinePreview(item) {
  if (item.kind === 'file') {
    const wrap = document.createElement('div');
    wrap.className = 'inline-web-wrap';

    const bar = document.createElement('div');
    bar.className = 'inline-web-bar';
    bar.innerHTML = `
      <div class="inline-web-left">
        ${ICONS.fileText}
        <span class="inline-web-url"></span>
        ${item.meta ? `<span class="stat-dim">${item.meta}</span>` : ''}
      </div>
      <div class="inline-web-actions">
        <button type="button" class="mini-ghost-btn btn-toggle-file">展开</button>
        <button type="button" class="mini-ghost-btn btn-full-file">全屏</button>
      </div>
    `;
    bar.querySelector('.inline-web-url').textContent = item.path;

    const collapse = document.createElement('div');
    collapse.className = 'smooth-collapse';
    const inner = document.createElement('div');
    inner.className = 'smooth-collapse-inner';
    inner.appendChild(buildCodeLinesPre(item.path));
    collapse.appendChild(inner);

    const toggleBtn = bar.querySelector('.btn-toggle-file');
    wireSmoothToggle(toggleBtn, collapse, false);
    toggleBtn.addEventListener('click', () => {
      toggleBtn.textContent = toggleBtn.getAttribute('aria-expanded') === 'true' ? '收起' : '展开';
    });
    bar.querySelector('.btn-full-file').addEventListener('click', () => openFilePreviewModal(item.path));

    wrap.append(bar, collapse);
    return wrap;
  }

  if (item.kind === 'image') {
    const btn = document.createElement('button');
    btn.type = 'button';
    btn.className = 'inline-media-btn';
    const img = document.createElement('img');
    img.className = 'inline-media-img';
    img.src = item.src;
    img.alt = item.caption || '内联图片';
    const cap = document.createElement('div');
    cap.className = 'inline-media-caption mono-dim';
    cap.innerHTML = `<span class="truncate"></span><span>放大</span>`;
    cap.querySelector('span').textContent = item.caption || 'image';
    btn.append(img, cap);
    btn.addEventListener('click', () => openImagePreviewModal(item.src, item.caption));
    return btn;
  }

  if (item.kind === 'web') {
    const wrap = document.createElement('div');
    wrap.className = 'inline-web-wrap';

    const bar = document.createElement('div');
    bar.className = 'inline-web-bar';
    bar.innerHTML = `
      <div class="inline-web-left">
        ${ICONS.globe}
        <span class="inline-web-url"></span>
      </div>
      <div class="inline-web-actions">
        <button type="button" class="mini-ghost-btn btn-toggle-web">收起</button>
        <button type="button" class="mini-ghost-btn btn-full-web">全屏</button>
      </div>
    `;
    bar.querySelector('.inline-web-url').textContent = item.url;

    const collapse = document.createElement('div');
    collapse.className = 'smooth-collapse';
    const inner = document.createElement('div');
    inner.className = 'smooth-collapse-inner';
    const box = document.createElement('div');
    box.className = 'inline-web-frame-box';

    const strip = document.createElement('div');
    strip.className = 'inline-tunnel-strip';
    strip.innerHTML = `<span>${item.tunnel}</span>`;
    const reloadBtn = document.createElement('button');
    reloadBtn.type = 'button';
    reloadBtn.className = 'mini-ghost-btn';
    reloadBtn.textContent = '刷新';
    strip.appendChild(reloadBtn);

    const iframe = document.createElement('iframe');
    iframe.className = 'inline-web-iframe';
    iframe.setAttribute('sandbox', 'allow-scripts');
    iframe.srcdoc = item.srcdoc;

    reloadBtn.addEventListener('click', () => {
      iframe.srcdoc = item.srcdoc;
      showToast('已刷新本地预览');
    });

    box.append(strip, iframe);
    inner.appendChild(box);
    collapse.appendChild(inner);

    const toggleBtn = bar.querySelector('.btn-toggle-web');
    wireSmoothToggle(toggleBtn, collapse, true);
    toggleBtn.addEventListener('click', () => {
      toggleBtn.textContent = toggleBtn.getAttribute('aria-expanded') === 'true' ? '收起' : '展开';
    });
    bar.querySelector('.btn-full-web').addEventListener('click', () => openWebPreviewModal(item.url, item.srcdoc));

    wrap.append(bar, collapse);
    return wrap;
  }
  return null;
}

function populateAssistantNode(wrap, msg, msgIndex) {
  wrap.innerHTML = '';
  if (msg.thinking) {
    wrap.appendChild(createThinkingBlock(msg.thinking));
  }
  if (msg.skill) {
    wrap.appendChild(createSkillBlock(msg.skill));
  }
  if (msg.subagents?.length) {
    const sg = document.createElement('div');
    sg.className = 'subagent-group';
    msg.subagents.forEach((sub) => sg.appendChild(createSubagentRow(sub)));
    wrap.appendChild(sg);
  }
  if (msg.tools?.length) {
    const group = document.createElement('div');
    group.className = 'tool-group';
    msg.tools.forEach((tool) => group.appendChild(createToolRow(tool)));
    wrap.appendChild(group);
  }
  if (msg.previews?.length) {
    const previewGroup = document.createElement('div');
    previewGroup.className = 'inline-previews';
    msg.previews.forEach((p) => {
      const node = createInlinePreview(p);
      if (node) previewGroup.appendChild(node);
    });
    wrap.appendChild(previewGroup);
  }
  if (msg.text) {
    wrap.appendChild(renderMarkdownElement(msg.text));
  }
  if (!msg.thinking?.live) {
    wrap.appendChild(createAssistantActions(msg, msgIndex));
  }
}

let renderedSessionId = null;

function renderChatStream(scrollToBottom = true, forceReset = false) {
  const stream = document.getElementById('chatStream');
  const sess = getActiveSession();
  const needFullReset = forceReset || renderedSessionId !== sess.id;

  if (needFullReset) {
    renderedSessionId = sess.id;
    stream.innerHTML = '';
    sess.messages.forEach((msg, msgIndex) => {
      stream.appendChild(buildMessageNode(msg, msgIndex, false));
    });
  } else {
    const existingCount = stream.children.length;
    // Patch the last assistant message in-place without touching earlier messages
    if (existingCount > 0 && existingCount === sess.messages.length) {
      const lastIdx = sess.messages.length - 1;
      const lastMsg = sess.messages[lastIdx];
      if (lastMsg.role === 'assistant') {
        populateAssistantNode(stream.children[lastIdx], lastMsg, lastIdx);
      }
    }
    // Append only newly added messages
    for (let idx = existingCount; idx < sess.messages.length; idx++) {
      stream.appendChild(buildMessageNode(sess.messages[idx], idx, true));
    }
  }

  if (scrollToBottom && state.settings.autoScroll === 'on') {
    stream.scrollTop = stream.scrollHeight;
  }
  renderJumpRail();
}

// Right-edge User Message Quick Jump Rail (tap or vertical scrub)
let jumpUserNodes = [];
let lastJumpIndex = -1;

function renderJumpRail() {
  const rail = document.getElementById('jumpRail');
  const stream = document.getElementById('chatStream');
  jumpUserNodes = Array.from(stream.querySelectorAll('.msg.user'));

  if (state.settings.showJumpRail !== 'on' || jumpUserNodes.length < 2) {
    rail.hidden = true;
    rail.innerHTML = '';
    return;
  }

  rail.hidden = false;
  rail.innerHTML = '';
  jumpUserNodes.forEach((_, idx) => {
    const tick = document.createElement('span');
    tick.className = 'jump-tick';
    if (idx === jumpUserNodes.length - 1) tick.classList.add('active');
    rail.appendChild(tick);
  });
}

function jumpToUserIndex(idx, clientY, showPreview = true) {
  if (!jumpUserNodes.length) return;
  const clamped = Math.max(0, Math.min(jumpUserNodes.length - 1, idx));
  const rail = document.getElementById('jumpRail');
  const preview = document.getElementById('jumpPreview');

  rail.querySelectorAll('.jump-tick').forEach((t, i) => {
    t.classList.toggle('active', i === clamped);
  });

  const targetNode = jumpUserNodes[clamped];
  if (clamped !== lastJumpIndex) {
    lastJumpIndex = clamped;
    targetNode.scrollIntoView({ behavior: 'smooth', block: 'start' });
    targetNode.classList.remove('jump-target');
    void targetNode.offsetWidth;
    targetNode.classList.add('jump-target');
  }

  if (showPreview) {
    const stageRect = rail.parentElement.getBoundingClientRect();
    const relY = Math.max(24, Math.min(stageRect.height - 24, clientY - stageRect.top));
    preview.style.top = `${relY}px`;
    const snippet = (targetNode.dataset.userText || '').slice(0, 26);
    preview.innerHTML = `<span class="jp-idx">${clamped + 1}/${jumpUserNodes.length}</span>`;
    preview.appendChild(document.createTextNode(snippet));
    preview.hidden = false;
  }
}

function bindJumpRail() {
  const rail = document.getElementById('jumpRail');
  const preview = document.getElementById('jumpPreview');
  const stream = document.getElementById('chatStream');
  let scrubbing = false;

  const indexFromPointer = (clientY) => {
    const rect = rail.getBoundingClientRect();
    const ratio = (clientY - rect.top) / Math.max(1, rect.height);
    return Math.round(ratio * (jumpUserNodes.length - 1));
  };

  rail.addEventListener('pointerdown', (e) => {
    if (!jumpUserNodes.length) return;
    scrubbing = true;
    lastJumpIndex = -1;
    rail.classList.add('is-scrubbing');
    rail.setPointerCapture(e.pointerId);
    jumpToUserIndex(indexFromPointer(e.clientY), e.clientY, true);
  });

  rail.addEventListener('pointermove', (e) => {
    if (!scrubbing) return;
    jumpToUserIndex(indexFromPointer(e.clientY), e.clientY, true);
  });

  const endScrub = () => {
    if (!scrubbing) return;
    scrubbing = false;
    rail.classList.remove('is-scrubbing');
    setTimeout(() => { preview.hidden = true; }, 220);
  };

  rail.addEventListener('pointerup', endScrub);
  rail.addEventListener('pointercancel', endScrub);

  // Sync active tick on manual scroll
  stream.addEventListener('scroll', () => {
    if (scrubbing || rail.hidden || !jumpUserNodes.length) return;
    const streamTop = stream.getBoundingClientRect().top + 48;
    let activeIdx = 0;
    jumpUserNodes.forEach((node, i) => {
      if (node.getBoundingClientRect().top <= streamTop) activeIdx = i;
    });
    rail.querySelectorAll('.jump-tick').forEach((t, i) => {
      t.classList.toggle('active', i === activeIdx);
    });
  }, { passive: true });
}

let activeTimers = [];
function clearTimers() {
  activeTimers.forEach((t) => clearTimeout(t));
  activeTimers = [];
}

function updateComposerActionButton() {
  const btn = document.getElementById('btnSend');
  const input = document.getElementById('chatInput');
  const hasDraft = Boolean(input.value.trim() || state.pendingAttachments.length > 0);
  const showStop = state.isStreaming && !hasDraft;
  btn.classList.toggle('stop-mode', showStop);
  btn.setAttribute('aria-label', showStop ? '停止' : '发送');
  btn.innerHTML = showStop ? ICONS.stopSquare : ICONS.arrowUp;
}

function setStreaming(val) {
  state.isStreaming = val;
  document.getElementById('chatRunDot').hidden = !val;
  updateComposerActionButton();
}

function abortCurrentTurn() {
  clearTimers();
  state.queuedMessages = [];
  setStreaming(false);
  const sess = getActiveSession();
  const last = sess.messages[sess.messages.length - 1];
  if (last?.role === 'assistant' && last.thinking?.live) {
    last.thinking.live = false;
    last.thinking.duration = '已中断';
  }
  sess.messages.push({ role: 'assistant', text: '已停止生成。' });
  bumpSeq();
  renderChatStream();
}

function sendPrompt(text) {
  const sess = getActiveSession();
  const attachments = [...state.pendingAttachments];
  state.pendingAttachments = [];
  renderAttachmentBar();

  if (state.isStreaming) {
    sess.messages.push({ role: 'user', text, attachments, queued: true });
    state.queuedMessages.push(text);
    bumpSeq();
    renderChatStream();
    return;
  }

  sess.messages.push({ role: 'user', text, attachments });
  bumpSeq();
  renderChatStream();

  if (text.startsWith('/model')) {
    sess.model = sess.model === 'claude-sonnet-4-6' ? 'gemini-4-hydrogen' : 'claude-sonnet-4-6';
    document.getElementById('chatModelBadge').textContent = sess.model.replace('claude-', '').replace('-4-6', '');
    sess.messages.push({ role: 'assistant', text: `已切换模型为 \`${sess.model}\`` });
    bumpSeq();
    renderChatStream();
    return;
  }

  runSimulatedTurn(text);
}

function runSimulatedTurn(promptText) {
  const sess = getActiveSession();
  setStreaming(true);

  const skillMatch = promptText.match(/\/skill:([a-z0-9-]+)/i);
  const useSubagent = /\/subagent|并行|子\s*agent/i.test(promptText);
  const assistantMsg = {
    role: 'assistant',
    thinking: {
      live: true,
      duration: '1.3s',
      text: `正在分析请求：「${promptText.slice(0, 40)}」\n检查工作区相关文件并决定最小改动范围…`,
    },
    skill: skillMatch
      ? {
          name: skillMatch[1],
          meta: '已激活',
          detail: `已加载工作区技能 ${skillMatch[1]} 的执行规范与检查清单。`,
        }
      : null,
    subagents: useSubagent
      ? [
          {
            role: '代码检索',
            model: 'flash',
            status: 'running',
            meta: '2.1s',
            summary: '正在扫描工作区关键符号与依赖路径…',
            thinking: '并发读取协议定义与中继转发入口，汇总给主会话。',
            tools: [{ kind: 'read', label: 'shared/src/protocol.ts', stat: '68 行', lines: ['export interface Envelope { seq: number; }'] }],
          },
          {
            role: '测试核验',
            model: 'sonnet',
            status: 'running',
            meta: '3.4s',
            summary: '正在检查边界条件与回归测试覆盖…',
            thinking: '核对异常断网与大帧丢弃用例。',
            tools: [{ kind: 'bash', label: 'npm test', stat: 'exit 0', lines: ['All 12 tests passed.'] }],
          },
        ]
      : [],
    tools: [],
    text: '',
  };
  sess.messages.push(assistantMsg);
  renderChatStream();

  const t1 = setTimeout(() => {
    assistantMsg.thinking.live = false;
    assistantMsg.tools.push({
      kind: 'read',
      label: 'shared/src/protocol.ts',
      stat: '68 行',
      live: true,
      lines: ['export interface Envelope { seq: number; iv: string; ciphertext: string; }'],
    });
    bumpSeq();
    renderChatStream();
  }, 650);

  const t2 = setTimeout(() => {
    assistantMsg.tools.forEach((t) => { t.live = false; });
    if (state.approvalGate) {
      openBashApproval('npm test -- --runInBand', () => finishSimulatedTurn(assistantMsg), () => {
        assistantMsg.text = '已拒绝执行该命令。';
        setStreaming(false);
        bumpSeq();
        renderChatStream();
      });
    } else {
      finishSimulatedTurn(assistantMsg);
    }
  }, 1300);

  activeTimers.push(t1, t2);
}

function finishSimulatedTurn(assistantMsg) {
  const t3 = setTimeout(() => {
    if (assistantMsg.subagents?.length) {
      assistantMsg.subagents.forEach((sub) => {
        sub.status = 'done';
        sub.summary = `${sub.role} 已完成扫描并回传结论至主会话。`;
      });
    }
    assistantMsg.tools.push({
      kind: 'bash',
      label: 'npm test -- --runInBand',
      stat: 'exit 0',
      lines: ['PASS  shared/protocol.test.ts', 'PASS  daemon/e2ee.test.ts', 'All 12 tests passed.'],
    });
    assistantMsg.text = `已完成检查，12 项测试全部通过。点击右上角 \`±\` 可查看只读 Diff。`;
    setStreaming(false);
    bumpSeq(2);
    renderChatStream();

    if (state.queuedMessages.length > 0) {
      const next = state.queuedMessages.shift();
      runSimulatedTurn(next);
    }
  }, 700);
  activeTimers.push(t3);
}

function openBashApproval(cmd, onAllow, onDeny) {
  const dlg = document.getElementById('dlgApproval');
  document.getElementById('approvalCmdPreview').textContent = cmd;
  const allowBtn = document.getElementById('btnAllowBash');
  const denyBtn = document.getElementById('btnDenyBash');

  const cleanup = () => {
    allowBtn.onclick = null;
    denyBtn.onclick = null;
  };
  allowBtn.onclick = () => {
    cleanup();
    dlg.close();
    setStreaming(true);
    onAllow();
  };
  denyBtn.onclick = () => {
    cleanup();
    dlg.close();
    onDeny();
  };
  dlg.showModal();
}

function updateAutocomplete() {
  const input = document.getElementById('chatInput');
  const box = document.getElementById('autocompleteBox');
  const val = input.value;
  const lastToken = val.split(/\s/).pop() || '';

  if (lastToken.startsWith('/')) {
    const q = lastToken.toLowerCase();
    const matches = SLASH_COMMANDS.filter((c) => c.cmd.toLowerCase().includes(q));
    if (matches.length === 0) { box.hidden = true; return; }
    box.innerHTML = '';
    matches.forEach((m) => {
      const btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'ac-item';
      btn.innerHTML = `<strong>${m.cmd}</strong><span class="ac-desc">${m.desc}</span>`;
      btn.addEventListener('click', () => {
        input.value = val.slice(0, val.length - lastToken.length) + m.cmd + ' ';
        box.hidden = true;
        updateComposerActionButton();
        input.focus();
      });
      box.appendChild(btn);
    });
    box.hidden = false;
  } else if (lastToken.startsWith('@')) {
    const q = lastToken.slice(1).toLowerCase();
    const files = WORKSPACE_FILES[state.selectedWs] || ['README.md'];
    const matches = files.filter((f) => f.toLowerCase().includes(q));
    if (matches.length === 0) { box.hidden = true; return; }
    box.innerHTML = '';
    matches.forEach((file) => {
      const btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'ac-item';
      btn.innerHTML = `<span class="mono-dim truncate">@${file}</span><span class="ac-desc">文件</span>`;
      btn.addEventListener('click', () => {
        input.value = val.slice(0, val.length - lastToken.length) + `@${file} `;
        box.hidden = true;
        updateComposerActionButton();
        input.focus();
      });
      box.appendChild(btn);
    });
    box.hidden = false;
  } else {
    box.hidden = true;
  }
}

function renderAttachmentBar() {
  const bar = document.getElementById('attachmentBar');
  if (state.pendingAttachments.length === 0) {
    bar.hidden = true;
    bar.innerHTML = '';
    updateComposerActionButton();
    return;
  }
  bar.hidden = false;
  bar.innerHTML = '';
  state.pendingAttachments.forEach((att, idx) => {
    const chip = document.createElement('span');
    chip.className = 'attach-chip';
    chip.innerHTML = att.kind === 'image' ? ICONS.image : ICONS.paperclip;
    const label = document.createElement('span');
    label.className = 'truncate';
    label.textContent = att.name;
    const rm = document.createElement('button');
    rm.type = 'button';
    rm.textContent = '✕';
    rm.addEventListener('click', () => {
      state.pendingAttachments.splice(idx, 1);
      renderAttachmentBar();
    });
    chip.append(label, rm);
    bar.appendChild(chip);
  });
  updateComposerActionButton();
}

function bindEvents() {
  setupDialogFallbacks();
  bindJumpRail();

  document.getElementById('btnOpenSettingsFromHome').addEventListener('click', () => openSettings(screenWorkspaces));
  document.getElementById('btnOpenSettingsFromChat').addEventListener('click', () => openSettings(screenChat));
  document.getElementById('btnBackFromSettings').addEventListener('click', () => {
    const target = state.returnScreenFromSettings || screenWorkspaces;
    if (target === screenChat) renderChatStream(false, true);
    showScreen(target);
  });

  document.querySelectorAll('.segmented[data-setting]').forEach((group) => {
    const key = group.dataset.setting;
    group.querySelectorAll('.seg-btn').forEach((btn) => {
      btn.addEventListener('click', () => {
        state.settings[key] = btn.dataset.value;
        saveSettings(state.settings);
        if (key === 'defaultApproval') {
          state.approvalGate = state.settings.defaultApproval === 'gate';
          const modeBtn = document.getElementById('btnApprovalToggle');
          modeBtn.className = `mode-pill ${state.approvalGate ? 'gate' : 'auto'}`;
          modeBtn.innerHTML = state.approvalGate ? `${ICONS.shield}<span>审批</span>` : `${ICONS.zap}<span>自动</span>`;
        }
        renderSettings();
        showToast('已更新设置');
      });
    });
  });

  window.addEventListener('storage', (e) => {
    if (e.key === 'color-scheme' || e.key === 'pi-pocket-demo-settings') {
      state.settings = loadSettings();
      applyAppearanceSettings(state.settings);
      renderSettings();
    }
  });

  document.querySelectorAll('[data-jump]').forEach((btn) => {
    btn.addEventListener('click', () => {
      state.currentPath = btn.dataset.jump === '~' ? '/Users/lanf' : '/';
      renderBreadcrumbs();
      renderFsList();
    });
  });

  document.getElementById('btnHostSwitch').addEventListener('click', () => {
    const list = document.getElementById('hostList');
    list.innerHTML = '';
    MOCK_HOSTS.forEach((h) => {
      const btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'item-card';
      btn.innerHTML = `
        <div class="item-card-main">
          <div class="item-title"><span class="host-dot online"></span>${h.name}</div>
          <div class="item-sub mono-dim">${h.os}</div>
        </div>
        <span>${h.id === state.hostId ? '✓' : '›'}</span>
      `;
      btn.addEventListener('click', () => {
        state.hostId = h.id;
        renderWorkspaces();
        document.getElementById('dlgHosts').close();
      });
      list.appendChild(btn);
    });
    document.getElementById('dlgHosts').showModal();
  });

  document.getElementById('btnOpenPair').addEventListener('click', () => {
    document.getElementById('dlgPair').showModal();
  });

  document.getElementById('btnConfirmPair').addEventListener('click', () => {
    document.getElementById('dlgPair').close();
    bumpSeq();
  });

  document.getElementById('btnBackToWorkspaces').addEventListener('click', () => showScreen(screenWorkspaces));
  document.getElementById('btnBackToSessions').addEventListener('click', () => {
    renderSessions();
    showScreen(screenSessions);
  });

  document.getElementById('btnNewSession').addEventListener('click', () => {
    document.getElementById('dlgNewSession').showModal();
  });

  document.getElementById('btnCreateSession').addEventListener('click', () => {
    const model = document.getElementById('newSessionModel').value;
    const thinking = document.getElementById('newSessionThinking').value;
    const prompt = document.getElementById('newSessionPrompt').value.trim();
    const id = `sess-${Date.now().toString().slice(-4)}`;
    const list = (state.sessions[state.selectedWs] ||= []);
    list.unshift({
      id,
      title: prompt ? prompt.slice(0, 18) : '新会话',
      model,
      thinking,
      updated: '刚刚',
      source: 'daemon',
      lockedByTerminal: false,
      changes: [],
      messages: [],
    });
    document.getElementById('newSessionPrompt').value = '';
    document.getElementById('dlgNewSession').close();
    openSession(id);
    if (prompt) sendPrompt(prompt);
  });

  document.getElementById('btnApprovalToggle').addEventListener('click', () => {
    state.approvalGate = !state.approvalGate;
    const btn = document.getElementById('btnApprovalToggle');
    btn.className = `mode-pill ${state.approvalGate ? 'gate' : 'auto'}`;
    btn.innerHTML = state.approvalGate ? `${ICONS.shield}<span>审批</span>` : `${ICONS.zap}<span>自动</span>`;
  });

  document.getElementById('btnOpenChanges').addEventListener('click', () => {
    const sess = getActiveSession();
    const body = document.getElementById('changesBody');
    body.innerHTML = '';
    if (!sess.changes.length) {
      const empty = document.createElement('p');
      empty.className = 'mono-dim';
      empty.style.fontSize = '12px';
      empty.textContent = '无变更';
      body.appendChild(empty);
    } else {
      const group = document.createElement('div');
      group.className = 'tool-group';
      sess.changes.forEach((ch) => {
        group.appendChild(createToolRow({ kind: 'diff', label: ch.file, add: ch.add, del: ch.del, diff: ch.diff }, true));
      });
      body.appendChild(group);
    }
    document.getElementById('dlgChanges').showModal();
  });

  const chatInput = document.getElementById('chatInput');
  chatInput.addEventListener('input', () => {
    updateAutocomplete();
    updateComposerActionButton();
  });
  chatInput.addEventListener('keydown', (e) => {
    if (e.key === 'Enter' && !e.shiftKey && state.settings.enterToSend === 'on') {
      e.preventDefault();
      document.getElementById('btnSend').click();
    }
  });

  document.getElementById('btnSend').addEventListener('click', () => {
    const val = chatInput.value.trim();
    if (state.isStreaming && !val && state.pendingAttachments.length === 0) {
      abortCurrentTurn();
      return;
    }
    if (!val && state.pendingAttachments.length === 0) return;
    chatInput.value = '';
    document.getElementById('autocompleteBox').hidden = true;
    sendPrompt(val || '请查看附件');
    updateComposerActionButton();
  });

  document.getElementById('btnAttach').addEventListener('click', () => {
    document.getElementById('dlgAttach').showModal();
  });

  document.getElementById('btnMockImage').addEventListener('click', () => {
    state.pendingAttachments.push({ kind: 'image', name: 'screenshot-error.png', url: MOCK_LATENCY_SVG });
    renderAttachmentBar();
    document.getElementById('dlgAttach').close();
  });

  document.getElementById('btnMockFile').addEventListener('click', () => {
    const remotePath = '.pi-pocket/uploads/crash-report.log';
    state.pendingAttachments.push({ kind: 'file', name: 'crash-report.log', remotePath });
    chatInput.value = `${chatInput.value}${chatInput.value ? ' ' : ''}@${remotePath} `;
    renderAttachmentBar();
    document.getElementById('dlgAttach').close();
  });

  document.getElementById('realFileInput').addEventListener('change', (e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const isImg = file.type.startsWith('image/');
    const remotePath = `.pi-pocket/uploads/${file.name}`;
    const url = isImg ? URL.createObjectURL(file) : null;
    state.pendingAttachments.push({ kind: isImg ? 'image' : 'file', name: file.name, remotePath, url });
    if (!isImg) {
      chatInput.value = `${chatInput.value}${chatInput.value ? ' ' : ''}@${remotePath} `;
    }
    renderAttachmentBar();
    document.getElementById('dlgAttach').close();
  });

  document.getElementById('btnSimOffline').addEventListener('click', () => {
    state.offline = !state.offline;
    const conn = document.getElementById('connBadge');
    const txt = document.getElementById('connText');
    const banner = document.getElementById('catchupBanner');
    if (state.offline) {
      conn.classList.add('offline');
      txt.textContent = '离线';
      banner.hidden = true;
    } else {
      conn.classList.remove('offline');
      txt.textContent = 'E2EE';
      bumpSeq(3);
      banner.hidden = false;
      setTimeout(() => { banner.hidden = true; }, 3500);
    }
  });

  document.getElementById('btnTriggerBash').addEventListener('click', () => {
    openSession('sess-101');
    openBashApproval('rm -rf dist && npm run build', () => {
      const sess = getActiveSession();
      sess.messages.push({
        role: 'assistant',
        tools: [{ kind: 'bash', label: 'rm -rf dist && npm run build', stat: 'exit 0', lines: ['Build succeeded in 1.2s'] }],
        text: '已批准并完成构建。',
      });
      bumpSeq();
      renderChatStream();
    }, () => {
      const sess = getActiveSession();
      sess.messages.push({ role: 'assistant', text: '已拒绝 `rm -rf dist && npm run build`' });
      bumpSeq();
      renderChatStream();
    });
  });

  document.getElementById('btnResetDemo').addEventListener('click', () => {
    clearTimers();
    state.sessions = structuredClone(INITIAL_SESSIONS);
    state.seq = 142;
    state.queuedMessages = [];
    state.pendingAttachments = [];
    renderedSessionId = null;
    setStreaming(false);
    renderWorkspaces();
    showScreen(screenWorkspaces);
  });
}

applyAppearanceSettings(state.settings);
state.approvalGate = state.settings.defaultApproval === 'gate';
bindEvents();
renderWorkspaces();
