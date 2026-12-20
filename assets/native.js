'use strict';
/* Bridge shims for the Android shell. In a plain browser nothing here activates. */
(function () {
  const V = window.MasrofyVoice, F = window.MasrofyFile;
  if (V) {
    let pendingStart = null;
    window.masrofyVoiceResult = function (text) {
      if (!pendingStart) return;
      const done = pendingStart; pendingStart = null;
      done({ matches: text ? [text] : [] });
    };
    window.masrofyVoiceError = function () {
      if (!pendingStart) return;
      const done = pendingStart; pendingStart = null;
      done({ matches: [] });
    };
    const SR = {
      available: async () => ({ available: !!V.available() }),
      checkPermissions: async () => ({ speechRecognition: V.permission() ? 'granted' : 'denied' }),
      requestPermissions: async () => {
        V.requestPermission();
        await new Promise(r => setTimeout(r, 900));
        return { speechRecognition: V.permission() ? 'granted' : 'denied' };
      },
      start: async () => new Promise(resolve => {
        pendingStart = resolve;
        try { V.start(); } catch { pendingStart = null; resolve({ matches: [] }); }
        setTimeout(() => { if (pendingStart) { pendingStart = null; resolve({ matches: [] }); } }, 20000);
      }),
      stop: async () => { try { V.stop(); } catch { } },
    };
    window.Capacitor = { isNativePlatform: () => true, getPlatform: () => 'android', registerPlugin: name => (name === 'SpeechRecognition' ? SR : {}) };
  }
  if (F) {
    const legacyDownload = window.downloadFile;
    window.downloadFile = function (data, name, type) {
      try {
        const blob = (typeof Blob !== 'undefined' && data instanceof Blob) ? data : new Blob([data], { type: type || 'application/octet-stream' });
        const fr = new FileReader();
        fr.onload = () => {
          const s = String(fr.result);
          F.saveBase64(name || 'masrofy', type || 'application/octet-stream', s.slice(s.indexOf(',') + 1));
        };
        fr.readAsDataURL(blob);
      } catch { if (legacyDownload) legacyDownload(data, name, type); }
    };
  }
})();
