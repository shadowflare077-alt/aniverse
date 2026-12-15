/* AniVerse web app - uses the same REST API as the Android app */
const state = {
  token: localStorage.getItem('aniverse_web_token') || '',
  user: null,
  feed: null,
  current: null,
  authMode: 'login',
  hls: null,
  progressTimer: null,
  lastEpisodeId: 0,
};

const $ = (s) => document.querySelector(s);
const apiBase = '/api';

async function api(path, { method = 'GET', body } = {}) {
  const headers = {};
  if (state.token) headers.Authorization = `Bearer ${state.token}`;
  if (body) headers['Content-Type'] = 'application/json';
  const res = await fetch(apiBase + path, { method, headers, body: body ? JSON.stringify(body) : undefined });
  const text = await res.text();
  const data = text ? JSON.parse(text) : {};
  if (!res.ok) throw new Error(data.error || `Request failed (${res.status})`);
  return data;
}

const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

function posterUrl(path) {
  if (!path) return '';
  return path.startsWith('http') ? path : path;
}

function card(title) {
  const el = document.createElement('div');
  el.className = 'card';
  el.innerHTML = `
    <div class="poster">
      <img loading="lazy" src="${esc(posterUrl(title.posterUrl))}" alt="${esc(title.title)}" />
      <span class="badge">${Number(title.rating || 0).toFixed(1)}</span>
    </div>
    <div class="name">${esc(title.title)}</div>
    <div class="sub">${esc([title.year, (title.genres || [])[0]].filter(Boolean).join(' · '))}</div>`;
  el.addEventListener('click', () => openDetails(title.id));
  return el;
}

function row(title, items) {
  if (!items || !items.length) return null;
  const block = document.createElement('div');
  block.className = 'row-block';
  block.innerHTML = `<h2>${esc(title)}</h2>`;
  const scroller = document.createElement('div');
  scroller.className = 'scroller';
  items.forEach((t) => scroller.append(card(t)));
  block.append(scroller);
  return block;
}

async function loadHome() {
  const rows = $('#rows');
  rows.innerHTML = '<p class="muted" style="padding:0 24px">Loading…</p>';
  try {
    state.feed = await api('/catalog/home');
    const { featured, trending, continueWatching, recommended, recentlyAdded, popularMovies, anime } = state.feed;

    if (featured && featured.length) {
      const hero = featured[0];
      $('#hero').classList.remove('hidden');
      $('.hero-media').style.backgroundImage = `url('${hero.bannerUrl || hero.posterUrl || ''}')`;
      $('#hero-title').textContent = hero.title;
      $('#hero-meta').textContent = [hero.year, hero.type, hero.ageRating, `★ ${Number(hero.rating).toFixed(1)}`].filter(Boolean).join(' · ');
      $('#hero-desc').textContent = hero.description || '';
      $('#hero-play').onclick = () => openDetails(hero.id);
      $('#hero-info').onclick = () => openDetails(hero.id);
    }

    rows.innerHTML = '';
    [
      ['Continue watching', continueWatching],
      ['Trending now', trending],
      ['Recommended for you', recommended],
      ['New releases', recentlyAdded],
      ['Popular movies', popularMovies],
      ['Top anime', anime],
    ].forEach(([label, items]) => {
      const r = row(label, items);
      if (r) rows.append(r);
    });
    if (!rows.children.length) rows.innerHTML = '<p class="muted" style="padding:0 24px">No content yet. Add titles in the admin dashboard.</p>';
  } catch (err) {
    rows.innerHTML = `<p class="error" style="padding:0 24px">${esc(err.message)}</p>`;
  }
}

async function search(term) {
  const rows = $('#rows');
  const empty = $('#empty');
  if (!term.trim()) {
    empty.classList.add('hidden');
    rows.classList.remove('hidden');
    return loadHome();
  }
  try {
    const data = await api(`/catalog/titles?q=${encodeURIComponent(term)}&limit=30`);
    rows.innerHTML = '';
    empty.classList.add('hidden');
    if (!data.items.length) {
      empty.classList.remove('hidden');
      return;
    }
    const r = row(`Results for “${term}”`, data.items);
    if (r) rows.append(r);
  } catch (err) {
    rows.innerHTML = `<p class="error" style="padding:0 24px">${esc(err.message)}</p>`;
  }
}

async function openDetails(id) {
  try {
    const title = await api(`/catalog/titles/${id}`);
    state.current = title;
    $('#modal').classList.remove('hidden');
    $('#modal-media').style.backgroundImage = `url('${title.bannerUrl || title.posterUrl || ''}')`;
    $('#modal-title').textContent = title.title;
    $('#modal-meta').textContent = [title.year, title.type, title.language, title.ageRating, `★ ${Number(title.rating).toFixed(1)}`, (title.genres || []).join(', ')].filter(Boolean).join(' · ');
    $('#modal-desc').textContent = title.description || '';

    const episodes = [...(title.seasons || []).flatMap((s) => s.episodes.map((e) => ({ ...e, season: s.number }))), ...(title.episodes || [])];
    const list = $('#modal-episodes');
    list.innerHTML = episodes.length ? '<h3 style="margin:0 0 4px">Episodes</h3>' : '';
    episodes.forEach((ep, index) => {
      const div = document.createElement('div');
      div.className = 'episode';
      div.innerHTML = `<span>E${ep.number} · ${esc(ep.name)}${ep.hlsUrl ? ' <span class="muted">HLS</span>' : ''}</span><span class="muted">▶</span>`;
      div.onclick = () => playEpisode(ep.id, `${title.title} · E${ep.number}`);
      list.append(div);
      if (index === 0) {
        $('#modal-play').onclick = () => playEpisode(ep.id, `${title.title} · E${ep.number}`);
      }
    });
    if (!episodes.length) $('#modal-play').disabled = true;
    $('#modal-play').disabled = !episodes.length;
    $('#modal-list').onclick = toggleWatchlist;
  } catch (err) {
    alert(err.message);
  }
}

async function toggleWatchlist() {
  if (!state.token) return showAuth();
  const id = state.current?.id;
  if (!id) return;
  try {
    await api('/library/watchlist', { method: 'POST', body: { titleId: id } });
    $('#modal-list').textContent = '✓ In watchlist';
  } catch (err) {
    alert(err.message);
  }
}

async function playEpisode(episodeId, label) {
  if (!state.token) return showAuth();
  try {
    const info = await api(`/library/play/${episodeId}`);
    state.lastEpisodeId = episodeId;
    const src = info.hlsUrl || info.videoUrl;
    if (!src) return alert('This episode has no video source yet.');
    $('#player').classList.remove('hidden');
    $('#modal').classList.add('hidden');
    $('#player-title').textContent = label || info.titleName;
    const video = $('#video');
    if (state.hls) { state.hls.destroy(); state.hls = null; }
    if (src.endsWith('.m3u8') && window.Hls && window.Hls.isSupported()) {
      state.hls = new Hls();
      state.hls.loadSource(src);
      state.hls.attachMedia(video);
    } else {
      video.src = src;
    }
    video.currentTime = info.resumeAtSec || 0;
    await video.play().catch(() => {});

    clearInterval(state.progressTimer);
    state.progressTimer = setInterval(() => {
      if (!video.duration) return;
      api('/library/progress', {
        method: 'POST',
        body: { episodeId, positionSec: video.currentTime, durationSec: video.duration },
      }).catch(() => {});
    }, 15000);
  } catch (err) {
    alert(err.message);
  }
}

function closePlayer() {
  const video = $('#video');
  clearInterval(state.progressTimer);
  if (state.lastEpisodeId && video.duration) {
    api('/library/progress', {
      method: 'POST',
      body: { episodeId: state.lastEpisodeId, positionSec: video.currentTime, durationSec: video.duration },
    }).catch(() => {});
  }
  video.pause();
  video.removeAttribute('src');
  video.load();
  if (state.hls) { state.hls.destroy(); state.hls = null; }
  $('#player').classList.add('hidden');
}

/* --------------------------------- auth ---------------------------------- */
function showAuth() {
  $('#auth').classList.remove('hidden');
  $('#auth-title').textContent = state.authMode === 'login' ? 'Log in' : 'Create an account';
  $('#auth-name').classList.toggle('hidden', state.authMode === 'login');
  $('#auth-submit').textContent = state.authMode === 'login' ? 'Log in' : 'Sign up';
  $('#auth-toggle').textContent = state.authMode === 'login' ? 'Create an account' : 'I already have an account';
}

function hideAuth() {
  $('#auth').classList.add('hidden');
  $('#auth-error').textContent = '';
}

$('#auth-toggle').onclick = () => {
  state.authMode = state.authMode === 'login' ? 'register' : 'login';
  showAuth();
};

$('#auth-form').addEventListener('submit', async (e) => {
  e.preventDefault();
  $('#auth-error').textContent = '';
  const email = $('#auth-email').value.trim();
  const password = $('#auth-password').value;
  const name = $('#auth-name').value.trim();
  try {
    const data = state.authMode === 'login'
      ? await api('/auth/login', { method: 'POST', body: { email, password } })
      : await api('/auth/register', { method: 'POST', body: { email, password, name: name || email.split('@')[0] } });
    state.token = data.token;
    state.user = data.user;
    localStorage.setItem('aniverse_web_token', data.token);
    updateAuthButton();
    hideAuth();
    await loadHome();
  } catch (err) {
    $('#auth-error').textContent = err.message;
  }
});

function updateAuthButton() {
  $('#auth-btn').textContent = state.token ? 'Log out' : 'Log in';
}

$('#auth-btn').onclick = () => {
  if (!state.token) return showAuth();
  state.token = '';
  state.user = null;
  localStorage.removeItem('aniverse_web_token');
  updateAuthButton();
  loadHome();
};

/* -------------------------------- events --------------------------------- */
let searchTimer;
$('#search').addEventListener('input', (e) => {
  clearTimeout(searchTimer);
  const value = e.target.value;
  searchTimer = setTimeout(() => search(value), 300);
});

$('#logo').onclick = (e) => {
  e.preventDefault();
  $('#search').value = '';
  loadHome();
};

$('#mylist-btn').onclick = async () => {
  if (!state.token) return showAuth();
  try {
    const items = await api('/library/watchlist');
    const rows = $('#rows');
    $('#hero').classList.add('hidden');
    rows.innerHTML = '';
    const r = row('My list', items);
    rows.append(r || Object.assign(document.createElement('p'), { className: 'muted', textContent: 'Your list is empty.' }));
  } catch (err) {
    alert(err.message);
  }
};

$('#modal-close').onclick = () => $('#modal').classList.add('hidden');
$('#modal').addEventListener('click', (e) => { if (e.target.id === 'modal') $('#modal').classList.add('hidden'); });
$('#player-close').onclick = closePlayer;
document.addEventListener('keydown', (e) => {
  if (e.key === 'Escape') {
    $('#modal').classList.add('hidden');
    if (!$('#player').classList.contains('hidden')) closePlayer();
  }
});

updateAuthButton();
loadHome();
