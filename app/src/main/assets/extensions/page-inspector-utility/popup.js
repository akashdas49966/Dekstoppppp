const hostEl = document.getElementById('pageHost');
const linkEl = document.getElementById('linkCount');
const headingEl = document.getElementById('headingCount');
const imageEl = document.getElementById('imageCount');
const wordEl = document.getElementById('wordCount');
const statusEl = document.getElementById('statusMsg');

async function getActiveTab() {
  const tabs = await browser.tabs.query({ active: true, currentWindow: true });
  return tabs && tabs.length ? tabs[0] : null;
}

async function inspectPage() {
  try {
    const tab = await getActiveTab();
    if (!tab || !tab.id) {
      hostEl.textContent = 'No active webpage';
      return;
    }
    hostEl.textContent = tab.url || tab.title || 'Active Tab';
    const res = await browser.tabs.sendMessage(tab.id, { action: 'inspectPage' });
    if (res) {
      linkEl.textContent = String(res.links ?? 0);
      headingEl.textContent = String(res.headings ?? 0);
      imageEl.textContent = String(res.images ?? 0);
      wordEl.textContent = String(res.words ?? 0);
      statusEl.textContent = res.title ? `Scanned "${res.title}"` : 'Page metrics updated.';
    }
  } catch (err) {
    statusEl.textContent = 'Open an http/https webpage to inspect DOM.';
  }
}

document.getElementById('highlightBtn').addEventListener('click', async () => {
  try {
    const tab = await getActiveTab();
    if (!tab || !tab.id) return;
    const res = await browser.tabs.sendMessage(tab.id, { action: 'toggleHighlightLinks' });
    statusEl.textContent = res && res.highlighted ? 'Links highlighted on page.' : 'Link highlight removed.';
  } catch (err) {
    statusEl.textContent = 'Cannot inject on internal page.';
  }
});

document.getElementById('contrastBtn').addEventListener('click', async () => {
  try {
    const tab = await getActiveTab();
    if (!tab || !tab.id) return;
    const res = await browser.tabs.sendMessage(tab.id, { action: 'toggleContrast' });
    statusEl.textContent = res && res.enabled ? 'High-contrast reader enabled.' : 'Reader contrast disabled.';
  } catch (err) {
    statusEl.textContent = 'Cannot inject on internal page.';
  }
});

document.getElementById('refreshBtn').addEventListener('click', inspectPage);

inspectPage();
