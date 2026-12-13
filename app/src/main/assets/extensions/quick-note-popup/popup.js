const countEl = document.getElementById('countValue');
const noteEl = document.getElementById('noteInput');
const statusEl = document.getElementById('statusMsg');

let count = 0;

async function loadState() {
  const data = await browser.storage.local.get({ count: 0, note: '' });
  count = Number(data.count) || 0;
  countEl.textContent = String(count);
  noteEl.value = data.note || '';
}

async function updateCount(delta) {
  count = Math.max(0, count + delta);
  countEl.textContent = String(count);
  await browser.storage.local.set({ count });
  await browser.runtime.sendMessage({ type: 'updateBadge', count });
  statusEl.textContent = `Counter updated to ${count}`;
}

document.getElementById('incBtn').addEventListener('click', () => updateCount(1));
document.getElementById('decBtn').addEventListener('click', () => updateCount(-1));

document.getElementById('saveBtn').addEventListener('click', async () => {
  await browser.storage.local.set({ note: noteEl.value });
  statusEl.textContent = 'Note saved to browser.storage.local!';
});

document.getElementById('clearBtn').addEventListener('click', async () => {
  noteEl.value = '';
  await browser.storage.local.set({ note: '' });
  statusEl.textContent = 'Note cleared.';
});

loadState();
