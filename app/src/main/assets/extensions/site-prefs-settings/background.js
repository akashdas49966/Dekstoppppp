browser.storage.onChanged.addListener((changes, area) => {
  if (area === 'local' && changes.enabled) {
    const on = Boolean(changes.enabled.newValue);
    browser.browserAction.setBadgeText({ text: on ? 'ON' : '' });
    browser.browserAction.setBadgeBackgroundColor({ color: '#7C3AED' });
  }
});

browser.runtime.onInstalled.addListener(async () => {
  const data = await browser.storage.local.get({ enabled: false });
  if (data.enabled) {
    browser.browserAction.setBadgeText({ text: 'ON' });
    browser.browserAction.setBadgeBackgroundColor({ color: '#7C3AED' });
  }
});
