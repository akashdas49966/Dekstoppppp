browser.runtime.onInstalled.addListener(async () => {
  const data = await browser.storage.local.get({ count: 0 });
  const c = Number(data.count) || 0;
  if (c > 0) {
    browser.browserAction.setBadgeText({ text: String(c) });
  }
});

browser.runtime.onMessage.addListener((msg) => {
  if (msg && msg.type === 'updateBadge') {
    const text = msg.count > 0 ? String(msg.count) : '';
    browser.browserAction.setBadgeText({ text });
    browser.browserAction.setBadgeBackgroundColor({ color: '#2563EB' });
    return Promise.resolve({ ok: true });
  }
  return false;
});
