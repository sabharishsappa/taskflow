'use strict';
const $ = s => document.querySelector(s);
const el = (tag, cls, text) => { const e = document.createElement(tag); if (cls) e.className = cls; if (text != null) e.textContent = text; return e; };
const state = { meta: { categories: [], tags: [] }, tags: new Set(), offset: 0, terms: [], selected: null, editing: null, items: [] };

async function api(path, opts = {}) {
  const headers = Object.assign({ 'X-Annals': '1' }, opts.headers || {});
  if (opts.json !== undefined) { headers['Content-Type'] = 'application/json'; opts.body = JSON.stringify(opts.json); }
  const r = await fetch(path, { method: opts.method || 'GET', headers, body: opts.body, credentials: 'same-origin' });
  if (r.status === 401 && path !== '/api/pair') { showLogin(); throw new Error('Not paired'); }
  const ct = r.headers.get('content-type') || '';
  const data = ct.includes('json') ? await r.json() : null;
  if (!r.ok) throw new Error((data && data.error) || ('Request failed (' + r.status + ')'));
  return data;
}
function toast(msg) { const t = $('#toast'); t.textContent = msg; t.classList.remove('hidden'); clearTimeout(toast.h); toast.h = setTimeout(() => t.classList.add('hidden'), 2600); }
function showLogin() { $('#app').classList.add('hidden'); $('#login').classList.remove('hidden'); $('#code').focus(); }
function showApp() { $('#login').classList.add('hidden'); $('#app').classList.remove('hidden'); }

$('#pairForm').addEventListener('submit', async ev => {
  ev.preventDefault(); $('#pairErr').textContent = '';
  try { await api('/api/pair', { method: 'POST', json: { code: $('#code').value } }); $('#code').value = ''; await boot(); }
  catch (e) { $('#pairErr').textContent = e.message; }
});
$('#logoutBtn').addEventListener('click', async () => { try { await api('/api/logout', { method: 'POST' }); } catch (e) {} showLogin(); });

const catById = id => state.meta.categories.find(c => c.id === id);
const tagById = id => state.meta.tags.find(t => t.id === id);
const fmtDate = (d, t) => new Date(d + 'T00:00:00').toLocaleDateString(undefined, { weekday: 'short', day: 'numeric', month: 'short', year: 'numeric' }) + (t ? ' · ' + t : '');
const fmtSize = n => n < 1024 ? n + ' B' : n < 1048576 ? (n / 1024).toFixed(0) + ' KB' : (n / 1048576).toFixed(1) + ' MB';

function highlight(text, node) {
  if (!state.terms.length || !text) { node.textContent = text || ''; return node; }
  const re = new RegExp('(' + state.terms.map(t => t.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')).join('|') + ')', 'ig');
  text.split(re).forEach((part, i) => node.appendChild(i % 2 ? el('mark', null, part) : document.createTextNode(part)));
  return node;
}
function tagPill(t, onClick) {
  const p = el('span', 'tag' + (state.tags.has(t.id) ? ' on' : ''));
  const d = el('span', 'dot'); d.style.background = t.color; p.append(d, document.createTextNode(t.name));
  if (t.count !== undefined) p.append(el('span', 'count', String(t.count)));
  if (onClick) p.addEventListener('click', e => { e.stopPropagation(); onClick(t); });
  return p;
}

async function loadMeta() {
  state.meta = await api('/api/meta');
  const yr = $('#fYear'), now = new Date().getFullYear(), cur = yr.value;
  yr.length = 1; for (let y = now; y >= now - 40; y--) yr.add(new Option(String(y), String(y)));
  yr.value = cur;
  for (const sel of [$('#fCat'), $('#eCat')]) {
    const keep = sel.value; sel.length = 0;
    sel.add(new Option(sel.id === 'fCat' ? 'Any category' : 'No category', ''));
    state.meta.categories.forEach(c => sel.add(new Option(c.name, c.id)));
    sel.value = keep;
  }
  renderTags();
  const dl = $('#tagOptions'); dl.textContent = '';
  state.meta.tags.forEach(t => dl.appendChild(new Option(t.name)));
}
function renderTags() {
  const box = $('#tagList'); box.textContent = '';
  state.meta.tags.filter(t => t.count > 0 || state.tags.has(t.id)).sort((a, b) => b.count - a.count || a.name.localeCompare(b.name))
    .forEach(t => box.appendChild(tagPill(t, toggleTag)));
  $('#clearTags').classList.toggle('hidden', state.tags.size === 0);
}
function toggleTag(t) { state.tags.has(t.id) ? state.tags.delete(t.id) : state.tags.add(t.id); renderTags(); reload(); }
$('#clearTags').addEventListener('click', () => { state.tags.clear(); renderTags(); reload(); });

function query() {
  const p = new URLSearchParams();
  const q = $('#q').value.trim(); if (q) p.set('q', q);
  if ($('#fYear').value) p.set('year', $('#fYear').value);
  if ($('#fCat').value) p.append('cat', $('#fCat').value);
  state.tags.forEach(t => p.append('tag', t));
  if ($('#fAtt').checked) p.set('att', '1');
  if ($('#fFav').checked) p.set('fav', '1');
  p.set('order', $('#fOrder').value); p.set('offset', state.offset); p.set('limit', 60);
  return p.toString();
}
async function reload(append) {
  if (!append) { state.offset = 0; state.items = []; }
  const res = await api('/api/entries?' + query());
  state.terms = res.terms || [];
  state.items = state.items.concat(res.items);
  state.offset = state.items.length;
  renderList(res.more);
}
function renderList(more) {
  const list = $('#list'); list.textContent = '';
  const filtered = $('#q').value.trim() || $('#fYear').value || $('#fCat').value || state.tags.size || $('#fAtt').checked || $('#fFav').checked;
  $('#summary').textContent = state.items.length ? (filtered ? state.items.length + (more ? '+' : '') + ' matching entries' : state.meta.entries + ' entries') : '';
  if (!state.items.length) list.appendChild(el('p', 'muted', filtered ? 'No entries match these filters.' : 'No entries yet. Use "New entry" to add one.'));
  let year = null;
  state.items.forEach(e => {
    const y = e.date.slice(0, 4);
    if (y !== year && !$('#q').value.trim()) { list.appendChild(el('div', 'year', y)); year = y; }
    const card = el('div', 'card item' + (state.selected === e.id ? ' sel' : ''));
    const meta = el('div', 'meta');
    meta.append(el('span', null, fmtDate(e.date, e.time)));
    const c = catById(e.category); if (c) meta.append(el('span', null, c.name));
    if (e.attachments) meta.append(el('span', null, '📎 ' + e.attachments));
    if (e.draft) meta.append(el('span', null, 'Draft'));
    if (e.favorite) meta.append(el('span', null, '★'));
    card.append(meta, highlight(e.title || 'Untitled entry', el('div', 'title')));
    if (e.sensitive) card.append(el('div', 'snip', 'Sensitive entry, open to view'));
    else if (e.snippet) card.append(highlight(e.snippet, el('div', 'snip')));
    if (e.tags.length) { const tg = el('div', 'tags'); e.tags.map(tagById).filter(Boolean).forEach(t => tg.append(tagPill({ id: t.id, name: t.name, color: t.color }, toggleTag))); card.append(tg); }
    card.addEventListener('click', () => openEntry(e.id));
    list.appendChild(card);
  });
  $('#more').classList.toggle('hidden', !more);
}
$('#more').addEventListener('click', () => reload(true));
let qTimer; $('#q').addEventListener('input', () => { clearTimeout(qTimer); qTimer = setTimeout(() => reload(), 250); });
['#fYear', '#fCat', '#fOrder', '#fAtt', '#fFav'].forEach(s => $(s).addEventListener('change', () => reload()));

// ---------------------------------------------------------------- rich text (safe: builds DOM nodes, never innerHTML)
function inline(text, node) {
  const re = /(\*\*[^*]+\*\*|__[^_]+__|_[^_]+_|\*[^*]+\*|~~[^~]+~~)/g;
  text.split(re).forEach(part => {
    if (!part) return;
    if (/^(\*\*|__).+\1$/.test(part)) node.append(el('strong', null, part.slice(2, -2)));
    else if (/^~~.+~~$/.test(part)) node.append(el('s', null, part.slice(2, -2)));
    else if (/^[_*].+[_*]$/.test(part)) node.append(el('em', null, part.slice(1, -1)));
    else node.append(document.createTextNode(part));
  });
  return node;
}
function renderBody(md) {
  const root = el('div', 'body'); let ul = null, ol = null;
  md.split('\n').forEach(line => {
    let m;
    if ((m = line.match(/^\s*- \[( |x|X)\] (.*)/))) { ul = ul || root.appendChild(el('ul')); ol = null; const li = el('li'); const cb = el('input'); cb.type = 'checkbox'; cb.disabled = true; cb.checked = m[1] !== ' '; li.append(cb, ' '); inline(m[2], li); ul.append(li); return; }
    if ((m = line.match(/^\s*[-*] (.*)/))) { ul = ul || root.appendChild(el('ul')); ol = null; ul.append(inline(m[1], el('li'))); return; }
    if ((m = line.match(/^\s*\d+\. (.*)/))) { ol = ol || root.appendChild(el('ol')); ul = null; ol.append(inline(m[1], el('li'))); return; }
    ul = ol = null;
    if ((m = line.match(/^#{1,3} (.*)/))) root.append(inline(m[1], el('h3')));
    else if ((m = line.match(/^> ?(.*)/))) root.append(inline(m[1], el('blockquote')));
    else if (line.trim()) root.append(inline(line, el('p')));
  });
  return root;
}

// ---------------------------------------------------------------- entry detail
async function openEntry(id) {
  state.selected = id;
  document.querySelectorAll('.item').forEach(n => n.classList.remove('sel'));
  const e = await api('/api/entries/' + encodeURIComponent(id));
  const d = $('#detail'); d.textContent = ''; d.classList.remove('hidden'); d.classList.add('card');
  $('.layout').classList.remove('nodetail');
  const c = catById(e.category);
  d.append(el('div', 'muted small', c ? c.name : 'Uncategorised'), el('h2', null, e.title || 'Untitled entry'), el('div', 'date', fmtDate(e.date, e.time)));
  if (e.location || e.lat !== null) {
    const loc = el('div', 'loc muted'); loc.append('📍 ' + (e.location || 'Pinned location') + ' ');
    if (e.lat !== null) { const a = el('a', null, e.lat.toFixed(5) + ', ' + e.lng.toFixed(5)); a.href = 'https://www.openstreetmap.org/?mlat=' + e.lat + '&mlon=' + e.lng + '#map=16/' + e.lat + '/' + e.lng; a.target = '_blank'; a.rel = 'noopener noreferrer'; a.title = 'Opens a map website (needs internet on this computer)'; loc.append(a); }
    d.append(loc);
  }
  const acts = el('div', 'actions');
  const b = (label, fn, cls) => { const x = el('button', cls || 'small', label); x.addEventListener('click', fn); acts.append(x); };
  b('Edit', () => openEditor(e), 'primary small');
  b('Copy entry', async () => { const r = await api('/api/entries/' + e.id + '/copy', { method: 'POST' }); toast('Copy created'); await reload(); const copy = await api('/api/entries/' + r.id); openEntry(r.id); openEditor(copy); });
  b('Close', () => { d.classList.add('hidden'); $('.layout').classList.add('nodetail'); state.selected = null; });
  b('Delete', async () => { if (!confirm('Move this entry to Recently deleted? You can restore it in the app.')) return; await api('/api/entries/' + e.id + '/delete', { method: 'POST' }); toast('Moved to Recently deleted'); d.classList.add('hidden'); $('.layout').classList.add('nodetail'); await loadMeta(); reload(); }, 'small danger');
  d.append(acts);
  if (e.tags.length) { const tg = el('div', 'tags'); e.tags.forEach(n => { const t = state.meta.tags.find(x => x.name === n); if (t) tg.append(tagPill({ id: t.id, name: t.name, color: t.color }, toggleTag)); }); d.append(tg); }
  d.append(renderBody(e.body || ''));
  if (e.fields.length) { const dl = el('dl', 'fields'); e.fields.forEach(f => dl.append(el('dt', null, f.label), el('dd', null, f.value))); d.append(dl); }
  if (e.notes) d.append(el('h3', null, 'Notes'), renderBody(e.notes));
  d.append(el('h3', null, 'Attachments'));
  const grid = el('div', 'atts');
  e.attachments.forEach(a => {
    const card = el('div', 'card att');
    const th = el('div', 'thumb');
    if (a.thumb || a.mime.startsWith('image/')) { const img = el('img'); img.alt = ''; img.loading = 'lazy'; img.src = '/api/attachments/' + a.id + '/thumb'; img.onerror = () => { th.textContent = ext(a.name); }; th.append(img); } else th.textContent = ext(a.name);
    const btns = el('div', 'btns');
    const open = el('button', 'small', 'Open'); open.addEventListener('click', () => openFile(a));
    const dlb = el('button', 'small', 'Download'); dlb.addEventListener('click', () => download(a));
    const rm = el('button', 'small danger', 'Remove'); rm.addEventListener('click', async () => { if (!confirm('Remove "' + a.name + '" from this entry?')) return; await api('/api/attachments/' + a.id + '/delete', { method: 'POST' }); openEntry(e.id); });
    btns.append(open, dlb, rm);
    card.append(th, el('div', null, a.name), el('div', 'muted small', fmtSize(a.size)), btns);
    grid.append(card);
  });
  d.append(grid);
  const drop = el('label', 'drop', 'Drop files here or click to upload (PDF, images, Word, Excel, anything)');
  const input = el('input'); input.type = 'file'; input.multiple = true; input.className = 'hidden';
  input.addEventListener('change', () => upload(e.id, input.files));
  drop.append(input);
  drop.addEventListener('dragover', ev => { ev.preventDefault(); drop.classList.add('over'); });
  drop.addEventListener('dragleave', () => drop.classList.remove('over'));
  drop.addEventListener('drop', ev => { ev.preventDefault(); drop.classList.remove('over'); upload(e.id, ev.dataTransfer.files); });
  d.append(drop);
  renderList(!$('#more').classList.contains('hidden'));
}
const ext = n => (n.split('.').pop() || 'FILE').slice(0, 4).toUpperCase();
async function fetchBlob(a, inline) {
  const r = await fetch('/api/attachments/' + a.id + (inline ? '?inline=1' : ''), { headers: { 'X-Annals': '1' } });
  if (!r.ok) throw new Error('Could not load the file');
  return r.blob();
}
async function openFile(a) { const url = URL.createObjectURL(await fetchBlob(a, true)); window.open(url, '_blank', 'noopener'); setTimeout(() => URL.revokeObjectURL(url), 60000); }
async function download(a) { const url = URL.createObjectURL(await fetchBlob(a)); const l = el('a'); l.href = url; l.download = a.name; document.body.append(l); l.click(); l.remove(); setTimeout(() => URL.revokeObjectURL(url), 60000); }
async function upload(id, files) {
  for (const f of files) {
    const fd = new FormData(); fd.append('file', f, f.name);
    toast('Uploading ' + f.name + '…');
    try { await api('/api/entries/' + id + '/attachments', { method: 'POST', body: fd }); } catch (e) { toast(e.message); }
  }
  toast('Uploaded'); openEntry(id); reload();
}

// ---------------------------------------------------------------- editor
function fieldRow(label, value) {
  const r = el('div', 'field'); const l = el('input'); l.placeholder = 'Label'; l.value = label || ''; const v = el('input'); v.placeholder = 'Value'; v.value = value || '';
  const x = el('button', 'ghost small', '✕'); x.type = 'button'; x.addEventListener('click', () => r.remove());
  r.append(l, v, x); $('#eFields').append(r);
}
$('#addField').addEventListener('click', () => fieldRow('', ''));
function openEditor(e) {
  state.editing = e ? e.id : null;
  $('#edTitle').textContent = e ? 'Edit entry' : 'New entry';
  $('#eTitle').value = e ? e.title : '';
  $('#eDate').value = e ? e.date : new Date().toISOString().slice(0, 10);
  $('#eTime').value = e && e.time ? e.time : '';
  $('#eCat').value = e && e.category ? e.category : '';
  $('#eTags').value = e ? e.tags.join(', ') : '';
  $('#eBody').value = e ? e.body : '';
  $('#eNotes').value = e ? e.notes : '';
  $('#eLoc').value = e ? e.location : '';
  $('#eCoords').value = e && e.lat !== null ? e.lat.toFixed(5) + ', ' + e.lng.toFixed(5) : '';
  $('#eFields').textContent = ''; (e ? e.fields : []).forEach(f => fieldRow(f.label, f.value));
  $('#edErr').textContent = '';
  $('#editor').showModal(); $('#eTitle').focus();
}
function parseCoords(t) {
  const m = t.replace(/%2C/ig, ',').match(/(-?\d{1,2}(?:\.\d+)?)\s*,\s*(-?\d{1,3}(?:\.\d+)?)/);
  if (!m) return null; const lat = +m[1], lng = +m[2];
  return lat >= -90 && lat <= 90 && lng >= -180 && lng <= 180 ? { lat, lng } : null;
}
$('#newBtn').addEventListener('click', () => openEditor(null));
$('#edCancel').addEventListener('click', () => $('#editor').close());
$('#editForm').addEventListener('submit', async ev => {
  ev.preventDefault();
  const coordsText = $('#eCoords').value.trim(), pin = coordsText ? parseCoords(coordsText) : null;
  if (coordsText && !pin) { $('#edErr').textContent = 'Map pin must look like "12.97160, 77.59460" or be a maps link with coordinates.'; return; }
  const body = {
    title: $('#eTitle').value, date: $('#eDate').value, time: $('#eTime').value || null, category: $('#eCat').value || null,
    tags: $('#eTags').value.split(',').map(s => s.trim()).filter(Boolean), body: $('#eBody').value, notes: $('#eNotes').value,
    location: $('#eLoc').value, lat: pin ? pin.lat : null, lng: pin ? pin.lng : null,
    fields: [...document.querySelectorAll('#eFields .field')].map(r => ({ label: r.children[0].value, value: r.children[1].value })),
  };
  try {
    $('#edSave').disabled = true;
    const r = await api(state.editing ? '/api/entries/' + state.editing : '/api/entries', { method: 'POST', json: body });
    $('#editor').close(); toast('Saved');
    await loadMeta(); await reload(); openEntry(r.id);
  } catch (e) { $('#edErr').textContent = e.message; } finally { $('#edSave').disabled = false; }
});

async function boot() {
  try { await loadMeta(); } catch (e) { showLogin(); return; }
  showApp(); $('.layout').classList.add('nodetail'); await reload();
}
boot();
