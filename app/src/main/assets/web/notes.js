'use strict';
// Notes (Keep style). Ordinary notes need only the paired browser. Locked notes also need the
// "Allow locked notes in the browser" switch on the phone plus the app PIN. Secret values are never in
// listings; each one is fetched (POST /reveal) only when shown or copied, and hidden again soon after.
(() => {
  Object.assign(ICONS, {
    eye: 'M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12zM12 12m-3 0a3 3 0 1 0 6 0a3 3 0 1 0 -6 0',
    eyeoff: 'M3 3l18 18M10.6 5.1A10 10 0 0 1 12 5c6.5 0 10 7 10 7a17 17 0 0 1-3.2 4M6.6 6.6A17 17 0 0 0 2 12s3.5 7 10 7a9.8 9.8 0 0 0 5.4-1.6M9.9 9.9a3 3 0 0 0 4.2 4.2',
    copy: 'M9 9h11v11H9zM5 15H4V4h11v1',
    edit: 'M4 20h4L19 9l-4-4L4 16zM14 6l4 4',
    trash: 'M4 7h16M10 11v6M14 11v6M6 7l1 13h10l1-13M9 7V4h6v3',
    more: 'M12 6h.01M12 12h.01M12 18h.01',
    pin: 'M9 4h6l-1 6 4 3H6l4-3zM12 13v8',
    archive: 'M3 5h18v4H3zM5 9v11h14V9M10 13h4',
    palette: 'M12 3a9 9 0 1 0 0 18c1 0 1.5-.8 1.5-1.6 0-.9-.6-1.2-.6-2 0-.8.7-1.4 1.6-1.4H17a4 4 0 0 0 4-4c0-5-4-9-9-9zM7.5 11.5h.01M10 7.5h.01M14.5 7.5h.01',
    label: 'M3 12V4h8l10 10-8 8z M7.5 7.5h.01',
    lock: 'M6 11V8a6 6 0 0 1 12 0v3M5 11h14v10H5z',
    unlock: 'M6 11V8a6 6 0 0 1 11.5-2.5M5 11h14v10H5z',
    dup: 'M8 8h12v12H8zM4 16V4h12',
    bell: 'M6 16V11a6 6 0 0 1 12 0v5l2 2H4zM10 20a2 2 0 0 0 4 0',
  });
  const PAPERS = { default: ['', ''], coral: ['#FAAFA8', '#77172E'], peach: ['#F39F76', '#692B17'], sand: ['#FFF8B8', '#7C4A03'], mint: ['#E2F6D3', '#264D3B'],
    sage: ['#B4DDD3', '#0C625D'], fog: ['#D4E4ED', '#256377'], storm: ['#AECCDC', '#284255'], dusk: ['#D3BFDB', '#472E5B'], blossom: ['#F6E2DD', '#6C394F'], clay: ['#E9E3D4', '#4B443A'], chalk: ['#EFEFF1', '#232427'] };
  const isDark = () => document.documentElement.dataset.theme ? document.documentElement.dataset.theme === 'dark' : matchMedia('(prefers-color-scheme: dark)').matches;
  const paper = k => { const p = PAPERS[k] || PAPERS.default; return p[0] ? (isDark() ? p[1] : p[0]) : ''; };
  const MASKED = k => k === 'SECRET' || k === 'CARD';
  const MONO = k => k === 'SECRET' || k === 'CARD' || k === 'NUMBER';
  const N = { notes: [], view: 'notes', q: '', grid: true, cur: null, revealed: new Map(), timer: 0 };

  function ibtn(iconKey, title, onClick, cls) {
    const b = el('button', 'iconbtn ' + (cls || '')); b.type = 'button'; b.title = title; b.setAttribute('aria-label', title); b.append(icon(iconKey));
    b.addEventListener('click', e => { e.stopPropagation(); onClick(e); }); return b;
  }
  const setIcon = (b, k) => { b.textContent = ''; b.append(icon(k)); };
  async function napi(path, opts) {
    try { return await api('/api/vault' + path, opts); }
    catch (e) { if (/Vault locked/.test(e.message)) showLock(); else if (/turned off/.test(e.message)) showLock(e.message); throw e; }
  }

  // ---------------------------------------------------------------- view switching
  function setView(v) {
    const notes = v === 'notes';
    document.body.classList.toggle('invault', notes);
    $('#vwJournal').classList.toggle('on', !notes); $('#vwVault').classList.toggle('on', notes);
    $('#journalView').classList.toggle('hidden', notes); $('#vaultView').classList.toggle('hidden', !notes);
    document.querySelectorAll('.journalonly').forEach(n => n.classList.toggle('hidden', notes));
    if (notes) load();
    try { sessionStorage.setItem('annals-view', v); } catch (e) {}
  }
  $('#vwJournal').addEventListener('click', () => setView('journal'));
  $('#vwVault').addEventListener('click', () => setView('notes'));

  // ---------------------------------------------------------------- list
  async function load() {
    try { N.notes = (await napi('/groups')).groups; } catch (e) { toast(e.message); return; }
    renderChips(); renderList(); checkBlank();
  }
  function labels() { return [...new Set(N.notes.filter(n => !n.trashed).flatMap(n => n.labels))].sort((a, b) => a.localeCompare(b)); }
  function renderChips() {
    const box = $('#nChips'); box.textContent = '';
    const add = (key, text) => { const b = el('button', 'nchip' + (N.view === key ? ' on' : ''), text); b.type = 'button'; b.addEventListener('click', () => { N.view = key; renderChips(); renderList(); }); box.append(b); };
    add('notes', 'Notes'); add('reminders', 'Reminders'); labels().forEach(l => add('label:' + l, '🏷 ' + l)); add('archive', 'Archive'); add('trash', 'Trash');
  }
  function matches(n) {
    const terms = N.q.toLowerCase().split(/\s+/).filter(Boolean); if (!terms.length) return true;
    const hay = [n.name, n.labels.join(' '), n.body || '', n.text || '', ...(n.top || []).map(f => f.label + ' ' + (f.value || ''))].join(' ').toLowerCase();
    return terms.every(t => hay.includes(t));
  }
  function inView(n) {
    if (N.view === 'trash') return n.trashed;
    if (n.trashed) return false;
    if (N.view === 'archive') return n.archived;
    if (N.view === 'reminders') return n.reminder;
    if (N.view.startsWith('label:')) return n.labels.includes(N.view.slice(6));
    return !n.archived;
  }
  function renderList() {
    const shown = N.notes.filter(n => inView(n) && matches(n));
    const pinned = N.view === 'notes' ? shown.filter(n => n.favorite) : [];
    const others = shown.filter(n => !pinned.includes(n));
    $('#nPinnedWrap').classList.toggle('hidden', !pinned.length);
    $('#nOthersH').classList.toggle('hidden', !others.length);
    $('#nTake').classList.toggle('hidden', N.view === 'trash');
    $('#nTrashNote').classList.toggle('hidden', N.view !== 'trash');
    for (const [box, list] of [[$('#nPinned'), pinned], [$('#nList'), others]]) {
      box.textContent = ''; box.classList.toggle('listmode', !N.grid);
      list.forEach(n => box.append(tile(n)));
    }
    const empty = $('#nEmpty'); empty.textContent = ''; empty.classList.toggle('hidden', shown.length > 0);
    if (!shown.length) empty.append(el('h2', null, N.q ? 'No matching notes' : N.view === 'trash' ? 'No notes in Trash' : N.view === 'archive' ? 'No archived notes' : 'Notes you add appear here'),
      el('p', null, N.q ? '' : 'Give a note a title such as HDFC, add a heading such as Current account, then details under it. Click a heading to open or close it.'));
  }
  function tile(n) {
    const t = el('div', 'ntile card'); const bg = paper(n.paper); if (bg) { t.style.background = bg; t.style.borderColor = 'transparent'; }
    if (n.image) { const img = el('img', 'nimg'); img.src = '/api/vault/fields/' + n.image + '/image'; img.alt = ''; t.append(img); }
    const head = el('div', 'nthead'); if (n.name) head.append(el('div', 'ntitle', n.name)); else head.append(el('span'));
    if (n.favorite) head.append(el('span', 'npin', '📌'));
    t.append(head);
    if (n.locked) t.append(el('div', 'muted small nlocked', '🔒 Locked note'));
    else {
      if (n.body) t.append(el('div', 'nbody', n.body));
      (n.top || []).filter(f => f.kind !== 'IMAGE').slice(0, 6).forEach(f => t.append(previewLine(f)));
      (n.headings || []).slice(0, 6).forEach(h => { const r = el('div', 'nhline'); r.append(el('span', 'chev2', '▸'), el('b', null, h.name), el('span', 'muted small', h.count ? ' ' + h.count : '')); t.append(r); });
      if (!n.name && !n.body && !(n.top || []).length && !(n.headings || []).length) t.append(el('div', 'muted', 'Empty note'));
    }
    if (n.labels.length || n.reminder) { const l = el('div', 'nlabels'); if (n.reminder) l.append(el('span', 'npill', '⏰ Reminder')); n.labels.forEach(x => l.append(el('span', 'npill', x))); t.append(l); }
    t.addEventListener('click', () => N.view === 'trash' ? trashChoice(n) : openNote(n.id));
    return t;
  }
  function previewLine(f) {
    if (f.kind === 'CHECK' || f.kind === 'CHECKED') { const r = el('div', 'ncheck' + (f.kind === 'CHECKED' ? ' done' : '')); r.append(el('span', null, f.kind === 'CHECKED' ? '☑' : '☐'), document.createTextNode(' ' + (f.value || ''))); return r; }
    return el('div', 'nline', f.label ? f.label + ': ' + (MASKED(f.kind) ? f.preview : f.value) : (f.value || ''));
  }
  async function trashChoice(n) {
    if (confirm('Restore “' + (n.name || 'Untitled note') + '” from Trash?\n\nOK restores it. Cancel keeps it in Trash.')) { await napi('/groups/' + n.id, { method: 'POST', json: { trashed: false } }); load(); }
  }
  $('#nEmptyTrash').addEventListener('click', async () => {
    if (!confirm('Permanently delete every note in Trash?')) return;
    for (const n of N.notes.filter(x => x.trashed)) await napi('/groups/' + n.id + '/delete', { method: 'POST' });
    load();
  });
  let qT = 0; $('#nq').addEventListener('input', () => { clearTimeout(qT); qT = setTimeout(() => { N.q = $('#nq').value.trim(); renderList(); }, 120); });
  $('#nGrid').addEventListener('click', () => { N.grid = !N.grid; $('#nGrid').textContent = N.grid ? 'List view' : 'Grid view'; renderList(); });
  async function checkBlank() {
    try { const n = (await napi('/empty')).count; $('#nClean').classList.toggle('hidden', !n || N.view !== 'notes'); $('#nCleanTitle').textContent = n + ' empty line' + (n === 1 ? '' : 's') + ' in your notes'; } catch (e) {}
  }
  $('#nCleanBtn').addEventListener('click', async () => { const r = await napi('/cleanup', { method: 'POST', json: {} }); toast('Removed ' + r.fields + ' empty lines and ' + r.sections + ' empty headings'); load(); });
  $('#nTake').addEventListener('submit', ev => { ev.preventDefault(); newNote(false); });
  $('#nTakeInput').addEventListener('focus', () => { $('#nTakeInput').blur(); newNote(false); });
  $('#nTakeList').addEventListener('click', () => newNote(true));
  async function newNote(checklist) {
    const lbl = N.view.startsWith('label:') ? [N.view.slice(6)] : [];
    const r = await napi('/groups', { method: 'POST', json: { name: '', labels: lbl } });
    await openNote(r.id, true);
    if (checklist) openField(null, null, 'CHECK');
  }

  // ---------------------------------------------------------------- note dialog
  const dlg = $('#noteDialog');
  let pendingId = null;
  function showLock(msg) {
    $('#ndBody').classList.add('hidden'); $('#ndLock').classList.remove('hidden');
    $('#ndLockMsg').textContent = msg || 'Enter your Annals app PIN to open locked notes. They close again after 5 minutes without use.';
    $('#vUnlockForm').classList.toggle('hidden', !!msg);
    $('#vErr').textContent = ''; $('#vPin').value = '';
    if (!dlg.open) dlg.showModal();
    setTimeout(() => $('#vPin').focus(), 50);
  }
  $('#vUnlockForm').addEventListener('submit', async ev => {
    ev.preventDefault(); $('#vErr').textContent = '';
    try { await api('/api/vault/unlock', { method: 'POST', json: { pin: $('#vPin').value } }); $('#vPin').value = ''; if (pendingId) openNote(pendingId); }
    catch (e) { $('#vErr').textContent = e.message; $('#vPin').select(); }
  });
  dlg.querySelectorAll('[data-close]').forEach(b => b.addEventListener('click', () => dlg.close()));

  async function openNote(id, focusTitle) {
    pendingId = id;
    let d; try { d = await napi('/groups/' + id); } catch (e) { if (!/locked|off/i.test(e.message)) toast(e.message); return; }
    N.cur = d; N.revealed.clear();
    $('#ndLock').classList.add('hidden'); $('#ndBody').classList.remove('hidden');
    $('#ndTitle').value = d.name; $('#ndText').value = d.body; autoGrow();
    renderNote();
    if (!dlg.open) dlg.showModal();
    (focusTitle ? $('#ndTitle') : $('#ndClose')).focus();
    clearInterval(N.timer); N.timer = setInterval(() => { let ch = false; const now = Date.now(); N.revealed.forEach((v, k) => { if (now - v.at > 20000) { N.revealed.delete(k); ch = true; } }); if (ch) renderNote(); }, 1000);
  }
  async function reloadNote() { if (!N.cur) return; try { const d = await napi('/groups/' + N.cur.id); N.cur = d; renderNote(); } catch (e) {} }
  function renderNote() {
    const d = N.cur; const bg = paper(d.paper);
    dlg.style.background = bg || ''; if (bg) dlg.style.setProperty('--ndbg', bg); else dlg.style.removeProperty('--ndbg'); dlg.classList.toggle('papered', !!bg);
    const top = $('#ndTop'); top.textContent = '';
    if (d.top) d.top.fields.forEach((f, i) => top.append(lineRow({ id: d.top.id, fields: d.top.fields }, f, i)));
    const heads = $('#ndHeads'); heads.textContent = '';
    d.sections.forEach((s, si) => heads.append(headingBlock(d, s, si)));
    const lab = $('#ndLabels'); lab.textContent = ''; d.labels.forEach(l => lab.append(el('span', 'npill', l)));
    setIcon($('#ndPin'), 'pin'); $('#ndPin').classList.toggle('on', d.favorite); $('#ndPin').title = d.favorite ? 'Unpin' : 'Pin';
    setIcon($('#ndArchive'), 'archive'); $('#ndArchive').title = d.archived ? 'Unarchive' : 'Archive'; $('#ndArchive').classList.toggle('on', d.archived);
    setIcon($('#ndColor'), 'palette'); setIcon($('#ndLabelBtn'), 'label');
    setIcon($('#ndLockBtn'), d.locked ? 'lock' : 'unlock'); $('#ndLockBtn').title = d.locked ? 'Unlock note' : 'Lock note'; $('#ndLockBtn').classList.toggle('on', d.locked);
    setIcon($('#ndCopy'), 'dup'); setIcon($('#ndDelete'), 'trash');
    $('#ndEdited').textContent = 'Edited ' + new Date(d.modified).toLocaleString(undefined, { dateStyle: 'medium', timeStyle: 'short' });
  }
  function headingBlock(d, s, si) {
    const wrap = el('section', 'ndhead' + (s.expanded ? ' open' : ''));
    const h = el('div', 'ndheadrow'); h.tabIndex = 0; h.setAttribute('role', 'button'); h.setAttribute('aria-expanded', String(s.expanded));
    const ch = chevron(); h.append(ch, el('b', null, s.name));
    if (!s.expanded && s.fields.length) h.append(el('span', 'muted small', ' ' + s.fields.length));
    h.append(el('span', 'spacer'));
    h.append(menuButton([
      ['Add detail', () => openField(s, null, 'TEXT')],
      ['Add checklist item', () => openField(s, null, 'CHECK')],
      ['Rename', () => openHeading(s)],
      si > 0 ? ['Move up', async () => { await napi('/sections/' + s.id + '/move', { method: 'POST', json: { delta: -1 } }); reloadNote(); }] : null,
      si < d.sections.length - 1 ? ['Move down', async () => { await napi('/sections/' + s.id + '/move', { method: 'POST', json: { delta: 1 } }); reloadNote(); }] : null,
      ['Delete heading', async () => { if (!confirm('Delete “' + s.name + '” and its ' + s.fields.length + ' lines?')) return; await napi('/sections/' + s.id + '/delete', { method: 'POST' }); reloadNote(); }, 'danger'],
    ].filter(Boolean)));
    const toggle = async () => { s.expanded = !s.expanded; renderNote(); napi('/sections/' + s.id + '/expand', { method: 'POST', json: { open: s.expanded } }).catch(() => {}); };
    h.addEventListener('click', toggle); h.addEventListener('keydown', e => { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); toggle(); } });
    wrap.append(h);
    if (s.expanded) {
      const body = el('div', 'ndlines'); s.fields.forEach((f, i) => body.append(lineRow(s, f, i)));
      const add = el('button', 'link vaddfield', '＋ Add details'); add.addEventListener('click', () => openField(s, null, 'TEXT')); body.append(add);
      wrap.append(body);
    }
    return wrap;
  }
  function lineRow(s, f, i) {
    if (f.kind === 'IMAGE') { const img = el('img', 'ndimg'); img.src = '/api/vault/fields/' + f.id + '/image'; img.alt = ''; const w = el('div', 'ndimgwrap'); w.append(img, ibtn('trash', 'Delete image', async () => { await napi('/fields/' + f.id + '/delete', { method: 'POST' }); reloadNote(); }, 'soft')); return w; }
    if (f.kind === 'CHECK' || f.kind === 'CHECKED') {
      const r = el('div', 'ndcheck' + (f.kind === 'CHECKED' ? ' done' : ''));
      const cb = el('input'); cb.type = 'checkbox'; cb.checked = f.kind === 'CHECKED';
      cb.addEventListener('change', async () => { await napi('/fields/' + f.id + '/toggle', { method: 'POST' }); reloadNote(); });
      const t = el('span', 'ndchecktext', f.value || ''); t.addEventListener('click', () => openField(s, f, f.kind));
      r.append(cb, t, ibtn('trash', 'Delete item', async () => { await napi('/fields/' + f.id + '/delete', { method: 'POST' }); reloadNote(); }, 'soft'));
      return r;
    }
    const row = el('div', 'vrow' + (f.label ? '' : ' nolabel'));
    if (f.label) row.append(el('div', 'vlabel', f.label));
    const val = el('div', 'vval' + (MONO(f.kind) ? ' mono' : ''));
    const rev = N.revealed.get(f.id);
    if (f.empty) { val.classList.add('vadd'); val.textContent = '—'; }
    else if (MASKED(f.kind)) val.textContent = rev ? (f.kind === 'CARD' ? groupCard(rev.value) : rev.value) : f.preview;
    else if (f.kind === 'URL' && /^https?:\/\//i.test(f.value)) { const a = el('a', null, f.value); a.href = f.value; a.target = '_blank'; a.rel = 'noopener noreferrer'; val.append(a); }
    else val.textContent = f.value;
    if (rev) val.classList.add('revealed');
    val.addEventListener('click', () => openField(s, f, f.kind));
    const acts = el('div', 'vrowacts');
    if (MASKED(f.kind) && !f.empty) acts.append(ibtn(rev ? 'eyeoff' : 'eye', rev ? 'Hide' : 'Show', () => reveal(f)));
    if (!f.empty) acts.append(ibtn('copy', 'Copy', () => copyField(f)));
    acts.append(ibtn('edit', 'Edit', () => openField(s, f, f.kind), 'soft'));
    row.append(val, acts);
    return row;
  }
  const groupCard = v => { const d = v.replace(/\D/g, ''); return d.length >= 12 ? d.match(/.{1,4}/g).join(' ') : v; };
  async function reveal(f) {
    if (N.revealed.has(f.id)) { N.revealed.delete(f.id); renderNote(); return; }
    try { const r = await napi('/fields/' + f.id + '/reveal', { method: 'POST' }); N.revealed.set(f.id, { value: r.value, at: Date.now() }); renderNote(); } catch (e) {}
  }
  async function copyField(f) {
    let text = f.value;
    try { if (MASKED(f.kind)) text = (await napi('/fields/' + f.id + '/reveal', { method: 'POST' })).copy; } catch (e) { return; }
    if (!(await writeClipboard(text))) { toast('Copy was blocked by the browser'); return; }
    if (MASKED(f.kind) || N.cur.locked) { toast('Copied · clipboard clears in 30 s'); clearTimeout(copyField.t); copyField.t = setTimeout(() => clearClipboard(text), 30000); }
    else toast('Copied');
  }
  async function writeClipboard(text) {
    try { if (navigator.clipboard && window.isSecureContext) { await navigator.clipboard.writeText(text); return true; } } catch (e) {}
    const ta = el('textarea'); ta.value = text; ta.setAttribute('readonly', ''); ta.className = 'offscreen'; document.body.append(ta); ta.select();
    let ok = false; try { ok = document.execCommand('copy'); } catch (e) {} ta.remove(); return ok;
  }
  async function clearClipboard(text) {
    try { if (navigator.clipboard && navigator.clipboard.readText) { const cur = await navigator.clipboard.readText(); if (cur !== text) return; } } catch (e) {}
    writeClipboard(' ');
  }
  function menuButton(items) {
    const wrap = el('div', 'vmenuwrap');
    const menu = el('div', 'vmenu card hidden');
    const b = ibtn('more', 'More options', () => { document.querySelectorAll('.vmenu').forEach(m => m !== menu && m.classList.add('hidden')); menu.classList.toggle('hidden'); });
    items.forEach(([label, fn, cls]) => { const i = el('button', 'vmi ' + (cls || ''), label); i.type = 'button'; i.addEventListener('click', e => { e.stopPropagation(); menu.classList.add('hidden'); fn(); }); menu.append(i); });
    wrap.append(b, menu); return wrap;
  }
  document.addEventListener('click', () => document.querySelectorAll('.vmenu').forEach(m => m.classList.add('hidden')));

  // autosave title + text
  let saveT = 0;
  function queueSave() { clearTimeout(saveT); saveT = setTimeout(saveText, 500); }
  async function saveText() {
    clearTimeout(saveT); if (!N.cur) return;
    const name = $('#ndTitle').value, body = $('#ndText').value;
    if (name === N.cur.name && body === N.cur.body) return;
    try { await napi('/groups/' + N.cur.id, { method: 'POST', json: { name, body } }); N.cur.name = name; N.cur.body = body; } catch (e) { toast(e.message); }
  }
  function autoGrow() { const t = $('#ndText'); t.style.height = 'auto'; t.style.height = Math.max(70, t.scrollHeight) + 'px'; }
  $('#ndTitle').addEventListener('input', queueSave);
  $('#ndText').addEventListener('input', () => { autoGrow(); queueSave(); });
  dlg.addEventListener('close', async () => {
    await saveText(); clearInterval(N.timer); $('#ndPalette').classList.add('hidden');
    const d = N.cur; N.cur = null; pendingId = null;
    // Like Keep, a note left completely empty is discarded.
    if (d && !d.name && !d.body && !d.sections.length && !(d.top && d.top.fields.length) && !d.labels.length) { try { await napi('/groups/' + d.id + '/delete', { method: 'POST' }); } catch (e) {} }
    load();
  });
  $('#ndClose').addEventListener('click', () => dlg.close());
  const flag = async body => { await saveText(); await napi('/groups/' + N.cur.id, { method: 'POST', json: body }); };
  $('#ndPin').addEventListener('click', async () => { await flag({ favorite: !N.cur.favorite }); reloadNote(); });
  $('#ndArchive').addEventListener('click', async () => { const a = !N.cur.archived; await flag({ archived: a }); toast(a ? 'Note archived' : 'Note unarchived'); if (a) dlg.close(); else reloadNote(); });
  $('#ndDelete').addEventListener('click', async () => { await flag({ trashed: true }); toast('Note moved to Trash'); N.cur.labels = ['_']; dlg.close(); });
  $('#ndCopy').addEventListener('click', async () => { await saveText(); const r = await napi('/groups/' + N.cur.id + '/copy', { method: 'POST' }); toast('Copy made'); openNote(r.id); });
  $('#ndLockBtn').addEventListener('click', async () => { try { await flag({ locked: !N.cur.locked }); toast(N.cur.locked ? 'Note unlocked' : 'Note locked'); reloadNote(); } catch (e) { toast(e.message); } });
  $('#ndColor').addEventListener('click', e => {
    e.stopPropagation(); const p = $('#ndPalette'); p.textContent = '';
    Object.keys(PAPERS).forEach(k => { const b = el('button', 'swatch' + (N.cur.paper === k ? ' on' : '')); b.type = 'button'; b.title = k; const c = paper(k); if (c) b.style.background = c;
      b.addEventListener('click', async () => { await flag({ paper: k }); p.classList.add('hidden'); reloadNote(); }); p.append(b); });
    p.classList.toggle('hidden');
  });
  $('#ndLabelBtn').addEventListener('click', async e => {
    e.stopPropagation(); const p = $('#ndPalette'); p.textContent = '';
    const all = [...new Set([...labels(), ...N.cur.labels])].sort();
    const chosen = new Set(N.cur.labels);
    all.forEach(l => { const r = el('label', 'check'); const cb = el('input'); cb.type = 'checkbox'; cb.checked = chosen.has(l); cb.addEventListener('change', () => cb.checked ? chosen.add(l) : chosen.delete(l)); r.append(cb, document.createTextNode(l)); p.append(r); });
    const inp = el('input'); inp.placeholder = 'New label'; p.append(inp);
    const save = el('button', 'primary small', 'Save labels'); save.type = 'button';
    save.addEventListener('click', async () => { if (inp.value.trim()) chosen.add(inp.value.trim()); await flag({ labels: [...chosen] }); p.classList.add('hidden'); reloadNote(); });
    p.append(save); p.addEventListener('click', ev => ev.stopPropagation()); p.classList.remove('hidden'); inp.focus();
  });
  dlg.addEventListener('click', () => $('#ndPalette').classList.add('hidden'));
  $('#ndAddHeading').addEventListener('click', () => openHeading(null));
  $('#ndAddCheck').addEventListener('click', () => openField(null, null, 'CHECK'));
  $('#ndAddDetail').addEventListener('click', () => openField(null, null, 'TEXT'));

  // ---------------------------------------------------------------- field + heading dialogs
  document.querySelectorAll('.vdialog [data-close]').forEach(b => b.addEventListener('click', () => b.closest('dialog').close()));
  let kinds = null, fieldCtx = null;
  async function openField(s, f, kind) {
    if (!kinds) kinds = (await napi('/templates')).kinds;
    await saveText();
    fieldCtx = { section: s, field: f, kindTouched: !!f };
    const check = kind === 'CHECK' || kind === 'CHECKED';
    $('#vfTitle').textContent = check ? (f ? 'Edit checklist item' : 'Add checklist item') : (f ? 'Edit detail' : 'Add detail' + (s && s.name ? ' · ' + s.name : ''));
    $('#vfLabelWrap').classList.toggle('hidden', check); $('#vfKindWrap').classList.toggle('hidden', check);
    $('#vfValueLabel').textContent = check ? 'Item' : 'Value';
    const ks = $('#vfKind'); if (!ks.length) kinds.forEach(k => ks.add(new Option(k.label, k.key)));
    $('#vfLabel').value = f ? f.label : ''; ks.value = check ? 'TEXT' : (f ? f.kind : 'TEXT'); fieldCtx.kind = kind;
    const v = $('#vfValue'); v.value = ''; v.placeholder = '';
    if (f && !f.empty) { if (MASKED(f.kind)) { const r = N.revealed.get(f.id); if (r) v.value = r.value; else v.placeholder = 'Unchanged · type to replace'; } else v.value = f.value; }
    $('#vfDelete').classList.toggle('hidden', !f);
    showValue(!(f && MASKED(f.kind))); syncKind();
    $('#vfDialog').showModal(); (check || f ? v : $('#vfLabel')).focus();
  }
  function showValue(on) { const v = $('#vfValue'); v.type = on ? 'text' : 'password'; setIcon($('#vfShow'), on ? 'eyeoff' : 'eye'); }
  function syncKind() {
    const check = fieldCtx && (fieldCtx.kind === 'CHECK' || fieldCtx.kind === 'CHECKED');
    const k = check ? 'TEXT' : $('#vfKind').value;
    $('#vfGen').classList.toggle('hidden', k !== 'SECRET'); $('#vfShow').classList.toggle('hidden', k !== 'SECRET');
    if (k !== 'SECRET') showValue(true);
    $('#vfHint').textContent = k === 'SECRET' ? 'Hidden until shown. Copies clear from the clipboard after 30 s.' : k === 'CARD' ? 'Shown as •••• 1234 until revealed.' : check ? '' : 'Leave the field name empty for a plain line of text.';
  }
  const guessKind = l => { l = l.toLowerCase(); if (!l.trim()) return 'TEXT';
    if (/(pass(word|code)?|\bpin\b|m-?pin|cvv|cvc|\botp\b|secret|security answer|backup codes)/.test(l)) return 'SECRET';
    if (/card number/.test(l)) return 'CARD'; if (/expiry|valid|date/.test(l)) return 'DATE'; if (/e-?mail/.test(l)) return 'EMAIL';
    if (/website|url|link/.test(l)) return 'URL'; if (/phone|mobile|helpline/.test(l)) return 'PHONE'; if (/number|ifsc|a\/c/.test(l)) return 'NUMBER'; return 'TEXT'; };
  $('#vfLabel').addEventListener('input', () => { if (!fieldCtx.kindTouched) { $('#vfKind').value = guessKind($('#vfLabel').value); syncKind(); if ($('#vfKind').value === 'SECRET') showValue(false); } });
  $('#vfKind').addEventListener('change', () => { fieldCtx.kindTouched = true; syncKind(); });
  $('#vfShow').addEventListener('click', () => showValue($('#vfValue').type === 'password'));
  $('#vfGen').addEventListener('click', () => { $('#vfValue').value = generate(16); showValue(true); });
  $('#vfDelete').addEventListener('click', async () => { if (!confirm('Delete this line?')) return; await napi('/fields/' + fieldCtx.field.id + '/delete', { method: 'POST' }); $('#vfDialog').close(); reloadNote(); });
  $('#vfForm').addEventListener('submit', async ev => {
    ev.preventDefault();
    const { section: s, field: f } = fieldCtx; const check = fieldCtx.kind === 'CHECK' || fieldCtx.kind === 'CHECKED';
    const kind = check ? (f ? f.kind : 'CHECK') : $('#vfKind').value, raw = $('#vfValue').value;
    const label = check ? '' : $('#vfLabel').value.trim();
    if (!label && !raw.trim() && !(f && MASKED(f.kind))) { $('#vfDialog').close(); return; }
    const body = { label, kind }; if (f) body.id = f.id;
    if (!(f && MASKED(f.kind) && !f.empty && raw === '' && !N.revealed.has(f.id))) body.value = kind === 'CARD' ? raw.replace(/\D/g, '') : raw.trim();
    try {
      if (s && s.id) await napi('/sections/' + s.id + '/fields', { method: 'POST', json: body });
      else await napi('/groups/' + N.cur.id + '/items', { method: 'POST', json: body });
      if (f) N.revealed.delete(f.id);
      $('#vfDialog').close(); await reloadNote();
      // Checklist: the next item opens straight away, like Keep.
      if (!f && kind === 'CHECK') openField(s && s.id ? N.cur.sections.find(x => x.id === s.id) || s : null, null, 'CHECK');
    } catch (e) { toast(e.message); }
  });
  function generate(n) {
    const sets = ['abcdefghijkmnpqrstuvwxyz', 'ABCDEFGHJKLMNPQRSTUVWXYZ', '23456789', '!@#$%&*?-_=+'], all = sets.join('');
    const rnd = m => { const a = new Uint32Array(1); const lim = Math.floor(0x100000000 / m) * m; do crypto.getRandomValues(a); while (a[0] >= lim); return a[0] % m; };
    const out = Array.from({ length: n }, () => all[rnd(all.length)]);
    const pos = [...Array(n).keys()]; for (let i = n - 1; i > 0; i--) { const j = rnd(i + 1); [pos[i], pos[j]] = [pos[j], pos[i]]; }
    sets.forEach((s, i) => { out[pos[i]] = s[rnd(s.length)]; });
    return out.join('');
  }
  let headingCtx = null;
  async function openHeading(s) { await saveText(); headingCtx = s; $('#vsTitle').textContent = s ? 'Rename heading' : 'Add heading'; $('#vsName').value = s ? s.name : ''; $('#vsDialog').showModal(); $('#vsName').focus(); }
  $('#vsForm').addEventListener('submit', async ev => {
    ev.preventDefault();
    try {
      if (headingCtx) { await napi('/sections/' + headingCtx.id, { method: 'POST', json: { name: $('#vsName').value } }); $('#vsDialog').close(); reloadNote(); }
      else {
        const r = await napi('/groups/' + N.cur.id + '/sections', { method: 'POST', json: { name: $('#vsName').value } });
        $('#vsDialog').close(); await reloadNote();
        const sec = N.cur.sections.find(x => x.id === r.id); if (sec) openField(sec, null, 'TEXT');
      }
    } catch (e) { toast(e.message); }
  });

  // Paper colours have a light and a dark shade: redraw when the theme changes.
  const repaint = () => { if (document.body.classList.contains('invault')) { renderList(); if (N.cur) renderNote(); } };
  matchMedia('(prefers-color-scheme: dark)').addEventListener('change', repaint);
  new MutationObserver(repaint).observe(document.documentElement, { attributes: true, attributeFilter: ['data-theme'] });

  // ---------------------------------------------------------------- keys + hook
  document.addEventListener('keydown', ev => {
    if (!document.body.classList.contains('invault')) return;
    const typing = /INPUT|TEXTAREA|SELECT/.test(document.activeElement.tagName) || document.querySelector('dialog[open]');
    if (ev.key === '/' && !typing) { ev.preventDefault(); $('#nq').focus(); }
    else if ((ev.key === 'n' || ev.key === 'N') && !typing && !ev.ctrlKey && !ev.metaKey) { ev.preventDefault(); newNote(false); }
    else if (ev.key === 'Escape' && document.activeElement === $('#nq') && $('#nq').value) { $('#nq').value = ''; N.q = ''; renderList(); }
  });
  window.VaultUI = {
    onMeta() {
      $('#views').classList.remove('hidden');
      if (!N.started) { N.started = true; let v = null; try { v = sessionStorage.getItem('annals-view'); } catch (e) {} if (v === 'notes') setView('notes'); }
    },
  };
})();
