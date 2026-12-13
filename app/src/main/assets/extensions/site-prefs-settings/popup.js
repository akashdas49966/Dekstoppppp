const enabledToggle = document.getElementById('enabledToggle');
const underlineToggle = document.getElementById('underlineToggle');
const warmTintToggle = document.getElementById('warmTintToggle');
const statusEl = document.getElementById('statusMsg');

const DEFAULTS = { enabled: false, underlineLinks: true, warmTint: false, fontScale: 110 };

async function init() {
  const prefs = await browser.storage.local.get(DEFAULTS);
  enabledToggle.checked = Boolean(prefs.enabled);
  underlineToggle.checked = Boolean(prefs.underlineLinks);
  warmTintToggle.checked = Boolean(prefs.warmTint);
}

async function save() {
  await browser.storage.local.set({
    enabled: enabledToggle.checked,
    underlineLinks: underlineToggle.checked,
    warmTint: warmTintToggle.checked
  });
  statusEl.textContent = enabledToggle.checked ? 'Preferences active on pages.' : 'Auto styling paused.';
}

enabledToggle.addEventListener('change', save);
underlineToggle.addEventListener('change', save);
warmTintToggle.addEventListener('change', save);

document.getElementById('openOptionsBtn').addEventListener('click', () => {
  browser.runtime.openOptionsPage();
});

init();
