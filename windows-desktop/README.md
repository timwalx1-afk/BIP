# BIP for Windows Desktop

This folder contains the **Windows Desktop Companion** for BIP (Electron + Node.js).

## Features
- Global Windows summon shortcut: `Ctrl + Shift + B`
- Two-way voice conversation + interruptible speech
- Animated **Plasma Orb** & **Typing Footsteps** step trail indicator
- Windows host telemetry (RAM, CPU, and Windows Battery status via PowerShell)
- Confirmation-gated Windows quick-launch (`open calculator`, `open notepad`, `open explorer`, `search ...`)

## Setup & Run on Windows
1. Export the project as a ZIP or push to GitHub from AI Studio.
2. Open PowerShell or Terminal in `windows-desktop/`:
   ```powershell
   copy .env.example .env
   # Add your GEMINI_API_KEY in .env
   npm install
   npm start
   ```

## Package Windows `.exe` Installer
```powershell
npm run build:win
```
The NSIS Windows installer `.exe` is generated in `windows-desktop/dist/`.
