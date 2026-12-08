const { app, BrowserWindow, globalShortcut, ipcMain, shell } = require('electron');
const { execFile } = require('child_process');
const fs = require('fs');
const os = require('os');
const path = require('path');

function loadDotEnv() {
  const envPath = path.join(__dirname, '.env');
  if (!fs.existsSync(envPath)) return;
  const lines = fs.readFileSync(envPath, 'utf8').split(/\r?\n/);
  for (const line of lines) {
    const trimmed = line.trim();
    if (!trimmed || trimmed.startsWith('#')) continue;
    const eqIdx = trimmed.indexOf('=');
    if (eqIdx <= 0) continue;
    const key = trimmed.slice(0, eqIdx).trim();
    const val = trimmed.slice(eqIdx + 1).trim();
    if (key && !process.env[key]) {
      process.env[key] = val;
    }
  }
}

loadDotEnv();

let mainWindow = null;

function createWindow() {
  mainWindow = new BrowserWindow({
    width: 1180,
    height: 780,
    minWidth: 780,
    minHeight: 560,
    backgroundColor: '#05050A',
    title: 'BIP — Personal AI Assistant',
    autoHideMenuBar: true,
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true
    }
  });

  mainWindow.loadFile(path.join(__dirname, 'index.html'));
}

app.whenReady().then(() => {
  createWindow();

  globalShortcut.register('CommandOrControl+Shift+B', () => {
    if (!mainWindow) return;
    if (mainWindow.isMinimized()) mainWindow.restore();
    mainWindow.show();
    mainWindow.focus();
    mainWindow.webContents.send('bip:summoned');
  });

  app.on('activate', () => {
    if (BrowserWindow.getAllWindows().length === 0) createWindow();
  });
});

app.on('will-quit', () => {
  globalShortcut.unregisterAll();
});

app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') app.quit();
});

const ALLOWED_WINDOWS_APPS = {
  notepad: 'notepad.exe',
  calculator: 'calc.exe',
  calc: 'calc.exe',
  paint: 'mspaint.exe',
  explorer: 'explorer.exe',
  terminal: 'wt.exe',
  powershell: 'powershell.exe',
  cmd: 'cmd.exe',
  settings: 'ms-settings:',
  edge: 'msedge.exe',
  chrome: 'chrome.exe',
  vscode: 'code'
};

ipcMain.handle('bip:get-telemetry', async () => {
  const totalMemGb = (os.totalmem() / (1024 ** 3)).toFixed(1);
  const freeMemGb = (os.freemem() / (1024 ** 3)).toFixed(1);
  let batteryInfo = null;

  if (process.platform === 'win32') {
    batteryInfo = await new Promise((resolve) => {
      execFile(
        'powershell.exe',
        ['-NoProfile', '-Command', '(Get-CimInstance -ClassName Win32_Battery | Select-Object -First 1 EstimatedChargeRemaining,BatteryStatus | ConvertTo-Json)'],
        { timeout: 2500 },
        (err, stdout) => {
          if (err || !stdout.trim()) return resolve(null);
          try {
            const parsed = JSON.parse(stdout);
            resolve({
              percent: parsed.EstimatedChargeRemaining ?? null,
              charging: parsed.BatteryStatus === 2
            });
          } catch {
            resolve(null);
          }
        }
      );
    });
  }

  return {
    platform: process.platform,
    hostname: os.hostname(),
    cpus: os.cpus().length,
    totalMemGb,
    freeMemGb,
    battery: batteryInfo
  };
});

ipcMain.handle('bip:execute-action', async (_event, payload) => {
  if (!payload || typeof payload !== 'object') {
    return { ok: false, message: 'Invalid action payload.' };
  }

  switch (payload.type) {
    case 'OPEN_URL': {
      const rawUrl = String(payload.url || '').trim();
      const normalized = /^https?:\/\//i.test(rawUrl) ? rawUrl : `https://${rawUrl}`;
      let parsed;
      try {
        parsed = new URL(normalized);
      } catch {
        return { ok: false, message: 'Invalid URL format.' };
      }
      if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') {
        return { ok: false, message: 'Only HTTP and HTTPS links are permitted.' };
      }
      await shell.openExternal(parsed.toString());
      return { ok: true, message: `Opened ${parsed.toString()} in your default browser.` };
    }

    case 'WEB_SEARCH': {
      const q = String(payload.query || '').trim();
      if (!q) return { ok: false, message: 'Search query was empty.' };
      const url = `https://www.google.com/search?q=${encodeURIComponent(q)}`;
      await shell.openExternal(url);
      return { ok: true, message: `Opened web search for "${q}".` };
    }

    case 'OPEN_APP': {
      const requested = String(payload.appName || '').trim().toLowerCase();
      const matchedKey = Object.keys(ALLOWED_WINDOWS_APPS).find((k) => requested.includes(k));
      if (!matchedKey) {
        return { ok: false, message: `App "${payload.appName}" is not in the Windows quick-launch list.` };
      }
      const target = ALLOWED_WINDOWS_APPS[matchedKey];
      if (target.startsWith('ms-')) {
        await shell.openExternal(target);
        return { ok: true, message: `Opened Windows ${matchedKey}.` };
      }
      if (process.platform === 'win32') {
        execFile('cmd.exe', ['/c', 'start', '', target], { windowsHide: true }, () => {});
        return { ok: true, message: `Launched ${matchedKey} on Windows.` };
      }
      return { ok: false, message: `Windows app launch requires running on Windows (${target}).` };
    }

    default:
      return { ok: false, message: `Unsupported desktop action: ${payload.type}` };
  }
});

ipcMain.handle('bip:chat', async (_event, { prompt, history = [], memories = [], personality = 'Confident & Warm' }) => {
  const apiKey = process.env.GEMINI_API_KEY;
  if (!apiKey) {
    return {
      ok: false,
      error: 'GEMINI_API_KEY is not set in windows-desktop/.env. Add your key in .env to enable desktop AI replies.'
    };
  }

  const systemParts = [
    `You are BIP, a futuristic personal AI voice and desktop assistant running on Windows.`,
    `Personality: ${personality}.`,
    memories.length ? `User personal memory:\n${memories.map((m) => `- ${m}`).join('\n')}` : '',
    `Keep responses helpful, crisp, and natural for both reading and voice playback.`
  ].filter(Boolean).join('\n\n');

  const contents = [
    ...history.slice(-10).map((msg) => ({
      role: msg.role === 'assistant' ? 'model' : 'user',
      parts: [{ text: String(msg.content || '') }]
    })),
    { role: 'user', parts: [{ text: String(prompt || '') }] }
  ];

  const response = await fetch(
    'https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent',
    {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'x-goog-api-key': apiKey
      },
      body: JSON.stringify({
        systemInstruction: { parts: [{ text: systemParts }] },
        contents
      })
    }
  );

  if (!response.ok) {
    const errText = await response.text();
    return { ok: false, error: `Gemini API error (${response.status}): ${errText.slice(0, 220)}` };
  }

  const data = await response.json();
  const reply = data?.candidates?.[0]?.content?.parts?.map((p) => p.text || '').join('').trim();
  if (!reply) {
    return { ok: false, error: 'Empty response returned from Gemini.' };
  }
  return { ok: true, reply };
});
