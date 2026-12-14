import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { execFileSync } from 'node:child_process';

export function installBackgroundService(cliScriptPath: string): string {
  const nodeBin = process.execPath;

  if (process.platform === 'darwin') {
    const plistDir = path.join(os.homedir(), 'Library', 'LaunchAgents');
    fs.mkdirSync(plistDir, { recursive: true });
    const plistPath = path.join(plistDir, 'com.pipocket.daemon.plist');
    const logDir = path.join(os.homedir(), '.pi-pocket');
    fs.mkdirSync(logDir, { recursive: true });
    const logPath = path.join(logDir, 'daemon.log');
    const currentPath = process.env.PATH || '/opt/homebrew/bin:/usr/local/bin:/usr/bin:/bin';
    const plist = `<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
  <key>Label</key><string>com.pipocket.daemon</string>
  <key>ProgramArguments</key>
  <array>
    <string>${nodeBin}</string>
    <string>${cliScriptPath}</string>
    <string>start</string>
  </array>
  <key>EnvironmentVariables</key>
  <dict>
    <key>PATH</key><string>${currentPath}</string>
    <key>HOME</key><string>${os.homedir()}</string>
    <key>NODE_EXTRA_CA_CERTS</key><string>/etc/ssl/cert.pem</string>
  </dict>
  <key>RunAtLoad</key><true/>
  <key>KeepAlive</key><true/>
  <key>StandardOutPath</key><string>${logPath}</string>
  <key>StandardErrorPath</key><string>${logPath}</string>
</dict>
</plist>
`;
    fs.writeFileSync(plistPath, plist, 'utf8');
    try {
      execFileSync('launchctl', ['unload', plistPath], { stdio: 'ignore' });
    } catch {}
    execFileSync('launchctl', ['load', '-w', plistPath]);
    return plistPath;
  }

  if (process.platform === 'linux') {
    const unitDir = path.join(os.homedir(), '.config', 'systemd', 'user');
    fs.mkdirSync(unitDir, { recursive: true });
    const unitPath = path.join(unitDir, 'pi-pocket-daemon.service');
    const unit = `[Unit]
Description=Pi Pocket Host Daemon
After=network-online.target

[Service]
ExecStart=${nodeBin} ${cliScriptPath} start
Restart=always
RestartSec=3

[Install]
WantedBy=default.target
`;
    fs.writeFileSync(unitPath, unit, 'utf8');
    execFileSync('systemctl', ['--user', 'daemon-reload']);
    execFileSync('systemctl', ['--user', 'enable', '--now', 'pi-pocket-daemon.service']);
    return unitPath;
  }

  throw new Error(`Unsupported platform for service install: ${process.platform}`);
}
