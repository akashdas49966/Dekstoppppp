(function () {
  let port = null;
  let currentZoom = 100;

  function applyZoom(percent) {
    currentZoom = Math.max(50, Math.min(300, Number(percent) || 100));
    const root = document.documentElement;
    if (!root) return;
    root.style.transition = 'zoom 160ms ease-out';
    root.style.zoom = String(currentZoom / 100);
  }

  function applyDarkProtection(enabled) {
    const id = 'akash-gv-dark-protect';
    let style = document.getElementById(id);
    if (enabled) {
      if (!style) {
        style = document.createElement('style');
        style.id = id;
        style.textContent = ':root { color-scheme: dark; } img, video, picture, canvas { filter: none !important; }';
        (document.head || document.documentElement).appendChild(style);
      }
    } else if (style) {
      style.remove();
    }
  }

  try {
    port = browser.runtime.connectNative('akashBrowserBridge');
    port.onMessage.addListener((msg) => {
      if (!msg) return;
      if (msg.type === 'setZoom') {
        applyZoom(msg.zoomPercent);
      } else if (msg.type === 'setDarkProtect') {
        applyDarkProtection(Boolean(msg.enabled));
      }
    });
    port.postMessage({ type: 'ready' });
  } catch (e) {
    // Bridge unavailable in restricted contexts
  }

  document.addEventListener('DOMContentLoaded', () => {
    if (currentZoom !== 100) {
      applyZoom(currentZoom);
    }
  });
})();
