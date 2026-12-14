# pi-poche

> *poche* (French: pocket) — A calm, end-to-end encrypted mobile companion for [`pi-coding-agent`](https://github.com/badlogic/pi-mono).

`pi-poche` lets you monitor, steer, and launch `pi --mode rpc` sessions running on your Mac or Linux machine from your Android phone over a stateless self-hosted relay.

## Features

- **End-to-End Encrypted Relay (`X25519 + HKDF-SHA256 + AES-256-GCM`)**: Stateless WebSocket relay forwards only encrypted envelopes — the relay never sees your code or conversations.
- **Lossless Reconnect (`seq` Replay)**: Host daemon persists events locally; mobile disconnects never interrupt running `pi` sessions and catch up automatically on reconnect.
- **Calm, Cardless Mobile UX**:
  - Collapsible thinking traces, soft Skill pills, indented Subagent concurrency rows, and cardless inline tool actions with low-saturation red/green diffs.
  - Inline file reader (`@path` / backtick paths), inline image preview, and E2EE loopback HTTP tunnel for previewing host `localhost` web demos inside WebView.
  - Right-edge vertical scrub rail to jump between user turns, plus per-turn Copy & Session Fork.
  - Configurable display granularity (`默认展开` / `进行时展开` / `始终折叠`) and System/Light/Dark themes.
- **Built-in App Auto-Updater**: Checks GitHub Releases by default and supports custom mirror feed URLs in Settings.

## Architecture

- `shared/` — Shared protocol schemas & X25519/AES-256-GCM E2EE envelope helpers
- `relay/` — Stateless WebSocket relay (`Dockerfile` + `docker-compose.yml` included)
- `daemon/` — macOS / Linux host daemon wrapping `pi --mode rpc`, FS browsing, chunked uploads (≤20MB), and `launchd`/`systemd` service installer
- `android/` — Native Kotlin + Jetpack Compose Android app
- `ui-demo/` — Zero-build interactive mobile UI prototype

## Quick Start

### 1. Build & Test (`shared`, `relay`, `daemon`)
```bash
npm install
npm run build
npm test
```

### 2. Deploy Stateless Relay
```bash
# Run locally
npm run start -w relay

# Or via Docker on your VPS
cd relay && docker compose up -d --build
```

### 3. Pair & Start Host Daemon
```bash
node daemon/dist/src/cli.js init --relay wss://your-relay.example.com/pocket
node daemon/dist/src/cli.js pair
node daemon/dist/src/cli.js start

# Optional: install launchd (macOS) or systemd --user (Linux) service
node daemon/dist/src/cli.js install-service
```

### 4. Build Android APK
Open `android/` in Android Studio or run Gradle with JDK 17 + Android SDK:
```bash
cd android && gradle assembleDebug
```

## License

MIT
