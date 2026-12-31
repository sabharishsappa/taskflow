'use strict';
// Notes: simple formatted notes (checkboxes, bold, lists) in a Keep-style grid. Ordinary notes need only
// the paired browser; locked notes also need the phone's switch and the app PIN, like the Vault.
(() => {
  Object.assign(ICONS, {
    pin: 'M9 4h6l-1 6 4 3H6l4-3zM12 13v8',
    archive: 'M3 5h18v4H3zM5 9v11h14V9M10 13h4',
    palette: 'M12 3a9 9 0 1 0 0 18c1 0 1.5-.8 1.5-1.6 0-.9-.6-1.2-.6-2 0-.8.7-1.4 1.6-1.4H17a4 4 0 0 0 4-4c0-5-4-9-9-9zM7.5 11.5h.01M10 7.5h.01M14.5 7.5h.01',
    label: 'M3 12V4h8l10 10-8 8z M7.5 7.5h.01',
    lock: 'M6 11V8a6 6 0 0 1 12 0v3M5 11h14v10H5z',
    unlock: 'M6 11V8a6 6 0 0 1 11.5-2.5M5 11h14v10H5z',
    dup: 'M8 8h12v12H8zM4 16V4h12',
    trash: 'M4 7h16M10 11v6M14 11v6M6 7l1 13h10l1-13M9 7V4h6v3',
  });
  const PAPERS = { default: ['', ''], coral: ['#FAAFA8', '#77172E'], peach: ['#F39F76', '#692B17'], sand: ['#FFF8B8', '#7C4A03'], mint: ['#E2F6D3', '#264D3B'],
    sage: ['#B4DDD3', '#0C625D'], fog: ['#D4E4ED', '#256377'], storm: ['#AECCDC', '#284255'], dusk: ['#D3BFDB', '#472E5B'], blossom: ['#F6E2DD', '#6C394F'], clay: ['#E9E3D4', '#4B443A'], chalk: ['#EFEFF1', '#232427'] };
  const isDark = () => document.documentElement.dataset.theme ? document.documentElement.dataset.theme === 'dark' : matchMedia('(prefers-color-scheme: dark)').matches;
  const paper = k => { const p = PAPERS[k] || PAPERS.default; return p[0] ? (isDark() ? p[1] : p[0]) : ''; };
  const N = { notes: [], view: 'notes', q: '', grid: true, cur: null };
  const active = () => document.body.dataset.view === 'notes';
  const setIcon = (b, k) => { b.textContent = ''; b.append(icon(k)); };
  // Images and documents need the API header, so they are fetched and shown from a local blob URL.
  const blobs = new Map();
  async function blobUrl(path) {
    if (blobs.has(path)) return blobs.get(path);
    const r = await fetch(path, { headers: { 'X-Annals': '1' }, credentials: 'same-origin' });
    if (!r.ok) throw new Error('Could not load the file');
    const u = URL.createObjectURL(await r.blob()); blobs.set(path, u); return u;
  }
  const loadImg = (img, fid) => blobUrl('/api/notes/files/' + fid + '?inline=1').then(u => { img.src = u; }).catch(() => img.remove());
  async function napi(path, opts) {
    try { return await api('/api/notes' + path, opts); }
    catch (e) { if (/Vault locked/.test(e.message)) showLock(); else if (/turned off/.test(e.message)) showLock(e.message); throw e; }
  }

  // ---------------------------------------------------------------- formatted text (DOM only, never innerHTML)
  function render(md, onCheck) {
    const root = el('div', 'bodytext'); let ul = null, ol = null;
    md.split('\n').forEach((line, i) => {
      let m;
      if ((m = line.match(/^- \[( |x|X)\] (.*)/)) || (m = line.match(/^- \[( |x|X)\]$/))) {
        ul = ul && ul.classList.contains('tasks') ? ul : root.appendChild(el('ul', 'tasks')); ol = null;
        const li = el('li', 'task' + (m[1] !== ' ' ? ' done' : '')); const cb = el('input'); cb.type = 'checkbox'; cb.checked = m[1] !== ' ';
        if (onCheck) cb.addEventListener('click', e => { e.stopPropagation(); onCheck(i); }); else cb.disabled = true;
        li.append(cb, ' '); inline(m[2] || '', li); ul.append(li); return;
      }
      if ((m = line.match(/^[-*•] (.*)/))) { ul = ul && !ul.classList.contains('tasks') ? ul : root.appendChild(el('ul')); ol = null; ul.append(inline(m[1], el('li'))); return; }
      if ((m = line.match(/^(\d+)[.)] (.*)/))) { if (!ol) { ol = root.appendChild(el('ol')); ol.start = +m[1]; } ul = null; ol.append(inline(m[2], el('li'))); return; }
      ul = ol = null;
      if ((m = line.match(/^#{1,3} (.*)/))) root.append(inline(m[1], el('h3')));
      else if ((m = line.match(/^> ?(.*)/))) root.append(inline(m[1], el('blockquote')));
      else if (line.trim()) root.append(inline(line, el('p')));
      else root.append(el('div', 'gap'));
    });
    return root;
  }

  // ---------------------------------------------------------------- list
  async function load() {
    try { N.notes = (await napi('')).notes; } catch (e) { toast(e.message); return; }
    renderChips(); renderList();
  }
  function labels() { return [...new Set(N.notes.filter(n => !n.trashed).flatMap(n => n.labels))].sort((a, b) => a.localeCompare(b)); }
  function renderChips() {
    const box = $('#nChips'); box.textContent = '';
    const add = (key, text) => { const b = el('button', 'nchip' + (N.view === key ? ' on' : ''), text); b.type = 'button'; b.addEventListener('click', () => { N.view = key; renderChips(); renderList(); }); box.append(b); };
    add('notes', 'Notes'); add('reminders', 'Reminders'); labels().forEach(l => add('label:' + l, '🏷 ' + l)); add('archive', 'Archive'); add('trash', 'Trash');
  }
  function matches(n) {
    const terms = N.q.toLowerCase().split(/\s+/).filter(Boolean); if (!terms.length) return true;
    const hay = [n.name, n.labels.join(' '), n.body || ''].join(' ').toLowerCase();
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
      el('p', null, N.q ? '' : 'Write anything. Use the toolbar for checkboxes, bold, numbered lists and headings.'));
  }
  function tile(n) {
    const t = el('div', 'ntile card'); const bg = paper(n.paper); if (bg) { t.style.background = bg; t.style.borderColor = 'transparent'; }
    if (n.image) { const img = el('img', 'nimg'); img.alt = ''; loadImg(img, n.image); t.append(img); }
    const head = el('div', 'nthead'); head.append(n.name ? el('div', 'ntitle', n.name) : el('span'));
    if (n.favorite) head.append(el('span', 'npin', '📌'));
    t.append(head);
    if (n.locked) t.append(el('div', 'muted small nlocked', '🔒 Locked note'));
    else if (n.body) { const b = render(n.body.split('\n').slice(0, 14).join('\n')); b.classList.add('nbody'); t.append(b); }
    else if (!n.name) t.append(el('div', 'muted', 'Empty note'));
    if (n.labels.length || n.reminder) { const l = el('div', 'nlabels'); if (n.reminder) l.append(el('span', 'npill', '⏰ Reminder')); n.labels.forEach(x => l.append(el('span', 'npill', x))); t.append(l); }
    t.addEventListener('click', () => N.view === 'trash' ? trashChoice(n) : openNote(n.id));
    return t;
  }
  async function trashChoice(n) {
    if (confirm('Restore “' + (n.name || 'Untitled note') + '” from Trash?\n\nOK restores it. Cancel keeps it in Trash.')) { await napi('/' + n.id, { method: 'POST', json: { trashed: false } }); load(); }
  }
  $('#nEmptyTrash').addEventListener('click', async () => {
    if (!confirm('Permanently delete every note in Trash?')) return;
    for (const n of N.notes.filter(x => x.trashed)) await napi('/' + n.id + '/delete', { method: 'POST' });
    load();
  });
  let qT = 0; $('#nq').addEventListener('input', () => { clearTimeout(qT); qT = setTimeout(() => { N.q = $('#nq').value.trim(); renderList(); }, 120); });
  $('#nGrid').addEventListener('click', () => { N.grid = !N.grid; $('#nGrid').textContent = N.grid ? 'List view' : 'Grid view'; renderList(); });
  $('#nTake').addEventListener('submit', ev => { ev.preventDefault(); newNote(false); });
  $('#nTakeInput').addEventListener('focus', () => { $('#nTakeInput').blur(); newNote(false); });
  $('#nTakeList').addEventListener('click', () => newNote(true));
  async function newNote(checklist) {
    const lbl = N.view.startsWith('label:') ? [N.view.slice(6)] : [];
    const r = await napi('', { method: 'POST', json: { name: '', body: checklist ? '- [ ] ' : '', labels: lbl } });
    await openNote(r.id, true, checklist);
  }

  // ---------------------------------------------------------------- note dialog
  const dlg = $('#noteDialog'); const ta = $('#ndText');
  let pendingId = null;
  function showLock(msg) {
    $('#ndBody').classList.add('hidden'); $('#ndLock').classList.remove('hidden');
    $('#ndLockMsg').textContent = msg || 'Enter your Annals app PIN to open locked notes. They close again after 5 minutes without use.';
    $('#nUnlockForm').classList.toggle('hidden', !!msg);
    $('#nErr').textContent = ''; $('#nPin').value = '';
    if (!dlg.open) dlg.showModal();
    setTimeout(() => $('#nPin').focus(), 50);
  }
  $('#nUnlockForm').addEventListener('submit', async ev => {
    ev.preventDefault(); $('#nErr').textContent = '';
    try { await api('/api/vault/unlock', { method: 'POST', json: { pin: $('#nPin').value } }); $('#nPin').value = ''; if (pendingId) openNote(pendingId); }
    catch (e) { $('#nErr').textContent = e.message; $('#nPin').select(); }
  });
  dlg.querySelectorAll('[data-close]').forEach(b => b.addEventListener('click', () => dlg.close()));

  async function openNote(id, isNew, checklist) {
    pendingId = id;
    let d; try { d = await napi('/' + id); } catch (e) { if (!/locked|off/i.test(e.message)) toast(e.message); return; }
    N.cur = d;
    $('#ndLock').classList.add('hidden'); $('#ndBody').classList.remove('hidden');
    $('#ndTitle').value = d.name; ta.value = d.body;
    const imgs = $('#ndImages'); imgs.textContent = '';
    (d.images || []).forEach(fid => {
      const i = el('img', 'ndimg'); i.alt = ''; i.title = 'Double-click to remove'; loadImg(i, fid);
      i.addEventListener('dblclick', async () => { if (!confirm('Remove this image from the note?')) return; await napi('/fields/' + fid, { method: 'POST' }); openNote(d.id); load(); });
      imgs.append(i);
    });
    renderDocs(d);
    renderBar();
    if (!dlg.open) dlg.showModal();
    setMode(isNew || !d.body.trim());
    if (isNew && !checklist) $('#ndTitle').focus();
    else if (checklist) { ta.focus(); ta.setSelectionRange(ta.value.length, ta.value.length); }
    else $('#ndClose').focus();
  }
  const sizeText = n => !n ? '' : n < 1024 ? n + ' B' : n < 1048576 ? Math.round(n / 1024) + ' KB' : (n / 1048576).toFixed(1) + ' MB';
  function renderDocs(d) {
    const box = $('#ndDocs'); box.textContent = '';
    (d.docs || []).forEach(f => {
      const row = el('div', 'nddoc');
      const ic = el('div', 'vdocic'); ic.append(icon('doc'));
      const name = el('button', 'link', f.name); name.type = 'button';
      name.addEventListener('click', async () => { try { window.open(await blobUrl('/api/notes/files/' + f.id + '?inline=1'), '_blank', 'noopener'); } catch (e) { toast(e.message); } });
      const dl = el('button', 'iconbtn'); dl.type = 'button'; dl.title = 'Download'; dl.append(icon('download'));
      dl.addEventListener('click', async () => { try { const l = el('a'); l.href = await blobUrl('/api/notes/files/' + f.id); l.download = f.name; document.body.append(l); l.click(); l.remove(); } catch (e) { toast(e.message); } });
      const rm = el('button', 'iconbtn'); rm.type = 'button'; rm.title = 'Remove'; rm.append(icon('trash'));
      rm.addEventListener('click', async () => { if (!confirm('Remove “' + f.name + '” from the note?')) return; await napi('/fields/' + f.id, { method: 'POST' }); openNote(d.id); load(); });
      row.append(ic, name, el('span', 'muted small', sizeText(f.size)), dl, rm); box.append(row);
    });
  }
  $('#ndAttach').addEventListener('click', () => {
    const inp = el('input'); inp.type = 'file'; inp.multiple = true;
    inp.addEventListener('change', async () => {
      const id = N.cur && N.cur.id; if (!id) return;
      for (const f of inp.files) {
        const fd = new FormData(); fd.append('file', f, f.name); toast('Uploading ' + f.name + '…');
        try { await napi('/' + id + '/upload', { method: 'POST', body: fd }); } catch (e) { toast(e.message); return; }
      }
      toast('Attached'); openNote(id); load();
    });
    inp.click();
  });
  function setMode(edit) {
    N.editing = edit;
    ta.classList.toggle('hidden', !edit); $('#ndView').classList.toggle('hidden', edit);
    $('#ndFmt').querySelectorAll('button[data-w],button[data-p]').forEach(b => b.classList.toggle('hidden', !edit));
    $('#ndMode').textContent = edit ? 'Done' : 'Edit';
    if (edit) autoGrow(); else drawView();
  }
  function drawView() {
    const v = $('#ndView'); v.textContent = '';
    if (!ta.value.trim()) { v.append(el('p', 'muted', 'Click to write')); return; }
    v.append(render(ta.value, async line => {
      const lines = ta.value.split('\n'); const l = lines[line];
      lines[line] = /^- \[ \]/.test(l) ? l.replace('- [ ]', '- [x]') : l.replace(/^- \[[xX]\]/, '- [ ]');
      ta.value = lines.join('\n'); drawView(); await saveText(true);
    }));
  }
  $('#ndView').addEventListener('click', () => { setMode(true); ta.focus(); });
  $('#ndMode').addEventListener('click', () => { setMode(!N.editing); if (N.editing) ta.focus(); });
  function renderBar() {
    const d = N.cur; const bg = paper(d.paper);
    dlg.style.background = bg || ''; if (bg) dlg.style.setProperty('--ndbg', bg); else dlg.style.removeProperty('--ndbg'); dlg.classList.toggle('papered', !!bg);
    const lab = $('#ndLabels'); lab.textContent = ''; d.labels.forEach(l => lab.append(el('span', 'npill', l)));
    setIcon($('#ndPin'), 'pin'); $('#ndPin').classList.toggle('on', d.favorite); $('#ndPin').title = d.favorite ? 'Unpin' : 'Pin';
    setIcon($('#ndArchive'), 'archive'); $('#ndArchive').title = d.archived ? 'Unarchive' : 'Archive'; $('#ndArchive').classList.toggle('on', d.archived);
    setIcon($('#ndColor'), 'palette'); setIcon($('#ndLabelBtn'), 'label');
    setIcon($('#ndLockBtn'), d.locked ? 'lock' : 'unlock'); $('#ndLockBtn').title = d.locked ? 'Unlock note' : 'Lock note'; $('#ndLockBtn').classList.toggle('on', d.locked);
    setIcon($('#ndCopy'), 'dup'); setIcon($('#ndDelete'), 'trash'); setIcon($('#ndAttach'), 'clip');
    $('#ndEdited').textContent = 'Edited ' + new Date(d.modified).toLocaleString(undefined, { dateStyle: 'medium', timeStyle: 'short' });
  }

  // formatting bar + list continuation
  $('#ndFmt').querySelectorAll('button[data-w],button[data-p]').forEach(b => b.addEventListener('mousedown', e => e.preventDefault()));
  $('#ndFmt').querySelectorAll('button[data-w],button[data-p]').forEach(b => b.addEventListener('click', () => { if (b.dataset.w) wrap(b.dataset.w); else prefix(b.dataset.p); }));
  function wrap(w) {
    const s = ta.selectionStart, e = ta.selectionEnd, v = ta.value;
    ta.value = v.slice(0, s) + w + v.slice(s, e) + w + v.slice(e); ta.setSelectionRange(s + w.length, e + w.length); ta.focus(); changed();
  }
  function prefix(p) {
    const s = ta.selectionStart, e = ta.selectionEnd, v = ta.value;
    const ls = v.lastIndexOf('\n', s - 1) + 1; let le = v.indexOf('\n', e); if (le < 0) le = v.length;
    const lines = v.slice(ls, le).split('\n');
    const strip = l => l.replace(/^(- \[[ xX]\] |[-*•] |\d+[.)] |#{1,3} |> )/, '');
    const all = lines.every(l => l.startsWith(p) || (p === '1. ' && /^\d+[.)] /.test(l)));
    const out = lines.map((l, i) => all ? strip(l) : (p === '1. ' ? (i + 1) + '. ' : p) + strip(l)).join('\n');
    ta.value = v.slice(0, ls) + out + v.slice(le); ta.setSelectionRange(ls + out.length, ls + out.length); ta.focus(); changed();
  }
  ta.addEventListener('keydown', ev => {
    if ((ev.ctrlKey || ev.metaKey) && (ev.key === 'b' || ev.key === 'i')) { ev.preventDefault(); wrap(ev.key === 'b' ? '**' : '_'); return; }
    if (ev.key !== 'Enter' || ev.shiftKey) return;
    const s = ta.selectionStart; if (s !== ta.selectionEnd) return;
    const v = ta.value; const ls = v.lastIndexOf('\n', s - 1) + 1; const line = v.slice(ls, s);
    const m = line.match(/^(- \[[ xX]\] |[-*•] |(\d+)([.)]) |> )/); if (!m) return;
    ev.preventDefault();
    if (line.length === m[0].length) { ta.value = v.slice(0, ls) + v.slice(s); ta.setSelectionRange(ls, ls); changed(); return; }
    const next = m[0].startsWith('- [') ? '- [ ] ' : m[2] ? (+m[2] + 1) + m[3] + ' ' : m[0];
    ta.value = v.slice(0, s) + '\n' + next + v.slice(s); ta.setSelectionRange(s + 1 + next.length, s + 1 + next.length); changed();
  });
  function changed() { autoGrow(); queueSave(); }

  let saveT = 0;
  function queueSave() { clearTimeout(saveT); saveT = setTimeout(() => saveText(), 500); }
  async function saveText(force) {
    clearTimeout(saveT); if (!N.cur) return;
    const name = $('#ndTitle').value, body = ta.value;
    if (!force && name === N.cur.name && body === N.cur.body) return;
    try { await napi('/' + N.cur.id, { method: 'POST', json: { name, body } }); N.cur.name = name; N.cur.body = body; } catch (e) { toast(e.message); }
  }
  function autoGrow() { ta.style.height = 'auto'; ta.style.height = Math.max(140, ta.scrollHeight) + 'px'; }
  $('#ndTitle').addEventListener('input', queueSave);
  ta.addEventListener('input', changed);
  dlg.addEventListener('close', async () => {
    await saveText(); $('#ndPalette').classList.add('hidden');
    const d = N.cur; N.cur = null; pendingId = null;
    // Like Keep, a note left completely empty is discarded.
    if (d && !d.trashed && !d.name.trim() && !d.body.replace('- [ ]', '').trim() && !d.labels.length && !(d.images || []).length && !(d.docs || []).length) { try { await napi('/' + d.id + '/delete', { method: 'POST' }); } catch (e) {} }
    load();
  });
  $('#ndClose').addEventListener('click', () => dlg.close());
  async function flag(body) { await saveText(); await napi('/' + N.cur.id, { method: 'POST', json: body }); Object.assign(N.cur, body); N.cur.modified = Date.now(); renderBar(); }
  $('#ndPin').addEventListener('click', () => flag({ favorite: !N.cur.favorite, archived: false }));
  $('#ndArchive').addEventListener('click', async () => { const a = !N.cur.archived; await flag({ archived: a, favorite: false }); toast(a ? 'Note archived' : 'Note unarchived'); if (a) dlg.close(); });
  $('#ndDelete').addEventListener('click', async () => { await flag({ trashed: true }); toast('Note moved to Trash'); dlg.close(); });
  $('#ndCopy').addEventListener('click', async () => { await saveText(); const r = await napi('/' + N.cur.id + '/copy', { method: 'POST' }); toast('Copy made'); openNote(r.id); });
  $('#ndLockBtn').addEventListener('click', async () => { try { const l = !N.cur.locked; await flag({ locked: l }); toast(l ? 'Note locked' : 'Note unlocked'); } catch (e) { toast(e.message); } });
  $('#ndColor').addEventListener('click', e => {
    e.stopPropagation(); const p = $('#ndPalette'); p.textContent = '';
    Object.keys(PAPERS).forEach(k => { const b = el('button', 'swatch' + (N.cur.paper === k ? ' on' : '')); b.type = 'button'; b.title = k; const c = paper(k); if (c) b.style.background = c;
      b.addEventListener('click', async () => { await flag({ paper: k }); p.classList.add('hidden'); }); p.append(b); });
    p.classList.toggle('hidden');
  });
  $('#ndLabelBtn').addEventListener('click', e => {
    e.stopPropagation(); const p = $('#ndPalette'); p.textContent = '';
    const chosen = new Set(N.cur.labels);
    [...new Set([...labels(), ...N.cur.labels])].sort().forEach(l => { const r = el('label', 'check'); const cb = el('input'); cb.type = 'checkbox'; cb.checked = chosen.has(l); cb.addEventListener('change', () => cb.checked ? chosen.add(l) : chosen.delete(l)); r.append(cb, document.createTextNode(l)); p.append(r); });
    const inp = el('input'); inp.placeholder = 'New label'; p.append(inp);
    const save = el('button', 'primary small', 'Save labels'); save.type = 'button';
    save.addEventListener('click', async () => { if (inp.value.trim()) chosen.add(inp.value.trim()); await flag({ labels: [...chosen] }); p.classList.add('hidden'); });
    p.append(save); p.addEventListener('click', ev => ev.stopPropagation()); p.classList.remove('hidden'); inp.focus();
  });
  dlg.addEventListener('click', () => $('#ndPalette').classList.add('hidden'));

  const repaint = () => { if (active()) { renderList(); if (N.cur) renderBar(); } };
  matchMedia('(prefers-color-scheme: dark)').addEventListener('change', repaint);
  new MutationObserver(repaint).observe(document.documentElement, { attributes: true, attributeFilter: ['data-theme'] });
  document.addEventListener('keydown', ev => {
    if (!active()) return;
    const typing = /INPUT|TEXTAREA|SELECT/.test(document.activeElement.tagName) || document.querySelector('dialog[open]');
    if (ev.key === '/' && !typing) { ev.preventDefault(); $('#nq').focus(); }
    else if ((ev.key === 'n' || ev.key === 'N') && !typing && !ev.ctrlKey && !ev.metaKey) { ev.preventDefault(); newNote(false); }
  });
  window.NotesUI = { enter: load };
})();
