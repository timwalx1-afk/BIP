const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('bipDesktop', {
  chat: (payload) => ipcRenderer.invoke('bip:chat', payload),
  getTelemetry: () => ipcRenderer.invoke('bip:get-telemetry'),
  executeAction: (payload) => ipcRenderer.invoke('bip:execute-action', payload),
  onSummoned: (callback) => {
    const listener = () => callback();
    ipcRenderer.on('bip:summoned', listener);
    return () => ipcRenderer.removeListener('bip:summoned', listener);
  }
});
