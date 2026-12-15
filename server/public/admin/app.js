/* AniVerse admin dashboard - vanilla JS SPA */
const state = {
  token: localStorage.getItem('aniverse_token') || '',
  user: null,
  titles: [],
  genres: [],
  contentTitleId: null,
  media: [],
  uploadAssetId: null,
};

const $ = (sel) => document.querySelector(sel);
const el = (tag, props = {}, ...children) => {
  const node = document.createElement(tag);
  Object.assign(node, props);
  children.forEach((c) => node.append(c instanceof Node ? c : document.createTextNode(String(c))));
  return node;
};
const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

function toast(message, bad = false) {
  const t = $('#toast');
  t.textContent = message;
  t.className = `toast${bad ? ' bad' : ''}`;
  clearTimeout(t._timer);
  t._timer = setTimeout(() => t.classList.add('hidden'), 3500);
}

async function api(path, { method = 'GET', body, raw } = {}) {
  const headers = {};
  if (state.token) headers.Authorization = `Bearer ${state.token}`;
  if (body && !raw) headers['Content-Type'] = 'application/json';
  const res = await fetch(`/api${path}`, { method, headers, body: raw ? body : body ? JSON.stringify(body) : undefined });
  const text = await res.text();
  const data = text ? JSON.parse(text) : {};
  if (!res.ok) throw new Error(data.error || `Request failed (${res.status})`);
  return data;
}

/* ---------------------------------- auth ---------------------------------- */
$('#login-form').addEventListener('submit', async (e) => {
  e.preventDefault();
  $('#login-error').textContent = '';
  try {
    const data = await api('/auth/login', {
      method: 'POST',
      body: { email: $('#login-email').value.trim(), password: $('#login-password').value },
    });
    if (data.user.role !== 'ADMIN') throw new Error('This account is not an administrator');
    state.token = data.token;
    state.user = data.user;
    localStorage.setItem('aniverse_token', data.token);
    openDashboard();
  } catch (err) {
    $('#login-error').textContent = err.message;
  }
});

$('#logout').addEventListener('click', () => {
  localStorage.removeItem('aniverse_token');
  location.reload();
});

async function openDashboard() {
  $('#login-view').classList.add('hidden');
  $('#dash-view').classList.remove('hidden');
  $('#whoami').textContent = state.user?.email || '';
  await Promise.all([loadGenres(), loadTitles(), loadStats(), loadMedia()]);
  switchTab('overview');
}

async function boot() {
  if (!state.token) return;
  try {
    const me = await api('/auth/me');
    if (me.user.role !== 'ADMIN') throw new Error('not admin');
    state.user = me.user;
    openDashboard();
  } catch {
    localStorage.removeItem('aniverse_token');
    state.token = '';
  }
}

/* ----------------------------------- tabs --------------------------------- */
document.querySelectorAll('.sidebar nav button').forEach((btn) => {
  btn.addEventListener('click', () => switchTab(btn.dataset.tab));
});

function switchTab(name) {
  document.querySelectorAll('.sidebar nav button').forEach((b) => b.classList.toggle('active', b.dataset.tab === name));
  document.querySelectorAll('.tab').forEach((t) => t.classList.add('hidden'));
  $(`#tab-${name}`).classList.remove('hidden');
  if (name === 'overview') loadStats();
  if (name === 'titles') loadTitles();
  if (name === 'content') loadContent();
  if (name === 'uploads') loadMedia();
  if (name === 'users') loadUsers();
  if (name === 'payments') loadPayments();
  if (name === 'reports') loadReports();
}

/* --------------------------------- overview -------------------------------- */
async function loadStats() {
  const s = await api('/admin/stats');
  const cards = [
    ['Total users', s.totalUsers], ['New users (7d)', s.newUsers7d], ['Titles', s.totalTitles],
    ['Published', s.publishedTitles], ['Episodes', s.totalEpisodes], ['Total views', s.totalViews],
    ['Open reports', s.openReports],
  ];
  $('#stats').replaceChildren(
    ...cards.map(([label, value]) => el('div', { className: 'stat' }, el('div', { className: 'v' }, value), el('div', { className: 'l' }, label)))
  );
  const table = $('#top-titles');
  table.replaceChildren(
    el('tr', {}, el('th', {}, 'Title'), el('th', {}, 'Views')),
    ...s.topTitles.map((t) => el('tr', {}, el('td', {}, t.title), el('td', {}, t.views)))
  );
}

/* ---------------------------------- titles -------------------------------- */
async function loadGenres() {
  state.genres = await api('/admin/genres');
  $('#genre-checks').replaceChildren(
    ...state.genres.map((g) =>
      el('label', {}, el('input', { type: 'checkbox', value: String(g.id), className: 'genre-cb' }), g.name)
    )
  );
}

async function loadTitles() {
  const term = $('#title-search').value.trim();
  state.titles = await api(`/admin/titles?q=${encodeURIComponent(term)}`);
  $('#titles-table').replaceChildren(
    el('tr', {}, ...['', 'Title', 'Type', 'Year', 'Episodes', 'Views', 'Status', 'Actions'].map((h) => el('th', {}, h))),
    ...state.titles.map((t) =>
      el(
        'tr', {},
        el('td', {}, el('img', { src: t.posterUrl || '', alt: '' })),
        el('td', {}, t.title, el('div', { className: 'muted' }, t.genres.join(', '))),
        el('td', {}, t.type),
        el('td', {}, t.year || '-'),
        el('td', {}, t.episodeCount),
        el('td', {}, t.views),
        el('td', {}, el('span', { className: `pill ${t.status === 'PUBLISHED' ? 'pub' : 'draft'}` }, t.status)),
        el('td', {},
          el('div', { className: 'actions' },
            el('button', { className: 'btn sm', onclick: () => editTitle(t) }, 'Edit'),
            el('button', { className: 'btn sm', onclick: () => togglePublish(t) }, t.status === 'PUBLISHED' ? 'Unpublish' : 'Publish'),
            el('button', { className: 'btn sm danger', onclick: () => deleteTitle(t) }, 'Delete')
          )
        )
      )
    )
  );
  $('#content-title').replaceChildren(
    ...state.titles.map((t) => el('option', { value: String(t.id) }, `${t.title} (${t.type})`))
  );
  if (state.contentTitleId) $('#content-title').value = String(state.contentTitleId);
}

$('#title-search').addEventListener('input', () => loadTitles());

$('#new-title').addEventListener('click', () => {
  $('#title-form').classList.remove('hidden');
  $('#title-form-heading').textContent = 'New title';
  $('#title-form').reset();
  $('#f-id').value = '';
  document.querySelectorAll('.genre-cb').forEach((c) => (c.checked = false));
});

$('#cancel-title').addEventListener('click', () => $('#title-form').classList.add('hidden'));

function editTitle(t) {
  $('#title-form').classList.remove('hidden');
  $('#title-form-heading').textContent = `Edit: ${t.title}`;
  $('#f-id').value = t.id;
  $('#f-title').value = t.title;
  $('#f-type').value = t.type;
  $('#f-year').value = t.year || '';
  $('#f-language').value = t.language || '';
  $('#f-age').value = t.ageRating || '16+';
  $('#f-rating').value = t.rating || 0;
  $('#f-status').value = t.status;
  $('#f-featured').checked = t.featured;
  $('#f-description').value = t.description || '';
  $('#f-poster').value = t.posterUrl || '';
  $('#f-banner').value = t.bannerUrl || '';
  document.querySelectorAll('.genre-cb').forEach((c) => {
    c.checked = t.genres.includes(state.genres.find((g) => String(g.id) === c.value)?.name);
  });
  window.scrollTo({ top: 0, behavior: 'smooth' });
}

async function uploadImage(input, target) {
  const file = input.files?.[0];
  if (!file) return;
  const form = new FormData();
  form.append('file', file);
  const data = await api('/admin/upload?kind=image', { method: 'POST', body: form, raw: true });
  target.value = data.url;
  toast('Image uploaded');
}

$('#f-poster-file').addEventListener('change', (e) => uploadImage(e.target, $('#f-poster')).catch((err) => toast(err.message, true)));
$('#f-banner-file').addEventListener('change', (e) => uploadImage(e.target, $('#f-banner')).catch((err) => toast(err.message, true)));

$('#title-form').addEventListener('submit', async (e) => {
  e.preventDefault();
  const body = {
    title: $('#f-title').value.trim(),
    type: $('#f-type').value,
    year: $('#f-year').value,
    language: $('#f-language').value,
    ageRating: $('#f-age').value,
    rating: $('#f-rating').value,
    status: $('#f-status').value,
    featured: $('#f-featured').checked,
    description: $('#f-description').value,
    posterUrl: $('#f-poster').value,
    bannerUrl: $('#f-banner').value,
    genreIds: [...document.querySelectorAll('.genre-cb:checked')].map((c) => Number(c.value)),
  };
  const id = $('#f-id').value;
  try {
    if (id) await api(`/admin/titles/${id}`, { method: 'PATCH', body });
    else await api('/admin/titles', { method: 'POST', body });
    toast('Title saved');
    $('#title-form').classList.add('hidden');
    await loadTitles();
  } catch (err) {
    toast(err.message, true);
  }
});

async function togglePublish(t) {
  await api(`/admin/titles/${t.id}`, { method: 'PATCH', body: { status: t.status === 'PUBLISHED' ? 'DRAFT' : 'PUBLISHED' } });
  loadTitles();
}

async function deleteTitle(t) {
  if (!confirm(`Delete "${t.title}" and all its episodes?`)) return;
  await api(`/admin/titles/${t.id}`, { method: 'DELETE' });
  toast('Title deleted');
  loadTitles();
}

/* ---------------------------- seasons and episodes ------------------------- */
$('#content-title').addEventListener('change', (e) => {
  state.contentTitleId = Number(e.target.value);
  loadContent();
});

$('#add-season').addEventListener('click', async () => {
  const titleId = Number($('#content-title').value);
  if (!titleId) return toast('Create a title first', true);
  const number = prompt('Season number?', '1');
  if (!number) return;
  try {
    await api(`/admin/titles/${titleId}/seasons`, { method: 'POST', body: { number: Number(number), name: `Season ${number}` } });
    toast('Season added');
    loadContent();
  } catch (err) {
    toast(err.message, true);
  }
});

async function loadContent() {
  if (!state.titles.length) await loadTitles();
  const titleId = Number($('#content-title').value || state.contentTitleId);
  if (!titleId) return;
  state.contentTitleId = titleId;
  const detail = await api(`/catalog/titles/${titleId}`);
  const seasons = detail.seasons;
  $('#e-season').replaceChildren(
    el('option', { value: '' }, 'No season (movie)'),
    ...seasons.map((s) => el('option', { value: String(s.id) }, s.name || `Season ${s.number}`))
  );
  $('#seasons').replaceChildren(
    ...seasons.map((s) =>
      el('div', { className: 'season-block' },
        el('div', { className: 'season-head' },
          el('strong', {}, s.name || `Season ${s.number}`),
          el('div', { className: 'actions' },
            el('button', { className: 'btn sm', onclick: () => openEpisodeForm(null, s.id) }, 'Add episode'),
            el('button', { className: 'btn sm danger', onclick: () => deleteSeason(s.id) }, 'Delete season')
          )
        ),
        ...(s.episodes.length
          ? s.episodes.map((ep) =>
              el('div', { className: 'ep-row' },
                el('div', {},
                  el('strong', {}, `E${ep.number} · ${ep.name}`),
                  el('div', { className: 'muted' }, `${ep.published ? 'Published' : 'Draft'} · ${ep.views} views · ${ep.hlsUrl ? 'HLS' : ep.videoUrl ? 'MP4' : 'No source'}`)
                ),
                el('div', { className: 'actions' },
                  el('button', { className: 'btn sm', onclick: () => openEpisodeForm(ep, s.id) }, 'Edit'),
                  el('button', { className: 'btn sm danger', onclick: () => deleteEpisode(ep.id) }, 'Delete')
                )
              )
            )
          : [el('div', { className: 'muted', style: 'padding:8px 0' }, 'No episodes yet.')])
      )
    ),
    ...(detail.episodes.length
      ? [el('div', { className: 'season-block' },
          el('div', { className: 'season-head' }, el('strong', {}, 'Standalone / Movie'),
            el('button', { className: 'btn sm', onclick: () => openEpisodeForm(null, '') }, 'Add episode')),
          ...detail.episodes.map((ep) =>
            el('div', { className: 'ep-row' },
              el('strong', {}, ep.name),
              el('div', { className: 'actions' },
                el('button', { className: 'btn sm', onclick: () => openEpisodeForm(ep, '') }, 'Edit'),
                el('button', { className: 'btn sm danger', onclick: () => deleteEpisode(ep.id) }, 'Delete')
              )
            )
          )
        )]
      : []),
    ...(!seasons.length && !detail.episodes.length
      ? [el('p', { className: 'muted' }, 'Add a season (for series) or an episode (for movies).')]
      : [])
  );
}

function openEpisodeForm(ep, seasonId) {
  $('#episode-form').classList.remove('hidden');
  $('#episode-heading').textContent = ep ? `Edit: ${ep.name}` : 'Add episode';
  $('#e-id').value = ep?.id || '';
  $('#e-season').value = String(ep?.seasonId || seasonId || '');
  $('#e-number').value = ep?.number || 1;
  $('#e-name').value = ep?.name || '';
  $('#e-duration').value = ep?.durationSec || '';
  $('#e-video').value = ep?.videoUrl || '';
  $('#e-hls').value = ep?.hlsUrl || '';
  $('#e-thumb').value = ep?.thumbnailUrl || '';
  $('#e-description').value = ep?.description || '';
  $('#e-published').checked = ep ? ep.published : true;
  $('#e-audios').value = (ep?.audios || []).map((a) => a.label || a.lang).join(', ');
  $('#e-subs').value = (ep?.subtitles || []).map((s) => `${s.lang}|${s.label}|${s.url}`).join('\n');
}

$('#cancel-episode').addEventListener('click', () => $('#episode-form').classList.add('hidden'));

$('#episode-form').addEventListener('submit', async (e) => {
  e.preventDefault();
  const body = {
    titleId: Number($('#content-title').value),
    seasonId: $('#e-season').value ? Number($('#e-season').value) : null,
    number: Number($('#e-number').value),
    name: $('#e-name').value.trim() || `Episode ${$('#e-number').value}`,
    durationSec: Number($('#e-duration').value) || 0,
    videoUrl: $('#e-video').value.trim() || null,
    hlsUrl: $('#e-hls').value.trim() || null,
    thumbnailUrl: $('#e-thumb').value.trim() || null,
    description: $('#e-description').value,
    published: $('#e-published').checked,
    audios: $('#e-audios').value.split(',').map((s) => s.trim()).filter(Boolean).map((label) => ({ lang: label.slice(0, 2).toLowerCase(), label })),
    subtitles: $('#e-subs').value.split('\n').map((line) => line.split('|').map((s) => s.trim())).filter((p) => p.length === 3 && p[2]).map(([lang, label, url]) => ({ lang, label, url })),
  };
  const id = $('#e-id').value;
  try {
    if (id) await api(`/admin/episodes/${id}`, { method: 'PATCH', body });
    else await api('/admin/episodes', { method: 'POST', body });
    toast('Episode saved');
    $('#episode-form').classList.add('hidden');
    loadContent();
  } catch (err) {
    toast(err.message, true);
  }
});

async function deleteEpisode(id) {
  if (!confirm('Delete this episode?')) return;
  await api(`/admin/episodes/${id}`, { method: 'DELETE' });
  loadContent();
}

async function deleteSeason(id) {
  if (!confirm('Delete this season and its episodes?')) return;
  await api(`/admin/seasons/${id}`, { method: 'DELETE' });
  loadContent();
}

/* --------------------------------- uploads -------------------------------- */
$('#upload-btn').addEventListener('click', () => {
  const file = $('#video-file').files?.[0];
  if (!file) return toast('Choose a video file first', true);
  const form = new FormData();
  form.append('file', file);
  const xhr = new XMLHttpRequest();
  xhr.open('POST', '/api/admin/upload');
  xhr.setRequestHeader('Authorization', `Bearer ${state.token}`);
  xhr.upload.onprogress = (e) => {
    if (e.lengthComputable) {
      const pct = Math.round((e.loaded / e.total) * 100);
      $('#upload-bar').style.width = `${pct}%`;
      $('#upload-status').textContent = `${pct}% uploaded (${(e.loaded / 1048576).toFixed(1)} MB)`;
    }
  };
  xhr.onload = () => {
    try {
      const data = JSON.parse(xhr.responseText);
      if (xhr.status >= 300) throw new Error(data.error || 'Upload failed');
      state.uploadAssetId = data.assetId;
      $('#upload-status').textContent = `Uploaded: ${data.url}`;
      $('#transcode-btn').disabled = false;
      toast('Video uploaded');
      loadMedia();
    } catch (err) {
      toast(err.message, true);
      $('#upload-status').textContent = '';
    }
  };
  xhr.onerror = () => toast('Network error during upload', true);
  xhr.send(form);
});

$('#transcode-btn').addEventListener('click', async () => {
  if (!state.uploadAssetId) return;
  try {
    const data = await api(`/admin/media/${state.uploadAssetId}/transcode`, { method: 'POST' });
    toast(`Transcoding started. HLS URL: ${data.hlsUrl}`);
    pollAsset(state.uploadAssetId);
  } catch (err) {
    toast(err.message, true);
  }
});

async function pollAsset(id) {
  const asset = await api(`/admin/media/${id}`);
  if (asset.status === 'PROCESSING') {
    $('#upload-status').textContent = 'Transcoding to HLS...';
    setTimeout(() => pollAsset(id), 3000);
    return;
  }
  if (asset.status === 'READY') {
    $('#upload-status').textContent = `HLS ready: ${asset.hlsUrl} (${asset.renditions.join(', ')})`;
    toast('HLS ready. Paste the URL in an episode.');
  } else if (asset.status === 'FAILED') {
    $('#upload-status').textContent = `Transcoding failed: ${asset.error}`;
    toast(asset.error || 'Transcoding failed', true);
  }
  loadMedia();
}

async function loadMedia() {
  state.media = await api('/admin/media');
  $('#media-table').replaceChildren(
    el('tr', {}, ...['File', 'Size', 'Status', 'HLS', 'Actions'].map((h) => el('th', {}, h))),
    ...state.media.map((m) =>
      el('tr', {},
        el('td', {}, m.originalName || m.filename),
        el('td', {}, `${(m.sizeBytes / 1048576).toFixed(1)} MB`),
        el('td', {}, el('span', { className: `pill ${m.status === 'READY' ? 'pub' : m.status === 'FAILED' ? 'bad' : 'draft'}` }, m.status)),
        el('td', {}, m.hlsUrl || '-'),
        el('td', {}, el('div', { className: 'actions' },
          el('button', { className: 'btn sm', onclick: () => startTranscode(m.id) }, 'Transcode'),
          el('button', { className: 'btn sm', onclick: () => copy(m.url) }, 'Copy MP4 URL'),
          el('button', { className: 'btn sm danger', onclick: () => deleteMedia(m.id) }, 'Delete')
        ))
      )
    )
  );
}

async function startTranscode(id) {
  try {
    await api(`/admin/media/${id}/transcode`, { method: 'POST' });
    toast('Transcoding started');
    pollAsset(id);
  } catch (err) {
    toast(err.message, true);
  }
}

async function deleteMedia(id) {
  if (!confirm('Delete this media file?')) return;
  await api(`/admin/media/${id}`, { method: 'DELETE' });
  loadMedia();
}

function copy(text) {
  navigator.clipboard?.writeText(text).then(() => toast('Copied'));
}

/* ---------------------------------- users --------------------------------- */
$('#user-search').addEventListener('input', () => loadUsers());

async function loadUsers() {
  const users = await api(`/admin/users?q=${encodeURIComponent($('#user-search').value.trim())}`);
  $('#users-table').replaceChildren(
    el('tr', {}, ...['Email', 'Name', 'Role', 'Joined', 'Actions'].map((h) => el('th', {}, h))),
    ...users.map((u) =>
      el('tr', {},
        el('td', {}, u.email),
        el('td', {}, u.name || '-'),
        el('td', {}, u.role),
        el('td', {}, new Date(u.createdAt + 'Z').toLocaleDateString()),
        el('td', {}, el('div', { className: 'actions' },
          el('button', { className: 'btn sm', onclick: () => setRole(u.id, u.role === 'ADMIN' ? 'USER' : 'ADMIN') }, u.role === 'ADMIN' ? 'Make user' : 'Make admin'),
          el('button', { className: 'btn sm danger', onclick: () => deleteUser(u.id, u.email) }, 'Delete')
        ))
      )
    )
  );
}

async function setRole(id, role) {
  try {
    await api(`/admin/users/${id}/role`, { method: 'PATCH', body: { role } });
    toast('Role updated');
    loadUsers();
  } catch (err) {
    toast(err.message, true);
  }
}

async function deleteUser(id, email) {
  if (!confirm(`Delete user ${email}?`)) return;
  try {
    await api(`/admin/users/${id}`, { method: 'DELETE' });
    loadUsers();
  } catch (err) {
    toast(err.message, true);
  }
}

/* --------------------------------- payments ------------------------------- */
$('#payment-filter').addEventListener('change', () => loadPayments());
$('#payment-refresh').addEventListener('click', () => loadPayments());

async function loadPayments() {
  const status = $('#payment-filter').value;
  const orders = await api(`/admin/premium/orders${status ? `?status=${status}` : ''}`);
  $('#payments-table').replaceChildren(
    el('tr', {}, ...['User', 'Plan', 'Amount', 'Order', 'UTR', 'Status', 'Paid until', 'Actions'].map((h) => el('th', {}, h))),
    ...orders.map((o) =>
      el('tr', {},
        el('td', {}, o.userEmail || '-'),
        el('td', {}, o.plan),
        el('td', {}, `₹${o.amountInr}`),
        el('td', {}, o.reference),
        el('td', {}, o.utr || '-'),
        el('td', {}, o.status),
        el('td', {}, o.premiumUntil ? o.premiumUntil.slice(0, 10) : '-'),
        el('td', {}, el('div', { className: 'actions' },
          el('button', { className: 'btn sm', onclick: () => setOrder(o.id, 'PAID') }, 'Mark paid'),
          el('button', { className: 'btn sm danger', onclick: () => setOrder(o.id, 'REJECTED') }, 'Reject')
        ))
      )
    )
  );
}

async function setOrder(id, status) {
  if (status === 'PAID' && !confirm('Did you see this payment in your UPI or bank app?')) return;
  try {
    const res = await api(`/admin/premium/orders/${id}`, { method: 'PATCH', body: { status } });
    toast(res.premiumUntil ? `Premium until ${res.premiumUntil.slice(0, 10)}` : res.message);
    loadPayments();
  } catch (err) {
    toast(err.message, true);
  }
}

/* --------------------------------- reports -------------------------------- */
async function loadReports() {
  const reports = await api('/admin/reports');
  $('#reports-table').replaceChildren(
    el('tr', {}, ...['Title', 'User', 'Reason', 'Status', 'Date', 'Actions'].map((h) => el('th', {}, h))),
    ...reports.map((r) =>
      el('tr', {},
        el('td', {}, r.titleName || '-'),
        el('td', {}, r.userEmail || '-'),
        el('td', {}, r.reason),
        el('td', {}, r.status),
        el('td', {}, new Date(r.createdAt + 'Z').toLocaleDateString()),
        el('td', {}, el('div', { className: 'actions' },
          el('button', { className: 'btn sm', onclick: () => setReport(r.id, 'REVIEWED') }, 'Reviewed'),
          el('button', { className: 'btn sm', onclick: () => setReport(r.id, 'DISMISSED') }, 'Dismiss')
        ))
      )
    )
  );
}

async function setReport(id, status) {
  await api(`/admin/reports/${id}`, { method: 'PATCH', body: { status } });
  loadReports();
}

/* ------------------------------- notifications ---------------------------- */
$('#notify-form').addEventListener('submit', async (e) => {
  e.preventDefault();
  try {
    await api('/admin/notifications', { method: 'POST', body: { title: $('#n-title').value, body: $('#n-body').value } });
    toast('Notification sent');
    e.target.reset();
  } catch (err) {
    toast(err.message, true);
  }
});

boot();
