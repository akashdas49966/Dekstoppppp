const DEFAULTS = { enabled: false, underlineLinks: true, warmTint: false, fontScale: 110 };

function applyPrefs(prefs) {
  const id = 'akash-site-prefs-style';
  let style = document.getElementById(id);
  if (!prefs.enabled) {
    if (style) style.remove();
    return;
  }
  if (!style) {
    style = document.createElement('style');
    style.id = id;
    (document.head || document.documentElement).appendChild(style);
  }
  const rules = [];
  if (prefs.underlineLinks) {
    rules.push('a { text-decoration: underline !important; }');
  }
  if (prefs.warmTint) {
    rules.push('html { filter: sepia(0.14) !important; }');
  }
  if (prefs.fontScale && prefs.fontScale !== 100) {
    rules.push(`p, li, article { font-size: ${prefs.fontScale}% !important; }`);
  }
  style.textContent = rules.join('\n');
}

browser.storage.local.get(DEFAULTS).then(applyPrefs);
browser.storage.onChanged.addListener((changes, area) => {
  if (area === 'local') {
    browser.storage.local.get(DEFAULTS).then(applyPrefs);
  }
});
