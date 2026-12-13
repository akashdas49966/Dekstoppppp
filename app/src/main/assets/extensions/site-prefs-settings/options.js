const optEnabled = document.getElementById('optEnabled');
const optUnderline = document.getElementById('optUnderline');
const optWarm = document.getElementById('optWarm');
const optScale = document.getElementById('optScale');
const scaleLabel = document.getElementById('scaleLabel');
const optStatus = document.getElementById('optStatus');

const DEFAULTS = { enabled: false, underlineLinks: true, warmTint: false, fontScale: 110 };

async function loadOptions() {
  const prefs = await browser.storage.local.get(DEFAULTS);
  optEnabled.checked = Boolean(prefs.enabled);
  optUnderline.checked = Boolean(prefs.underlineLinks);
  optWarm.checked = Boolean(prefs.warmTint);
  optScale.value = String(prefs.fontScale || 110);
  scaleLabel.textContent = `${optScale.value}%`;
}

optScale.addEventListener('input', () => {
  scaleLabel.textContent = `${optScale.value}%`;
});

document.getElementById('saveOptsBtn').addEventListener('click', async () => {
  await browser.storage.local.set({
    enabled: optEnabled.checked,
    underlineLinks: optUnderline.checked,
    warmTint: optWarm.checked,
    fontScale: Number(optScale.value) || 110
  });
  optStatus.textContent = 'Extension settings saved and synced!';
});

loadOptions();
