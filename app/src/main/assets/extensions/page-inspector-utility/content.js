let highlighted = false;
let contrastEnabled = false;

browser.runtime.onMessage.addListener((msg) => {
  if (!msg || !msg.action) return false;
  if (msg.action === 'inspectPage') {
    const text = (document.body && document.body.innerText) ? document.body.innerText.trim() : '';
    const words = text ? text.split(/\s+/).length : 0;
    const stats = {
      title: document.title || '',
      links: document.querySelectorAll('a[href]').length,
      headings: document.querySelectorAll('h1,h2,h3,h4,h5,h6').length,
      images: document.querySelectorAll('img').length,
      words
    };
    browser.runtime.sendMessage({ type: 'pageScanned', links: stats.links });
    return Promise.resolve(stats);
  }
  if (msg.action === 'toggleHighlightLinks') {
    highlighted = !highlighted;
    const id = 'akash-ext-highlight-links';
    let style = document.getElementById(id);
    if (highlighted) {
      if (!style) {
        style = document.createElement('style');
        style.id = id;
        style.textContent = 'a[href] { outline: 2px solid #0d9488 !important; background: rgba(20,184,166,0.16) !important; border-radius: 3px !important; }';
        (document.head || document.documentElement).appendChild(style);
      }
    } else if (style) {
      style.remove();
    }
    return Promise.resolve({ highlighted });
  }
  if (msg.action === 'toggleContrast') {
    contrastEnabled = !contrastEnabled;
    const id = 'akash-ext-reader-contrast';
    let style = document.getElementById(id);
    if (contrastEnabled) {
      if (!style) {
        style = document.createElement('style');
        style.id = id;
        style.textContent = 'html { filter: contrast(1.15) !important; } body { line-height: 1.65 !important; }';
        (document.head || document.documentElement).appendChild(style);
      }
    } else if (style) {
      style.remove();
    }
    return Promise.resolve({ enabled: contrastEnabled });
  }
  return false;
});
