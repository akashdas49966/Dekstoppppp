browser.runtime.onMessage.addListener((msg, sender) => {
  if (msg && msg.type === 'pageScanned' && sender && sender.tab && sender.tab.id) {
    browser.browserAction.setBadgeText({
      tabId: sender.tab.id,
      text: msg.links > 0 ? String(Math.min(999, msg.links)) : ''
    });
    browser.browserAction.setBadgeBackgroundColor({
      tabId: sender.tab.id,
      color: '#0D9488'
    });
  }
});
