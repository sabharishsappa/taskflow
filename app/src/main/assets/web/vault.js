'use strict';
// Vault: groups → sub-groups → field / value. Secrets and card numbers are never in listings;
// each one is fetched on its own (POST /reveal) when the user shows or copies it, and hidden again soon after.
(() => {
  Object.assign(ICONS, {
    card: 'M3 6h18v12H3zM3 10h18M7 15h4',
    login: 'M14 4h5v16h-5M10 8l4 4-4 4M14 12H3',
    email: 'M3 6h18v12H3zM3 7l9 6 9-6',
    wifi: 'M2 9a15 15 0 0 1 20 0M5 12.5a10 10 0 0 1 14 0M8.5 16a5 5 0 0 1 7 0M12 19.5h.01',
    phone: 'M7 3h10v18H7zM11 18h2',
    web: 'M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM3 12h18M12 3c3 3.5 3 14.5 0 18M12 3c-3 3.5-3 14.5 0 18',
    key: 'M8 14a4 4 0 1 1 0-.1M11 12h10M18 12v3M15 12v2',
    note: 'M5 4h14v16H5zM8 8h8M8 12h8M8 16h5',
    folder: 'M3 6h7l2 2h9v11H3z',
    eye: 'M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12zM12 12m-3 0a3 3 0 1 0 6 0a3 3 0 1 0 -6 0',
    eyeoff: 'M3 3l18 18M10.6 5.1A10 10 0 0 1 12 5c6.5 0 10 7 10 7a17 17 0 0 1-3.2 4M6.6 6.6A17 17 0 0 0 2 12s3.5 7 10 7a9.8 9.8 0 0 0 5.4-1.6M9.9 9.9a3 3 0 0 0 4.2 4.2',
    copy: 'M9 9h11v11H9zM5 15H4V4h11v1',
    edit: 'M4 20h4L19 9l-4-4L4 16zM14 6l4 4',
    trash: 'M4 7h16M10 11v6M14 11v6M6 7l1 13h10l1-13M9 7V4h6v3',
    plus: 'M12 5v14M5 12h14',
    up: 'M6 15l6-6 6 6', down: 'M6 9l6 6 6-6',
    more: 'M12 6h.01M12 12h.01M12 18h.01',
    clip: 'M21 11l-8.5 8.5a5 5 0 0 1-7-7L14 4a3.5 3.5 0 0 1 5 5l-8.5 8.5a2 2 0 0 1-3-3L15 7',
    doc: 'M6 3h8l4 4v14H6zM14 3v4h4M9 13h6M9 17h6',
    download: 'M12 4v11M7 10l5 5 5-5M5 20h14',
  });
  const VICONS = ['bank', 'card', 'login', 'email', 'wifi', 'shield', 'id', 'phone', 'home', 'web', 'key', 'note', 'folder'];
  const MASKED = k => k === 'SECRET' || k === 'CARD';
  const MONO = k => k === 'SECRET' || k === 'CARD' || k === 'NUMBER';
  const V = { meta: null, groups: [], q: '', selected: null, detail: null, open: new Set(), revealed: new Map(), tpl: null, timer: 0, remaining: 0, lastTick: 0 };

  function ibtn(iconKey, title, onClick, cls) {
    const b = el('button', 'iconbtn ' + (cls || '')); b.type = 'button'; b.title = title; b.setAttribute('aria-label', title); b.append(icon(iconKey));
    b.addEventListener('click', e => { e.stopPropagation(); onClick(e); }); return b;
  }
  const vapi = async (path, opts) => {
    try { const r = await api('/api/vault' + path, opts); V.remaining = 5 * 60 * 1000; V.lastTick = Date.now(); return r; }
    catch (e) { if (/Vault locked/.test(e.message)) { showLock(); } else if (/turned off/.test(e.message)) { showOff(); } throw e; }
  };
  const groupBadge = (g, size) => { const b = el('div', 'badge' + (size ? ' ' + size : '')); b.style.background = tint(g.color, .14); b.style.color = g.color; b.append(icon(g.icon)); return b; };

  // ---------------------------------------------------------------- view switching
  // Journal, Vault and Notes are three views of the same page.
  function setView(v) {
    const vault = v === 'vault', notes = v === 'notes';
    document.body.dataset.view = v;
    document.body.classList.toggle('invault', vault || notes);
    $('#vwJournal').classList.toggle('on', !vault && !notes); $('#vwVault').classList.toggle('on', vault); $('#vwNotes').classList.toggle('on', notes);
    $('#journalView').classList.toggle('hidden', vault || notes); $('#vaultView').classList.toggle('hidden', !vault); $('#notesView').classList.toggle('hidden', !notes);
    document.querySelectorAll('.journalonly').forEach(n => n.classList.toggle('hidden', vault || notes));
    if (vault) enter(); else stopTimer();
    if (notes && window.NotesUI) window.NotesUI.enter();
    try { sessionStorage.setItem('annals-view', v); } catch (e) {}
  }
  window.AnnalsView = setView;
  $('#vwJournal').addEventListener('click', () => setView('journal'));
  $('#vwVault').addEventListener('click', () => setView('vault'));
  $('#vwNotes').addEventListener('click', () => setView('notes'));

  async function enter() {
    try {
      const s = await api('/api/vault/status');
      if (!s.allowed) return showOff();
      if (!s.unlocked) return showLock(s);
      V.remaining = s.remaining; V.lastTick = Date.now();
      showOpen();
    } catch (e) { toast(e.message); }
  }
  function showOff() { stopTimer(); $('#vLock').classList.add('hidden'); $('#vOpen').classList.add('hidden'); $('#vOff').classList.remove('hidden'); }
  function showLock(s) {
    stopTimer(); V.detail = null; V.revealed.clear();
    $('#vOff').classList.add('hidden'); $('#vOpen').classList.add('hidden'); $('#vLock').classList.remove('hidden');
    $('#vErr').textContent = s && !s.hasPin ? 'Set an app lock PIN on the phone first (Settings → Security).' : '';
    if (s && s.numeric) $('#vPin').setAttribute('inputmode', 'numeric'); else $('#vPin').removeAttribute('inputmode');
    $('#vPin').value = ''; setTimeout(() => $('#vPin').focus(), 50);
  }
  async function showOpen() {
    $('#vOff').classList.add('hidden'); $('#vLock').classList.add('hidden'); $('#vOpen').classList.remove('hidden');
    startTimer(); await loadGroups();
    if (V.selected && V.groups.some(g => g.id === V.selected)) openGroup(V.selected); else renderDetail();
  }
  $('#vRetry').addEventListener('click', enter);
  $('#vUnlockForm').addEventListener('submit', async ev => {
    ev.preventDefault(); $('#vErr').textContent = '';
    try { await api('/api/vault/unlock', { method: 'POST', json: { pin: $('#vPin').value } }); $('#vPin').value = ''; V.remaining = 5 * 60 * 1000; V.lastTick = Date.now(); showOpen(); }
    catch (e) { $('#vErr').textContent = e.message; $('#vPin').select(); }
  });
  $('#vLockBtn').addEventListener('click', async () => { try { await api('/api/vault/lock', { method: 'POST' }); } catch (e) {} showLock(); });

  function startTimer() { stopTimer(); V.timer = setInterval(tick, 1000); tick(); }
  function stopTimer() { clearInterval(V.timer); V.timer = 0; }
  function tick() {
    const left = Math.max(0, V.remaining - (Date.now() - V.lastTick));
    const s = Math.ceil(left / 1000);
    $('#vTimer').textContent = 'Unlocked · locks in ' + Math.floor(s / 60) + ':' + String(s % 60).padStart(2, '0');
    if (left <= 0) showLock();
    // Revealed values are hidden again after 20 s.
    let changed = false; const now = Date.now();
    V.revealed.forEach((v, k) => { if (now - v.at > 20000) { V.revealed.delete(k); changed = true; } });
    if (changed) renderDetail();
  }

  // ---------------------------------------------------------------- list
  async function loadGroups() {
    const r = await vapi('/groups' + (V.q ? '?q=' + encodeURIComponent(V.q) : ''));
    V.groups = r.groups; renderGroups(); checkBlank();
  }
  async function checkBlank() {
    try { const n = (await vapi('/empty')).count; $('#vClean').classList.toggle('hidden', !n); $('#vCleanTitle').textContent = n + ' blank field' + (n === 1 ? '' : 's') + ' in your Vault'; } catch (e) {}
  }
  async function cleanup(group) {
    const r = await vapi('/cleanup', { method: 'POST', json: group ? { group } : {} });
    toast('Removed ' + r.fields + ' blank fields and ' + r.sections + ' empty sub-groups'); refresh();
  }
  $('#vCleanBtn').addEventListener('click', () => cleanup(null));
  function renderGroups() {
    const box = $('#vGroups'); box.textContent = '';
    $('#vCount').textContent = V.q ? V.groups.length + ' match' + (V.groups.length === 1 ? '' : 'es') : V.groups.length + ' group' + (V.groups.length === 1 ? '' : 's');
    if (!V.groups.length) {
      const e = el('div', 'vempty'); e.append(el('b', null, V.q ? 'Nothing matches “' + V.q + '”' : 'Your Vault is empty'),
        el('div', 'muted small', V.q ? 'Search looks at group, sub-group and field names. Values are never searched.' : 'Create a group such as ABC Bank, then add your own sub-groups and fields.'));
      box.append(e); return;
    }
    V.groups.forEach(g => {
      const row = el('button', 'vgroup' + (g.id === V.selected ? ' sel' : '')); row.type = 'button';
      const body = el('div', 'vgbody');
      const name = el('div', 'vgname'); highlightQ(g.name, name); if (g.favorite) name.append(el('span', 'star', '★'));
      body.append(name);
      if (g.sections.length) {
        const chips = el('div', 'vgchips');
        g.sections.slice(0, 5).forEach(s => { const c = el('span', 'vchip'); highlightQ(s, c); if (V.q && s.toLowerCase().includes(V.q.toLowerCase())) { c.style.background = tint(g.color, .16); c.style.color = g.color; } chips.append(c); });
        if (g.sections.length > 5) chips.append(el('span', 'muted small', '+' + (g.sections.length - 5)));
        body.append(chips);
      } else body.append(el('div', 'muted small', 'No sub-groups yet'));
      row.append(groupBadge(g), body);
      row.addEventListener('click', () => openGroup(g.id));
      box.append(row);
    });
  }
  function highlightQ(text, node) {
    const q = V.q.trim(); if (!q) { node.append(document.createTextNode(text)); return; }
    const i = text.toLowerCase().indexOf(q.toLowerCase());
    if (i < 0) { node.append(document.createTextNode(text)); return; }
    node.append(document.createTextNode(text.slice(0, i)), el('mark', null, text.slice(i, i + q.length)), document.createTextNode(text.slice(i + q.length)));
  }
  let qTimer = 0;
  $('#vq').addEventListener('input', () => { clearTimeout(qTimer); qTimer = setTimeout(async () => {
    V.q = $('#vq').value.trim(); await loadGroups();
    // A single hit opens straight away, like jumping to "ABC Bank".
    if (V.q && V.groups.length === 1 && V.selected !== V.groups[0].id) openGroup(V.groups[0].id);
  }, 180); });

  // ---------------------------------------------------------------- detail
  async function openGroup(id, keepOpen) {
    const first = V.selected !== id;
    V.selected = id;
    try { V.detail = await vapi('/groups/' + id); } catch (e) { if (!/locked|off/.test(e.message)) toast(e.message); return; }
    if (first && !keepOpen) {
      V.open = new Set(); V.revealed.clear();
      const q = V.q.toLowerCase();
      const hit = q && V.detail.sections.filter(s => s.name.toLowerCase().includes(q) || s.fields.some(f => f.label.toLowerCase().includes(q)));
      if (hit && hit.length) hit.forEach(s => V.open.add(s.id));
      else { const hs = V.detail.sections.filter(s => s.name); if (hs.length === 1) V.open.add(hs[0].id); }
    }
    renderGroups(); renderDetail();
  }
  async function refresh() { await loadGroups(); if (V.selected) await openGroup(V.selected, true); }

  function renderDetail() {
    const box = $('#vDetail'); box.textContent = '';
    const d = V.detail;
    if (!d) {
      const e = el('div', 'vplaceholder');
      const sh = el('div', 'vshield'); sh.append(icon('shield'));
      e.append(sh, el('h2', null, 'Pick a group'), el('p', 'muted', 'Search for a bank, card or login on the left, then open a sub-group to see its details. Every value has a copy button.'));
      box.append(e); return;
    }
    const head = el('div', 'vhead');
    const titles = el('div', 'vtitles'); titles.append(el('h1', null, d.name));
    const heads = d.sections.filter(s => s.name);
    const top = d.sections.find(s => !s.name);
    const allF = d.sections.flatMap(s => s.fields);
    const nDocs = allF.filter(f => f.doc).length, nFields = allF.length - nDocs;
    const pl = (n, w) => n + ' ' + w + (n === 1 ? '' : 's');
    titles.append(el('div', 'muted small', [heads.length ? pl(heads.length, 'sub-group') : null, pl(nFields, 'field'), nDocs ? pl(nDocs, 'document') : null,
      'updated ' + new Date(d.modified).toLocaleDateString(undefined, { day: 'numeric', month: 'short', year: 'numeric' })].filter(Boolean).join(' · ')));
    const acts = el('div', 'vacts');
    const fav = el('button', 'ghost small' + (d.favorite ? ' on' : ''), d.favorite ? '★ Favourite' : '☆ Favourite');
    fav.addEventListener('click', async () => { await vapi('/groups/' + d.id, { method: 'POST', json: { favorite: !d.favorite } }); refresh(); });
    const all = heads.length && heads.every(s => V.open.has(s.id));
    const exp = el('button', 'ghost small', all ? 'Collapse all' : 'Expand all');
    exp.addEventListener('click', () => { V.open = all ? new Set() : new Set(heads.map(s => s.id)); renderDetail(); });
    if (heads.length < 2) exp.classList.add('hidden');
    acts.append(fav, exp, menuButton([
      ['Edit name, icon & note', () => openGroupEdit(d)],
      ['Add field', () => addTopField()],
      ['Attach document', () => pickFiles(null)],
      ['Add sub-group', () => openSection(null)],
      ['Remove blank fields', () => cleanup(d.id)],
      ['Duplicate group', async () => { const r = await vapi('/groups/' + d.id + '/copy', { method: 'POST' }); V.selected = null; await loadGroups(); openGroup(r.id); toast('Copy created'); }],
      ['Delete group', async () => { if (!confirm('Delete “' + d.name + '” and everything in it?')) return; await vapi('/groups/' + d.id + '/delete', { method: 'POST' }); V.selected = null; V.detail = null; refresh(); toast('Deleted'); }, 'danger'],
    ]));
    head.append(groupBadge(d, 'big'), titles, acts);
    box.append(head);
    if (d.note) box.append(el('p', 'vnote', d.note));

    // Details kept straight in the group, shown without a sub-group heading.
    if ((top && top.fields.length) || !heads.length) {
      const card = el('section', 'vsec card open vtop');
      if (!top || !top.fields.length) card.append(el('p', 'muted small vhint', 'Add details such as Policy number or Renewal date, and attach documents like the policy copy. Use sub-groups only when this group has several parts, for example two cards.'));
      if (top && top.fields.length) { const table = el('div', 'vtable'); top.fields.forEach((f, fi) => table.append(f.doc ? docRow(top, f, fi) : fieldRow(top, f, fi))); card.append(table); }
      card.append(addRow(() => addTopField(), () => pickFiles(null)));
      box.append(card);
    }
    heads.forEach((s, si) => box.append(sectionCard(d, s, si, heads.length)));
    const add = el('button', 'ghost vaddsec', '＋ Add sub-group'); add.addEventListener('click', () => openSection(null)); box.append(add);
    if (!heads.length) box.append(el('div', 'muted small vhint2', 'Optional. For groups with several parts, such as Savings account and Debit card.'));
    // Drop files anywhere on the group to attach them to it.
    box.ondragover = ev => { if (ev.dataTransfer && [...ev.dataTransfer.types].includes('Files')) { ev.preventDefault(); box.classList.add('vdrop'); } };
    box.ondragleave = () => box.classList.remove('vdrop');
    box.ondrop = ev => { if (!ev.dataTransfer || !ev.dataTransfer.files.length) return; ev.preventDefault(); box.classList.remove('vdrop'); upload(null, ev.dataTransfer.files); };
  }

  function addRow(onField, onAttach) {
    const r = el('div', 'vaddrow');
    const a = el('button', 'link vaddfield', '＋ Add field'); a.addEventListener('click', onField);
    const b = el('button', 'link vaddfield'); b.append(icon('clip'), document.createTextNode(' Attach document')); b.addEventListener('click', onAttach);
    r.append(a, b); return r;
  }
  async function addTopField() {
    try { const r = await vapi('/groups/' + V.selected + '/top', { method: 'POST' }); openField({ id: r.id, name: '', fields: [] }, null); } catch (e) { toast(e.message); }
  }
  function pickFiles(sectionId) {
    const inp = el('input'); inp.type = 'file'; inp.multiple = true;
    inp.addEventListener('change', () => { if (inp.files.length) upload(sectionId, inp.files); });
    inp.click();
  }
  async function upload(sectionId, files) {
    for (const f of files) {
      const fd = new FormData(); fd.append('file', f, f.name);
      toast('Uploading ' + f.name + '…');
      try { await vapi('/groups/' + V.selected + '/upload' + (sectionId ? '?section=' + encodeURIComponent(sectionId) : ''), { method: 'POST', body: fd }); }
      catch (e) { toast(e.message); return; }
    }
    toast(files.length === 1 ? 'Document attached' : files.length + ' documents attached'); refresh();
  }
  const sizeText = n => !n ? '' : n < 1024 ? n + ' B' : n < 1048576 ? Math.round(n / 1024) + ' KB' : (n / 1048576).toFixed(1) + ' MB';
  async function docBlob(f, inline) {
    const r = await fetch('/api/vault/fields/' + f.id + '/file' + (inline ? '?inline=1' : ''), { headers: { 'X-Annals': '1' }, credentials: 'same-origin' });
    if (r.status === 412) { showLock(); throw new Error('Vault locked'); }
    if (!r.ok) throw new Error('Could not load the document');
    return r.blob();
  }
  function docRow(s, f, fi) {
    const row = el('div', 'vrow vdoc');
    const ic = el('div', 'vdocic'); ic.append(icon('doc'));
    const name = el('button', 'link vdocname', f.name);
    name.addEventListener('click', async () => { try { const u = URL.createObjectURL(await docBlob(f, true)); window.open(u, '_blank', 'noopener'); setTimeout(() => URL.revokeObjectURL(u), 60000); } catch (e) { toast(e.message); } });
    const meta = el('div', 'muted small', [(f.name.split('.').length > 1 ? f.name.split('.').pop().toUpperCase().slice(0, 4) : 'File'), sizeText(f.size)].filter(Boolean).join(' · '));
    const t = el('div', 'vdoct'); t.append(name, meta);
    const acts = el('div', 'vrowacts');
    acts.append(ibtn('download', 'Download', async () => {
      try { const u = URL.createObjectURL(await docBlob(f)); const l = el('a'); l.href = u; l.download = f.name; document.body.append(l); l.click(); l.remove(); setTimeout(() => URL.revokeObjectURL(u), 60000); } catch (e) { toast(e.message); }
    }));
    acts.append(menuButton([
      ['Rename', async () => { const n = prompt('Rename document', f.name); if (n && n.trim()) { await vapi('/fields/' + f.id + '/rename', { method: 'POST', json: { name: n } }); refresh(); } }],
      fi > 0 ? ['Move up', async () => { await vapi('/fields/' + f.id + '/move', { method: 'POST', json: { delta: -1 } }); refresh(); }] : null,
      fi < s.fields.length - 1 ? ['Move down', async () => { await vapi('/fields/' + f.id + '/move', { method: 'POST', json: { delta: 1 } }); refresh(); }] : null,
      ['Remove', async () => { if (!confirm('Remove “' + f.name + '”?')) return; await vapi('/fields/' + f.id + '/delete', { method: 'POST' }); refresh(); }, 'danger'],
    ].filter(Boolean)));
    const lead = el('div', 'vdoclead'); lead.append(ic, t);
    row.append(lead, acts);
    return row;
  }

  function sectionCard(d, s, si, count) {
    const open = V.open.has(s.id);
    const card = el('section', 'vsec card' + (open ? ' open' : ''));
    if (open) card.style.borderColor = tint(d.color, .5);
    const h = el('div', 'vsechead'); h.tabIndex = 0; h.setAttribute('role', 'button'); h.setAttribute('aria-expanded', String(open));
    const ib = el('div', 'badge small'); ib.style.background = tint(d.color, .12); ib.style.color = d.color; ib.append(icon(s.icon || 'folder'));
    const nd = s.fields.filter(f => f.doc).length, nf = s.fields.length - nd;
    const t = el('div', 'vsect'); t.append(el('div', 'vsecname', s.name), el('div', 'muted small', open ? nf + (nf === 1 ? ' field' : ' fields') + (nd ? ' · ' + nd + (nd === 1 ? ' document' : ' documents') : '') : (s.fields.slice(0, 4).map(f => f.label).join(' · ') || 'No fields yet')));
    const tools = el('div', 'vsectools');
    tools.append(menuButton([
      ['Add field', () => openField(s, null)],
      ['Attach document', () => pickFiles(s.id)],
      ['Rename', () => openSection(s)],
      si > 0 ? ['Move up', async () => { await vapi('/sections/' + s.id + '/move', { method: 'POST', json: { delta: -1 } }); refresh(); }] : null,
      si < count - 1 ? ['Move down', async () => { await vapi('/sections/' + s.id + '/move', { method: 'POST', json: { delta: 1 } }); refresh(); }] : null,
      ['Delete sub-group', async () => { if (!confirm('Delete “' + s.name + '” and its ' + s.fields.length + ' details?')) return; await vapi('/sections/' + s.id + '/delete', { method: 'POST' }); refresh(); }, 'danger'],
    ].filter(Boolean)));
    const ch = chevron(); tools.append(ch);
    h.append(ib, t, tools);
    const toggle = () => { if (V.open.has(s.id)) V.open.delete(s.id); else V.open.add(s.id); renderDetail(); };
    h.addEventListener('click', toggle); h.addEventListener('keydown', e => { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); toggle(); } });
    card.append(h);
    if (open) {
      const table = el('div', 'vtable');
      s.fields.forEach((f, fi) => table.append(f.doc ? docRow(s, f, fi) : fieldRow(s, f, fi)));
      card.append(table);
      card.append(addRow(() => openField(s, null), () => pickFiles(s.id)));
    }
    return card;
  }

  function fieldRow(s, f, fi) {
    const row = el('div', 'vrow');
    row.append(el('div', 'vlabel', f.label));
    const val = el('div', 'vval' + (MONO(f.kind) ? ' mono' : ''));
    const rev = V.revealed.get(f.id);
    if (f.empty) { val.classList.add('vadd'); val.textContent = 'Add value'; val.addEventListener('click', () => openField(s, f)); }
    else if (MASKED(f.kind)) val.textContent = rev ? (f.kind === 'CARD' ? groupCard(rev.value) : rev.value) : f.preview;
    else if (f.kind === 'URL' && /^https?:\/\//i.test(f.value)) { const a = el('a', null, f.value); a.href = f.value; a.target = '_blank'; a.rel = 'noopener noreferrer'; val.append(a); }
    else val.textContent = f.value;
    if (rev) val.classList.add('revealed');
    const acts = el('div', 'vrowacts');
    if (MASKED(f.kind) && !f.empty) acts.append(ibtn(rev ? 'eyeoff' : 'eye', rev ? 'Hide' : 'Show', () => reveal(f)));
    acts.append(ibtn('copy', 'Copy ' + f.label, () => copyField(f), f.empty ? 'dim' : ''));
    acts.append(ibtn('edit', 'Edit', () => openField(s, f), 'soft'));
    row.append(val, acts);
    return row;
  }
  const groupCard = v => { const d = v.replace(/\D/g, ''); return d.length >= 12 ? d.match(/.{1,4}/g).join(' ') : v; };

  async function reveal(f) {
    if (V.revealed.has(f.id)) { V.revealed.delete(f.id); renderDetail(); return; }
    try { const r = await vapi('/fields/' + f.id + '/reveal', { method: 'POST' }); V.revealed.set(f.id, { value: r.value, at: Date.now() }); renderDetail(); }
    catch (e) { if (!/locked|off/.test(e.message)) toast(e.message); }
  }
  async function copyField(f) {
    if (f.empty) return;
    let text = f.value;
    try { if (MASKED(f.kind)) text = (await vapi('/fields/' + f.id + '/reveal', { method: 'POST' })).copy; } catch (e) { return; }
    const ok = await writeClipboard(text);
    if (!ok) { toast('Copy was blocked by the browser'); return; }
    if (MASKED(f.kind)) {
      toast(f.label + ' copied · clipboard clears in 30 s');
      clearTimeout(copyField.t); copyField.t = setTimeout(() => clearClipboard(text), 30000);
    } else toast(f.label + ' copied');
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
    const b = ibtn('more', 'More options', () => { document.querySelectorAll('.vmenu').forEach(m => m !== menu && m.classList.add('hidden')); menu.classList.toggle('hidden'); });
    const menu = el('div', 'vmenu card hidden');
    items.forEach(([label, fn, cls]) => { const i = el('button', 'vmi ' + (cls || ''), label); i.type = 'button'; i.addEventListener('click', e => { e.stopPropagation(); menu.classList.add('hidden'); fn(); }); menu.append(i); });
    wrap.append(b, menu); return wrap;
  }
  document.addEventListener('click', () => document.querySelectorAll('.vmenu').forEach(m => m.classList.add('hidden')));

  // ---------------------------------------------------------------- dialogs
  document.querySelectorAll('.vdialog [data-close]').forEach(b => b.addEventListener('click', () => b.closest('dialog').close()));
  let tplCache = null;
  async function templates() { if (!tplCache) tplCache = await vapi('/templates'); return tplCache; }

  let newIcon = 'folder';
  function iconPicker(box, current, onPick) {
    box.textContent = '';
    VICONS.forEach(k => { const b = el('button', 'vicon' + (k === current ? ' on' : '')); b.type = 'button'; b.title = k; b.append(icon(k));
      b.addEventListener('click', () => { onPick(k); box.querySelectorAll('.vicon').forEach(n => n.classList.toggle('on', n === b)); }); box.append(b); });
  }
  $('#vNew').addEventListener('click', () => {
    newIcon = 'folder'; iconPicker($('#vgIcons'), newIcon, k => { newIcon = k; });
    $('#vgName').value = ''; $('#vgDialog').showModal(); $('#vgName').focus();
  });
  $('#vgForm').addEventListener('submit', async ev => {
    ev.preventDefault();
    try {
      const r = await vapi('/groups', { method: 'POST', json: { name: $('#vgName').value, icon: newIcon } });
      $('#vgDialog').close(); V.selected = null; await loadGroups(); await openGroup(r.id); addTopField();
    } catch (e) { toast(e.message); }
  });

  let fieldCtx = null;
  async function openField(s, f) {
    const t = await templates();
    fieldCtx = { section: s, field: f };
    $('#vfTitle').textContent = f ? 'Edit field' : (s.name ? 'Add field · ' + s.name : 'Add field');
    const kinds = $('#vfKind'); if (!kinds.length) t.kinds.forEach(k => kinds.add(new Option(k.label, k.key)));
    $('#vfLabel').value = f ? f.label : ''; kinds.value = f ? f.kind : 'TEXT';
    const v = $('#vfValue'); v.value = ''; v.placeholder = '';
    if (f && !f.empty) {
      if (MASKED(f.kind)) { const r = V.revealed.get(f.id); if (r) v.value = r.value; else { v.placeholder = 'Unchanged · type to replace'; } }
      else v.value = f.value;
    }
    fieldCtx.kindTouched = !!f;
    $('#vfDelete').classList.toggle('hidden', !f);
    showValue(!(f && MASKED(f.kind))); syncKind();
    $('#vfDialog').showModal(); (f ? v : $('#vfLabel')).focus();
  }
  function showValue(on) { const v = $('#vfValue'); v.type = on ? 'text' : 'password'; const b = $('#vfShow'); b.textContent = ''; b.append(icon(on ? 'eyeoff' : 'eye')); }
  function syncKind() {
    const k = $('#vfKind').value;
    $('#vfGen').classList.toggle('hidden', k !== 'SECRET'); $('#vfShow').classList.toggle('hidden', k !== 'SECRET');
    if (k !== 'SECRET') showValue(true);
    $('#vfHint').textContent = k === 'SECRET' ? 'Hidden until shown. Copies clear from the clipboard after 30 s.' : k === 'CARD' ? 'Shown as •••• 1234 until revealed.' : '';
    $('#vfValue').inputMode = k === 'CARD' || k === 'NUMBER' ? 'numeric' : k === 'EMAIL' ? 'email' : k === 'URL' ? 'url' : k === 'PHONE' ? 'tel' : 'text';
  }
  const guessKind = l => { l = l.toLowerCase();
    if (/(pass(word|code)?|\bpin\b|m-?pin|cvv|cvc|\botp\b|secret|security answer|backup codes)/.test(l)) return 'SECRET';
    if (/card number/.test(l)) return 'CARD'; if (/expiry|valid|date/.test(l)) return 'DATE'; if (/e-?mail/.test(l)) return 'EMAIL';
    if (/website|url|link/.test(l)) return 'URL'; if (/phone|mobile|helpline/.test(l)) return 'PHONE'; if (/number|ifsc|a\/c/.test(l)) return 'NUMBER'; return 'TEXT'; };
  $('#vfLabel').addEventListener('input', () => { if (!fieldCtx.kindTouched) { $('#vfKind').value = guessKind($('#vfLabel').value); syncKind(); if ($('#vfKind').value === 'SECRET') showValue(false); } });
  $('#vfKind').addEventListener('change', () => { fieldCtx.kindTouched = true; syncKind(); });
  $('#vfShow').addEventListener('click', () => showValue($('#vfValue').type === 'password'));
  $('#vfGen').addEventListener('click', () => { $('#vfValue').value = generate(16); showValue(true); });
  $('#vfDelete').addEventListener('click', async () => {
    if (!confirm('Delete “' + fieldCtx.field.label + '”?')) return;
    await vapi('/fields/' + fieldCtx.field.id + '/delete', { method: 'POST' }); $('#vfDialog').close(); refresh();
  });
  $('#vfForm').addEventListener('submit', async ev => {
    ev.preventDefault();
    const f = fieldCtx.field, kind = $('#vfKind').value, raw = $('#vfValue').value;
    const body = { label: $('#vfLabel').value.trim(), kind };
    if (f) body.id = f.id;
    // A masked value left blank keeps what's stored, so the browser never needs it to rename a field.
    if (!(f && MASKED(f.kind) && !f.empty && raw === '' && !V.revealed.has(f.id))) body.value = kind === 'CARD' ? raw.replace(/\D/g, '') : raw.trim();
    try { await vapi('/sections/' + fieldCtx.section.id + '/fields', { method: 'POST', json: body }); if (f) V.revealed.delete(f.id); $('#vfDialog').close(); refresh(); }
    catch (e) { toast(e.message); }
  });
  function generate(n) {
    const sets = ['abcdefghijkmnpqrstuvwxyz', 'ABCDEFGHJKLMNPQRSTUVWXYZ', '23456789', '!@#$%&*?-_=+'], all = sets.join('');
    const rnd = m => { const a = new Uint32Array(1); const lim = Math.floor(0x100000000 / m) * m; do crypto.getRandomValues(a); while (a[0] >= lim); return a[0] % m; };
    const out = Array.from({ length: n }, () => all[rnd(all.length)]);
    const pos = [...Array(n).keys()]; for (let i = n - 1; i > 0; i--) { const j = rnd(i + 1); [pos[i], pos[j]] = [pos[j], pos[i]]; }
    sets.forEach((s, i) => { out[pos[i]] = s[rnd(s.length)]; });
    return out.join('');
  }

  let sectionCtx = null;
  function openSection(s) {
    sectionCtx = s;
    $('#vsTitle').textContent = s ? 'Rename sub-group' : 'Add sub-group';
    $('#vsName').value = s ? s.name : '';
    $('#vsDialog').showModal(); $('#vsName').focus();
  }
  $('#vsForm').addEventListener('submit', async ev => {
    ev.preventDefault();
    try {
      if (sectionCtx) { await vapi('/sections/' + sectionCtx.id, { method: 'POST', json: { name: $('#vsName').value } }); $('#vsDialog').close(); refresh(); }
      else {
        const r = await vapi('/groups/' + V.selected + '/sections', { method: 'POST', json: { name: $('#vsName').value } });
        V.open.add(r.id); $('#vsDialog').close(); await refresh();
        // Straight on to the first field of the new sub-group.
        const sec = V.detail && V.detail.sections.find(x => x.id === r.id); if (sec) openField(sec, null);
      }
    } catch (e) { toast(e.message); }
  });

  let editIcon = null;
  function openGroupEdit(d) {
    $('#veName').value = d.name; $('#veNote').value = d.note || ''; editIcon = d.icon;
    iconPicker($('#veIcons'), editIcon, k => { editIcon = k; });
    $('#veDialog').showModal();
  }
  $('#veForm').addEventListener('submit', async ev => {
    ev.preventDefault();
    try { await vapi('/groups/' + V.selected, { method: 'POST', json: { name: $('#veName').value, note: $('#veNote').value, icon: editIcon } }); $('#veDialog').close(); refresh(); }
    catch (e) { toast(e.message); }
  });

  // ---------------------------------------------------------------- keys + hook
  document.addEventListener('keydown', ev => {
    if (document.body.dataset.view !== 'vault') return;
    const typing = /INPUT|TEXTAREA|SELECT/.test(document.activeElement.tagName) || document.querySelector('dialog[open]');
    if (ev.key === '/' && !typing) { ev.preventDefault(); $('#vq').focus(); }
    else if (ev.key === 'Escape' && document.activeElement === $('#vq') && $('#vq').value) { $('#vq').value = ''; V.q = ''; loadGroups(); }
  });

  window.VaultUI = {
    onMeta(meta) {
      const allowed = !!(meta.vault && meta.vault.allowed);
      $('#views').classList.remove('hidden');
      if (!V.meta) { V.meta = meta; let v = null; try { v = sessionStorage.getItem('annals-view'); } catch (e) {} if (v === 'vault' && allowed) setView('vault'); else if (v === 'notes') setView('notes'); }
    },
  };
})();
