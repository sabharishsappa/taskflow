'use strict';
const $ = s => document.querySelector(s);
const el = (tag, cls, text) => { const e = document.createElement(tag); if (cls) e.className = cls; if (text != null) e.textContent = text; return e; };
const SVGNS = 'http://www.w3.org/2000/svg';
const state = { meta: { categories: [], tags: [], years: [], reminders: [] }, tags: new Set(), year: '', offset: 0, terms: [], selected: null, editing: null, items: [], collapsed: new Set(), editTags: [] };
const FIELD_SUGGESTIONS = ['Doctor', 'Hospital', 'Amount', 'Reference no.', 'Policy no.', 'Odometer', 'Account', 'Expiry date', 'Contact', 'Vendor'];

// Simple line icons matching the app's category icons.
const ICONS = {
  health: 'M9 4h6v3H9zM4 7h16v13H4zM12 10v7M8.5 13.5h7',
  hospital: 'M4 4h16v16H4zM12 8v8M8 12h8',
  family: 'M7 7a2.5 2.5 0 1 0 0-.1M17 7a2.5 2.5 0 1 0 0-.1M3 20v-4a4 4 0 0 1 8 0v4M13 20v-4a4 4 0 0 1 8 0v4',
  finance: 'M3 6h18v12H3zM12 12m-2.5 0a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0M6 9v.01M18 15v.01',
  bank: 'M3 10l9-6 9 6M5 10v8M9.5 10v8M14.5 10v8M19 10v8M3 20h18',
  home: 'M3 11l9-7 9 7M5 10v10h5v-6h4v6h5V10',
  vehicle: 'M5 16h14M3 16v-4l2.5-5h13L21 12v4M3 16v2h3v-2M18 16v2h3v-2M7.5 13h.01M16.5 13h.01',
  shield: 'M12 3l8 3v6c0 5-3.5 8-8 9-4.5-1-8-4-8-9V6z',
  work: 'M4 8h16v11H4zM9 8V5h6v3M4 13h16',
  business: 'M4 20V6h9v14M13 10h7v10M7 9h3M7 13h3M7 17h3M16 14h1M16 17h1',
  document: 'M7 3h7l5 5v13H7zM14 3v5h5M10 13h6M10 17h6',
  id: 'M3 6h18v12H3zM9 11a2 2 0 1 0 0-.1M6 16a3 3 0 0 1 6 0M14 10h4M14 14h3',
  travel: 'M2 15l20-6-2-2-7 2-5-5-2 1 3 5-5 2-2-2-1 1z',
  education: 'M2 9l10-5 10 5-10 5zM6 11v5c3 2 9 2 12 0v-5',
  heart: 'M12 20s-7-4.5-7-10a4 4 0 0 1 7-2.5A4 4 0 0 1 19 10c0 5.5-7 10-7 10z',
  star: 'M12 3l2.7 5.6 6.1.9-4.4 4.3 1 6.1L12 17l-5.4 2.9 1-6.1-4.4-4.3 6.1-.9z',
  pin: 'M12 21s-6-5.5-6-11a6 6 0 0 1 12 0c0 5.5-6 11-6 11zM12 10m-2 0a2 2 0 1 0 4 0a2 2 0 1 0 -4 0',
  other: 'M4 4h7v7H4zM13 4h7v7h-7zM4 13h7v7H4zM13 13h7v7h-7z',
};
function icon(key) {
  const s = document.createElementNS(SVGNS, 'svg'); s.setAttribute('viewBox', '0 0 24 24'); s.setAttribute('class', 'ico');
  const p = document.createElementNS(SVGNS, 'path'); p.setAttribute('d', ICONS[key] || ICONS.other); s.append(p); return s;
}
function chevron() { const s = document.createElementNS(SVGNS, 'svg'); s.setAttribute('viewBox', '0 0 24 24'); s.setAttribute('class', 'ico chev'); const p = document.createElementNS(SVGNS, 'path'); p.setAttribute('d', 'M6 9l6 6 6-6'); s.append(p); return s; }
const tint = (hex, a) => { const n = parseInt(hex.slice(1), 16); return `rgba(${n >> 16 & 255},${n >> 8 & 255},${n & 255},${a})`; };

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

// Theme: follows the system unless chosen.
function applyTheme() { const t = localStorage.getItem('annals-theme'); if (t) document.documentElement.dataset.theme = t; else delete document.documentElement.dataset.theme; }
applyTheme();
$('#themeBtn').addEventListener('click', () => {
  const dark = document.documentElement.dataset.theme ? document.documentElement.dataset.theme === 'dark' : matchMedia('(prefers-color-scheme: dark)').matches;
  localStorage.setItem('annals-theme', dark ? 'light' : 'dark'); applyTheme();
});
$('#fDensity').value = localStorage.getItem('annals-density') || 'cards';

$('#pairForm').addEventListener('submit', async ev => {
  ev.preventDefault(); $('#pairErr').textContent = '';
  try { await api('/api/pair', { method: 'POST', json: { code: $('#code').value } }); $('#code').value = ''; await boot(); }
  catch (e) { $('#pairErr').textContent = e.message; }
});
$('#logoutBtn').addEventListener('click', async () => { try { await api('/api/logout', { method: 'POST' }); } catch (e) {} showLogin(); });

const catById = id => state.meta.categories.find(c => c.id === id);
const tagById = id => state.meta.tags.find(t => t.id === id);
const D = s => new Date(s + 'T00:00:00');
const fmtDate = (d, t) => D(d).toLocaleDateString(undefined, { day: 'numeric', month: 'short', year: 'numeric' }) + (t ? ' · ' + fmtTime(t) : '');
const fmtLong = d => D(d).toLocaleDateString(undefined, { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' });
const fmtTime = t => { const [h, m] = t.split(':').map(Number); return new Date(2000, 0, 1, h, m).toLocaleTimeString(undefined, { hour: 'numeric', minute: '2-digit' }); };
const fmtSize = n => n < 1024 ? n + ' B' : n < 1048576 ? (n / 1024).toFixed(0) + ' KB' : (n / 1048576).toFixed(1) + ' MB';
const ago = y => y === 1 ? '1 year ago' : y + ' years ago';

function highlight(text, node) {
  if (!state.terms.length || !text) { node.textContent = text || ''; return node; }
  const re = new RegExp('(' + state.terms.map(t => t.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')).join('|') + ')', 'ig');
  text.split(re).forEach((part, i) => node.appendChild(i % 2 ? el('mark', null, part) : document.createTextNode(part)));
  return node;
}
function tagPill(t, onClick) {
  const p = el('span', 'tag' + (state.tags.has(t.id) ? ' on' : ''));
  p.style.background = tint(t.color, .14); p.style.color = 'var(--ink)';
  const d = el('span', 'dot'); d.style.background = t.color; p.append(d, document.createTextNode(t.name));
  if (t.count !== undefined) p.append(el('span', 'count', String(t.count)));
  if (onClick) p.addEventListener('click', e => { e.stopPropagation(); onClick(t); });
  return p;
}
function badge(cat, size) {
  const b = el('div', 'badge'); const col = cat ? cat.color : '#8A8E98';
  b.style.background = tint(col, .15); b.style.color = col; b.append(icon(cat ? cat.icon : 'other')); return b;
}

// ---------------------------------------------------------------- sidebar
async function loadMeta() {
  state.meta = await api('/api/meta');
  for (const sel of [$('#fCat'), $('#eCat')]) {
    const keep = sel.value; sel.length = 0;
    sel.add(new Option(sel.id === 'fCat' ? 'Any category' : 'No category', ''));
    state.meta.categories.forEach(c => sel.add(new Option(c.name, c.id)));
    sel.value = keep;
  }
  renderTags(); renderYears(); renderReminders();
  if (window.VaultUI) window.VaultUI.onMeta(state.meta);
  const dl = $('#tagOptions'); dl.textContent = '';
  state.meta.tags.forEach(t => dl.appendChild(new Option(t.name)));
  loadMemories();
}
function renderTags() {
  const box = $('#tagList'); box.textContent = '';
  state.meta.tags.filter(t => t.count > 0 || state.tags.has(t.id)).sort((a, b) => b.count - a.count || a.name.localeCompare(b.name))
    .forEach(t => box.appendChild(tagPill(t, toggleTag)));
  $('#clearTags').classList.toggle('hidden', state.tags.size === 0);
}
function renderYears() {
  const box = $('#yearList'); box.textContent = '';
  [...state.meta.years].sort((a, b) => b.year - a.year).forEach(y => {
    const b = el('button', 'yr' + (state.year === String(y.year) ? ' on' : ''), String(y.year)); b.append(el('span', null, String(y.count)));
    b.addEventListener('click', () => { state.year = state.year === String(y.year) ? '' : String(y.year); renderYears(); reload(); });
    box.append(b);
  });
}
function renderReminders() {
  const box = $('#remList'); box.textContent = '';
  $('#remBox').classList.toggle('hidden', !state.meta.reminders.length);
  state.meta.reminders.forEach(r => {
    const d = new Date(r.at); const row = el('div', 'rem');
    const cal = el('div', 'cal'); cal.append(el('small', null, d.toLocaleDateString(undefined, { month: 'short' }).toUpperCase()), el('b', null, String(d.getDate())));
    const txt = el('div'); txt.append(el('div', null, r.title), el('div', 'muted small', d.toLocaleString(undefined, { dateStyle: 'medium', timeStyle: 'short' }) + (r.recurrence !== 'NONE' ? ' · repeats' : '')));
    row.append(cal, txt); if (r.entry) row.addEventListener('click', () => openEntry(r.entry));
    box.append(row);
  });
}
async function loadMemories() {
  const m = await api('/api/memories');
  $('#memBox').classList.toggle('hidden', !m.items.length);
  $('#memDate').textContent = D(m.date).toLocaleDateString(undefined, { day: 'numeric', month: 'short' });
  const box = $('#memList'); box.textContent = '';
  m.items.forEach(i => {
    const b = el('button', 'mem'); b.append(el('div', 'ago', ago(i.years)), el('div', null, i.title || 'Untitled entry'));
    b.addEventListener('click', () => openEntry(i.id)); box.append(b);
  });
}
function toggleTag(t) { state.tags.has(t.id) ? state.tags.delete(t.id) : state.tags.add(t.id); renderTags(); reload(); }
$('#clearTags').addEventListener('click', () => { state.tags.clear(); renderTags(); reload(); });

// ---------------------------------------------------------------- timeline
function query() {
  const p = new URLSearchParams();
  const q = $('#q').value.trim(); if (q) p.set('q', q);
  if (state.year) p.set('year', state.year);
  if ($('#fCat').value) p.append('cat', $('#fCat').value);
  state.tags.forEach(t => p.append('tag', t));
  if ($('#fAtt').checked) p.set('att', '1');
  if ($('#fFav').checked) p.set('fav', '1');
  p.set('order', $('#fOrder').value); p.set('offset', state.offset); p.set('limit', 150);
  return p.toString();
}
async function reload(append) {
  if (!append) { state.offset = 0; state.items = []; }
  const res = await api('/api/entries?' + query());
  state.terms = res.terms || [];
  state.items = state.items.concat(res.items);
  state.offset = state.items.length;
  state.more = res.more;
  renderList();
}
function renderChips() {
  const box = $('#chips'); box.textContent = '';
  const chip = (label, clear) => { const c = el('span', 'chip', label); const x = el('button', null, '×'); x.title = 'Remove filter'; x.addEventListener('click', clear); c.append(x); box.append(c); };
  if ($('#q').value.trim()) chip('“' + $('#q').value.trim() + '”', () => { $('#q').value = ''; reload(); });
  if (state.year) chip(state.year, () => { state.year = ''; renderYears(); reload(); });
  if ($('#fCat').value) chip(catById($('#fCat').value)?.name || 'Category', () => { $('#fCat').value = ''; reload(); });
  state.tags.forEach(id => chip('#' + (tagById(id)?.name || ''), () => toggleTag({ id })));
  if ($('#fAtt').checked) chip('Has attachments', () => { $('#fAtt').checked = false; reload(); });
  if ($('#fFav').checked) chip('Favourites', () => { $('#fFav').checked = false; reload(); });
}
function renderList() {
  renderChips();
  const list = $('#list'); list.textContent = '';
  list.classList.toggle('compact', $('#fDensity').value === 'compact');
  const searching = !!$('#q').value.trim();
  const filtered = searching || state.year || $('#fCat').value || state.tags.size || $('#fAtt').checked || $('#fFav').checked;
  $('#mainTitle').textContent = searching ? 'Search' : state.tags.size === 1 && !state.year ? (tagById([...state.tags][0])?.name || 'Timeline') : 'Timeline';
  $('#summary').textContent = filtered ? state.items.length + (state.more ? '+' : '') + ' matching' : state.meta.entries + ' entries';
  if (!state.items.length) {
    const e = el('div', 'empty'); e.append(el('h2', null, filtered ? 'Nothing matches' : 'Your archive starts here'), el('p', null, filtered ? 'Try fewer filters or a different word.' : 'Use “New entry” to record your first event.'));
    list.append(e);
  }
  const groups = new Map();
  state.items.forEach(e => { const y = e.date.slice(0, 4), m = e.date.slice(0, 7); if (!groups.has(y)) groups.set(y, new Map()); const g = groups.get(y); if (!g.has(m)) g.set(m, []); g.get(m).push(e); });
  for (const [y, months] of groups) {
    const total = [...months.values()].reduce((n, a) => n + a.length, 0);
    const yh = el('div', 'yearh' + (state.collapsed.has(y) ? ' collapsed' : '')); const c1 = el('span', 'cnt', total + (total === 1 ? ' entry' : ' entries')); c1.append(chevron());
    yh.append(el('h2', null, y), c1); yh.addEventListener('click', () => toggleCollapse(y)); list.append(yh);
    if (state.collapsed.has(y)) continue;
    for (const [m, items] of months) {
      const mh = el('div', 'monthh' + (state.collapsed.has(m) ? ' collapsed' : '')); const c2 = el('span', 'cnt', String(items.length)); c2.append(chevron());
      mh.append(el('span', null, D(m + '-01').toLocaleDateString(undefined, { month: 'long' }).toUpperCase()), c2);
      mh.addEventListener('click', () => toggleCollapse(m)); list.append(mh);
      if (state.collapsed.has(m)) continue;
      let lastDay = null, first = true;
      items.forEach(e => {
        const row = el('div', 'trow' + (first ? ' first' : '')); first = false;
        const day = el('div', 'day');
        if (e.date !== lastDay) { day.append(el('small', null, D(e.date).toLocaleDateString(undefined, { weekday: 'short' }).toUpperCase()), el('b', null, String(D(e.date).getDate()))); lastDay = e.date; }
        const cat = catById(e.category);
        const rail = el('div', 'rail'); const pin = el('span', 'pin'); pin.style.background = cat ? cat.color : 'var(--subtle)'; rail.append(pin);
        row.append(day, rail, entryCard(e, cat)); list.append(row);
      });
    }
  }
  $('#more').classList.toggle('hidden', !state.more);
}
function entryCard(e, cat) {
  const card = el('div', 'card entry' + (state.selected === e.id ? ' sel' : ''));
  card.dataset.id = e.id;
  const body = el('div', 'body');
  body.append(highlight(e.title || 'Untitled entry', el('div', 'title')));
  const meta = el('div', 'meta');
  const parts = [fmtDate(e.date, e.time)]; if (cat) parts.push(cat.name); if (e.attachments) parts.push('📎 ' + e.attachments); if (e.draft) parts.push('Draft'); if (e.favorite) parts.push('★');
  parts.forEach((p, i) => { if (i) meta.append(el('span', 'sep', '·')); meta.append(el('span', null, p)); });
  body.append(meta);
  if (e.sensitive) body.append(el('div', 'snip', 'Private entry. Open to view.'));
  else if (e.snippet) body.append(highlight(e.snippet, el('div', 'snip')));
  if (e.tags.length) { const tg = el('div', 'tags'); e.tags.map(tagById).filter(Boolean).forEach(t => tg.append(tagPill({ id: t.id, name: t.name, color: t.color }, toggleTag))); body.append(tg); }
  card.append(badge(cat), body);
  card.addEventListener('click', () => openEntry(e.id));
  return card;
}
function toggleCollapse(k) { state.collapsed.has(k) ? state.collapsed.delete(k) : state.collapsed.add(k); renderList(); }
$('#collapseAll').addEventListener('click', () => {
  const years = [...new Set(state.items.map(e => e.date.slice(0, 4)))];
  if (state.collapsed.size) state.collapsed.clear(); else years.forEach(y => state.collapsed.add(y));
  $('#collapseAll').textContent = state.collapsed.size ? 'Expand all' : 'Collapse all'; renderList();
});
$('#more').addEventListener('click', () => reload(true));
let qTimer; $('#q').addEventListener('input', () => { clearTimeout(qTimer); qTimer = setTimeout(() => reload(), 250); });
['#fCat', '#fOrder', '#fAtt', '#fFav'].forEach(s => $(s).addEventListener('change', () => reload()));
$('#fDensity').addEventListener('change', () => { localStorage.setItem('annals-density', $('#fDensity').value); renderList(); });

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
  const root = el('div', 'bodytext'); let ul = null, ol = null;
  md.split('\n').forEach(line => {
    let m;
    if ((m = line.match(/^\s*- \[( |x|X)\] (.*)/))) { ul = ul || root.appendChild(el('ul')); ol = null; const li = el('li', 'task'); const cb = el('input'); cb.type = 'checkbox'; cb.disabled = true; cb.checked = m[1] !== ' '; li.append(cb, ' '); inline(m[2], li); ul.append(li); return; }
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
function closeDetail() { $('#detail').classList.add('hidden'); $('.layout').classList.add('nodetail'); state.selected = null; document.querySelectorAll('.entry.sel').forEach(n => n.classList.remove('sel')); }
async function openEntry(id) {
  state.selected = id;
  document.querySelectorAll('.entry').forEach(n => n.classList.toggle('sel', n.dataset.id === id));
  const e = await api('/api/entries/' + encodeURIComponent(id));
  const d = $('#detail'); d.textContent = ''; d.classList.remove('hidden'); $('.layout').classList.remove('nodetail');
  const c = catById(e.category);
  const cat = el('div', 'cat'); const b = badge(c); b.style.width = b.style.height = '34px'; cat.append(b, el('span', null, c ? c.name : 'Uncategorised'));
  d.append(cat, el('h2', null, e.title || 'Untitled entry'), el('div', 'date', fmtLong(e.date) + (e.time ? ' · ' + fmtTime(e.time) : '')));
  const acts = el('div', 'actions');
  const btn = (label, fn, cls) => { const x = el('button', cls || 'small', label); x.addEventListener('click', fn); acts.append(x); };
  btn('Edit', () => openEditor(e), 'primary small');
  btn('Copy entry', async () => { const r = await api('/api/entries/' + e.id + '/copy', { method: 'POST' }); toast('Copy created'); await reload(); const copy = await api('/api/entries/' + r.id); openEntry(r.id); openEditor(copy); });
  btn('Remind every year', async () => { const r = await api('/api/entries/' + e.id + '/anniversary', { method: 'POST' }); toast('Yearly reminder set for ' + new Date(r.at).toLocaleDateString(undefined, { dateStyle: 'medium' })); loadMeta(); });
  btn('Delete', async () => { if (!confirm('Move this entry to Recently deleted? You can restore it in the app.')) return; await api('/api/entries/' + e.id + '/delete', { method: 'POST' }); toast('Moved to Recently deleted'); closeDetail(); await loadMeta(); reload(); }, 'small danger');
  btn('✕', closeDetail, 'small ghost');
  d.append(acts);
  if (e.tags.length) { const tg = el('div', 'tags'); tg.style.display = 'flex'; tg.style.gap = '6px'; tg.style.flexWrap = 'wrap'; e.tags.forEach(n => { const t = state.meta.tags.find(x => x.name === n); if (t) tg.append(tagPill({ id: t.id, name: t.name, color: t.color }, toggleTag)); }); d.append(tg); }
  if (e.location || e.lat !== null) {
    const loc = el('div', 'loc'); loc.append(icon('pin'));
    const info = el('div'); info.append(el('div', null, e.location || 'Pinned location'));
    if (e.lat !== null) { const a = el('a', 'small', e.lat.toFixed(5) + ', ' + e.lng.toFixed(5) + ' · view map'); a.href = 'https://www.openstreetmap.org/?mlat=' + e.lat + '&mlon=' + e.lng + '#map=16/' + e.lat + '/' + e.lng; a.target = '_blank'; a.rel = 'noopener noreferrer'; a.title = 'Opens a map website on this computer'; info.append(a); }
    loc.append(info); d.append(loc);
  }
  const bodySec = el('div', 'section'); bodySec.append(renderBody(e.body || '')); d.append(bodySec);
  if (e.fields.length) { const s = el('div', 'section'); s.append(el('h3', null, 'Details')); const dl = el('dl', 'fields'); e.fields.forEach(f => dl.append(el('dt', null, f.label), el('dd', null, f.value))); s.append(dl); d.append(s); }
  if (e.notes) { const s = el('div', 'section'); s.append(el('h3', null, 'Notes'), renderBody(e.notes)); d.append(s); }
  const as = el('div', 'section'); as.append(el('h3', null, 'Attachments' + (e.attachments.length ? ' · ' + e.attachments.length : '')));
  const grid = el('div', 'atts');
  e.attachments.forEach(a => {
    const card = el('div', 'card att');
    const th = el('div', 'thumb'); th.title = 'Open';
    if (a.thumb || a.mime.startsWith('image/')) { const img = el('img'); img.alt = ''; img.loading = 'lazy'; img.src = '/api/attachments/' + a.id + '/thumb'; img.onerror = () => { th.textContent = ext(a.name); }; th.append(img); } else th.textContent = ext(a.name);
    th.addEventListener('click', () => openFile(a));
    const btns = el('div', 'btns');
    const dlb = el('button', 'small', 'Download'); dlb.addEventListener('click', () => download(a));
    const rm = el('button', 'small danger', 'Remove'); rm.addEventListener('click', async () => { if (!confirm('Remove "' + a.name + '" from this entry?')) return; await api('/api/attachments/' + a.id + '/delete', { method: 'POST' }); openEntry(e.id); });
    btns.append(dlb, rm);
    card.append(th, el('div', null, a.name), el('div', 'muted small', fmtSize(a.size)), btns);
    grid.append(card);
  });
  as.append(grid);
  const drop = el('label', 'drop', 'Drop files here or click to upload');
  const input = el('input'); input.type = 'file'; input.multiple = true; input.className = 'hidden';
  input.addEventListener('change', () => upload(e.id, input.files));
  drop.append(input);
  drop.addEventListener('dragover', ev => { ev.preventDefault(); drop.classList.add('over'); });
  drop.addEventListener('dragleave', () => drop.classList.remove('over'));
  drop.addEventListener('drop', ev => { ev.preventDefault(); drop.classList.remove('over'); upload(e.id, ev.dataTransfer.files); });
  as.append(drop); d.append(as);
  d.scrollTop = 0;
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
  const x = el('button', 'ghost small', '✕'); x.type = 'button'; x.title = 'Remove'; x.addEventListener('click', () => r.remove());
  r.append(l, v, x); $('#eFields').append(r); (label ? v : l).focus();
}
function refreshFieldMenu() {
  const used = new Set([...document.querySelectorAll('#eFields .field')].map(r => r.children[0].value));
  const sel = $('#addField'); sel.length = 2;
  FIELD_SUGGESTIONS.filter(s => !used.has(s)).forEach(s => sel.add(new Option(s, s)));
}
$('#addField').addEventListener('change', () => { const v = $('#addField').value; if (!v) return; fieldRow(v === '__custom' ? '' : v, ''); $('#addField').value = ''; refreshFieldMenu(); });
function renderEditTags() {
  const box = $('#tagEdit'); [...box.querySelectorAll('.tag')].forEach(n => n.remove());
  state.editTags.forEach((name, i) => {
    const t = state.meta.tags.find(x => x.name.toLowerCase() === name.toLowerCase()) || { id: '', name, color: '#8A8E98' };
    const p = tagPill({ id: '', name: t.name, color: t.color }); const x = el('button', 'link', ' ×'); x.type = 'button'; x.addEventListener('click', () => { state.editTags.splice(i, 1); renderEditTags(); }); p.append(x);
    box.insertBefore(p, $('#eTagInput'));
  });
}
function commitTagInput() { const v = $('#eTagInput').value.replace(/,/g, ' ').trim(); if (v && !state.editTags.some(t => t.toLowerCase() === v.toLowerCase())) state.editTags.push(v); $('#eTagInput').value = ''; renderEditTags(); }
$('#eTagInput').addEventListener('keydown', ev => {
  if (ev.key === 'Enter' || ev.key === ',') { ev.preventDefault(); commitTagInput(); }
  else if (ev.key === 'Backspace' && !$('#eTagInput').value && state.editTags.length) { state.editTags.pop(); renderEditTags(); }
});
$('#eTagInput').addEventListener('change', commitTagInput);
document.querySelectorAll('#fmtbar button').forEach(b => b.addEventListener('click', () => {
  const ta = $('#eBody'); const s = ta.selectionStart, e = ta.selectionEnd, v = ta.value;
  if (b.dataset.w) { const w = b.dataset.w; ta.value = v.slice(0, s) + w + v.slice(s, e) + w + v.slice(e); ta.setSelectionRange(s + w.length, e + w.length); }
  else { const ls = v.lastIndexOf('\n', s - 1) + 1; const p = b.dataset.p; ta.value = v.slice(0, ls) + p + v.slice(ls); ta.setSelectionRange(s + p.length, e + p.length); }
  ta.focus();
}));
function openEditor(e) {
  state.editing = e ? e.id : null;
  $('#edTitle').textContent = e ? 'Edit entry' : 'New entry';
  $('#eTitle').value = e ? e.title : '';
  const now = new Date(); $('#eDate').value = e ? e.date : new Date(now.getTime() - now.getTimezoneOffset() * 60000).toISOString().slice(0, 10);
  $('#eTime').value = e && e.time ? e.time : '';
  $('#eCat').value = e && e.category ? e.category : '';
  state.editTags = e ? [...e.tags] : []; $('#eTagInput').value = ''; renderEditTags();
  $('#eBody').value = e ? e.body : '';
  $('#eNotes').value = e ? e.notes : '';
  $('#eLoc').value = e ? e.location : '';
  $('#eCoords').value = e && e.lat !== null ? e.lat.toFixed(5) + ', ' + e.lng.toFixed(5) : '';
  $('#eFields').textContent = ''; (e ? e.fields : []).forEach(f => fieldRow(f.label, f.value)); refreshFieldMenu();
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
$('#editForm').addEventListener('keydown', ev => { if (ev.key === 'Enter' && (ev.ctrlKey || ev.metaKey)) { ev.preventDefault(); $('#editForm').requestSubmit(); } });
$('#editForm').addEventListener('submit', async ev => {
  ev.preventDefault(); commitTagInput();
  const coordsText = $('#eCoords').value.trim(), pin = coordsText ? parseCoords(coordsText) : null;
  if (coordsText && !pin) { $('#edErr').textContent = 'Map pin must look like "12.97160, 77.59460" or be a maps link with coordinates.'; return; }
  const body = {
    title: $('#eTitle').value, date: $('#eDate').value, time: $('#eTime').value || null, category: $('#eCat').value || null,
    tags: state.editTags, body: $('#eBody').value, notes: $('#eNotes').value,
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

// Keyboard shortcuts: / search, N new entry, Esc closes the entry panel.
document.addEventListener('keydown', ev => {
  if (document.body.classList.contains('invault')) return; // vault.js handles its own keys
  const typing = /INPUT|TEXTAREA|SELECT/.test(document.activeElement.tagName) || $('#editor').open;
  if (ev.key === '/' && !typing) { ev.preventDefault(); $('#q').focus(); }
  else if ((ev.key === 'n' || ev.key === 'N') && !typing && !ev.ctrlKey && !ev.metaKey) { ev.preventDefault(); openEditor(null); }
  else if (ev.key === 'Escape' && !$('#editor').open) { if (document.activeElement === $('#q') && $('#q').value) { $('#q').value = ''; reload(); } else closeDetail(); }
});

async function boot() {
  try { await loadMeta(); } catch (e) { showLogin(); return; }
  showApp(); await reload();
}
boot();
