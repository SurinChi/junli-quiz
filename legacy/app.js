import {
  APP_VERSION, FORM_ENDPOINT, SITE_URL, RANDOM_COUNT, EXAM_COUNT,
  EXAM_DURATION_MS, MAX_ATTACHMENTS, MAX_ATTACHMENT_BYTES, MODES, MODE_ORDER, MODE_LABEL,
  ico, esc, $, $$, round1, clamp, uid, shuffle, formatTime, formatDuration, formatSize,
  formatClock, displayName, lettersOf, state, saveState, saveStateSoon,
  toast, showDialog, inputDialog, sortSaves, modeTitle, defaultState,
  ANNOUNCEMENT_SEEN_KEY, isLegacyDefault, setLegacyDefault,
} from './js/core.js';
import {
  activeBank, currentBankVersion, pendingBankVersion, promoteStagedBank,
  consumeBankNotice, checkBankUpdate,
} from './js/bank.js';

const app = $('#app');
const overlays = $('#overlays');

let questions = [];
let knowledge = [];
let terms = [];
const qById = new Map();
const kById = new Map();
const tById = new Map();

let currentRoute = { name: 'practice', params: [] };
let returnHash = '#/practice';
let oobeStep = 0;
let bankFiles = [];
let revealedTermId = null;
let intervals = new Set();
let activeTiming = null;
let quizRuntime = null;
let suppressClickUntil = 0;
let reviewSaveId = null;
let reviewIndex = 0;
let searchFilter = 'all';

const AGREEMENT_SECTIONS = [
  ['一、服务内容', '“军理刷题”网页版是一款在浏览器本地运行的军事理论学习工具，提供单项选择题练习、知识点速记、名词解释和本地学习记录。题库与学习资料仅供学习参考，不代表官方答案。'],
  ['二、使用方式', '本站无需注册账号，也不提供在线账号服务。请按自己的学习需要合理使用；请勿将本站用于考试作弊或其他违反法律法规和考场规则的用途。'],
  ['三、本地数据', '答题记录、存档和设置只保存在当前浏览器的本地存储（localStorage）中。你可以通过设置页或浏览器清除站点数据来删除它们；清除浏览器数据、更换浏览器或更换设备后不会同步。'],
  ['四、联网与数据', '只有以下操作会联网：题库静默更新会在启动时从 Gitee 读取题库版本并下载题库文件；反馈和题库勘误/新增会在你点击发送时通过 FormSubmit 发到作者邮箱。本站不会上传你的学习记录。'],
  ['五、内容与责任', '我们尽力校对题库和知识点，但不保证全部内容完全无误。请自行判断并合理使用；因依赖本站内容或使用本站产生的后果，由使用者自行承担。'],
  ['六、协议变更', '本协议可能随版本更新而调整。协议更新后继续使用本站，即表示你接受更新后的内容；如不同意，请停止使用。'],
];

const LICENSE_ENTRIES = [
  ['Mochi Compose（界面风格参考）', 'Apache License 2.0', 'https://github.com/feice11/mochi-compose'],
  ['题库与学习资料', '由原 Android 版《军理刷题》整理提供', SITE_URL],
  ['本站实现', '纯静态 HTML / CSS / JavaScript，不使用第三方 JavaScript 库', SITE_URL],
];

// ---------- helpers ----------

function ic(name) { return ico(name); }
function addInterval(fn, ms) { const id = setInterval(fn, ms); intervals.add(id); return id; }
function findSave(kind, id) {
  const key = { quiz: 'quizSaves', knowledge: 'knowledgeSaves', term: 'termSaves' }[kind];
  return (state[key] || []).find(s => s.id === id) || null;
}
function saveKey(kind) { return { quiz: 'quizSaves', knowledge: 'knowledgeSaves', term: 'termSaves' }[kind]; }
function sameSet(a, b) {
  if (!a || !b || a.length !== b.length) return false;
  const x = [...a].sort((m, n) => m - n);
  const y = [...b].sort((m, n) => m - n);
  return x.every((v, i) => v === y[i]);
}
function currentHash() { return location.hash || '#/practice'; }
function rootHashFor(name) { return name === 'knowledge' ? '#/knowledge' : name === 'terms' ? '#/terms' : '#/practice'; }
function encodeParam(v) { return encodeURIComponent(v); }

function topbarRoot() {
  return `<div class="topbar"><div class="topbar-row">
    <button class="icon-btn" data-open="search" aria-label="搜索">${ic('search')}</button>
    <span style="flex:1"></span>
    <button class="icon-btn" data-open="drawer" aria-label="菜单">${ic('menu')}</button>
  </div></div>`;
}

function topbarBack(title, parent, subtitle = '', right = '') {
  return `<div class="topbar"><div class="topbar-row">
    <button class="icon-btn" data-back="${esc(parent)}" aria-label="返回">${ic('back')}</button>
    <div class="topbar-center"><div class="top-title">${esc(title)}</div>${subtitle ? `<div class="top-subtitle">${subtitle}</div>` : ''}</div>
    ${right || '<span class="top-spacer"></span>'}
  </div></div>`;
}

function tabbar(active) {
  return `<nav class="tabbar" aria-label="主导航"><div class="tabbar-inner">
    <button class="tab-item ${active === 'practice' ? 'active' : ''}" data-tab="#/practice" aria-label="刷题">${ic('edit')}<span>刷题</span></button>
    <button class="tab-item ${active === 'knowledge' ? 'active' : ''}" data-tab="#/knowledge" aria-label="速记">${ic('star')}<span>速记</span></button>
    <button class="tab-item ${active === 'terms' ? 'active' : ''}" data-tab="#/terms" aria-label="名词">${ic('list')}<span>名词</span></button>
  </div></nav>`;
}

function emptyState(title, message, actionHtml = '') {
  return `<div class="empty-state"><div class="empty-title">${esc(title)}</div>${message ? `<div class="empty-message">${esc(message)}</div>` : ''}${actionHtml ? `<div style="margin-top:18px">${actionHtml}</div>` : ''}</div>`;
}

function screenWrap(inner, cls = '') { return `<div class="screen ${cls}">${inner}</div>`; }

// ---------- navigation ----------

function navigate(hash) {
  closeDrawer();
  if (location.hash === hash) { renderApp(false); }
  else { location.hash = hash; }
}

function parseRoute() {
  const raw = location.hash.replace(/^#\/?/, '');
  const p = raw.split('/').filter(Boolean).map(part => { try { return decodeURIComponent(part); } catch (_) { return part; } });
  if (!p.length) return { name: 'practice', params: [] };
  const a = p[0];
  if (a === 'mode' && p[1] && MODES[p[1]]) return { name: 'mode', params: [p[1]] };
  if (a === 'quiz' && p[1]) return { name: 'quiz', params: [p[1]] };
  if (a === 'result' && p[1]) return { name: 'result', params: [p[1]] };
  if (a === 'review' && p[1]) return { name: 'review', params: [p[1]] };
  if (a === 'knowledge' && p[1] === 'run' && p[2]) return { name: 'knowledgeRun', params: [p[2]] };
  if (a === 'terms' && p[1] === 'run' && p[2]) return { name: 'termRun', params: [p[2]] };
  if (['practice', 'knowledge', 'terms', 'search', 'settings', 'licenses', 'agreement', 'feedback', 'bankUpdate'].includes(a)) return { name: a, params: [] };
  return { name: 'practice', params: [] };
}

function parentHashFor(route) {
  switch (route.name) {
    case 'practice': case 'knowledge': case 'terms': return null;
    case 'mode': return '#/practice';
    case 'quiz': { const s = findSave('quiz', route.params[0]); return s ? `#/mode/${s.mode}` : '#/practice'; }
    case 'result': { const s = findSave('quiz', route.params[0]); return s ? `#/mode/${s.mode}` : '#/practice'; }
    case 'review': return `#/result/${encodeParam(route.params[0])}`;
    case 'knowledgeRun': return '#/knowledge';
    case 'termRun': return '#/terms';
    default: return returnHash || '#/practice';
  }
}

// ---------- timing / cleanup ----------

function cleanupScreen() {
  intervals.forEach(id => clearInterval(id));
  intervals.clear();
  const hadTiming = !!activeTiming;
  activeTiming = null;
  quizRuntime = null;
  revealedTermId = null;
  if (hadTiming) saveState();
  closeDrawer();
  closeSheet();
}

function stopTiming() {
  if (activeTiming) {
    clearInterval(activeTiming.timer);
    intervals.delete(activeTiming.timer);
    activeTiming = null;
    saveState();
  }
}

function startTiming(kind, save) {
  if (activeTiming && activeTiming.kind === kind && activeTiming.id === save.id) return;
  stopTiming();
  const t = { kind, id: save.id, last: Date.now(), unsaved: 0, timer: null };
  t.timer = addInterval(() => {
    const now = Date.now();
    const delta = Math.min(Math.max(0, now - t.last), 60000);
    t.last = now;
    const s = findSave(kind, save.id);
    if (!s) return;
    s.timeSpentMs = (s.timeSpentMs || 0) + delta;
    t.unsaved += delta;
    if (t.unsaved >= 5000) { t.unsaved = 0; saveState(); }
  }, 1000);
  activeTiming = t;
}

// ---------- drawer / sheet ----------

function closeDrawer() { const el = $('#drawer-layer'); if (el) el.remove(); }
function closeSheet() { const el = $('#sheet-layer'); if (el) el.remove(); }

function openDrawer() {
  closeDrawer();
  const layer = document.createElement('div');
  layer.className = 'drawer-layer';
  layer.id = 'drawer-layer';
  layer.innerHTML = `<div class="drawer-scrim"></div><aside class="drawer" aria-label="菜单"><div class="drawer-body card">
    <button class="row clickable has-icon" data-drawer="#/settings"><span class="row-icon">${ic('settings')}</span><span class="row-main"><span class="row-title">设置</span></span><span class="chevron">${ic('chevron')}</span></button>
    <button class="row clickable has-icon" data-drawer="#/bankUpdate"><span class="row-icon">${ic('refresh')}</span><span class="row-main"><span class="row-title">题库勘误/新增</span></span><span class="chevron">${ic('chevron')}</span></button>
    <button class="row clickable has-icon" data-drawer="#/feedback"><span class="row-icon">${ic('mail')}</span><span class="row-main"><span class="row-title">反馈</span></span><span class="chevron">${ic('chevron')}</span></button>
    <button class="row clickable has-icon" data-drawer="#/licenses"><span class="row-icon">${ic('info')}</span><span class="row-main"><span class="row-title">开源软件许可</span></span><span class="chevron">${ic('chevron')}</span></button>
    <button class="row clickable has-icon" data-drawer="#/agreement"><span class="row-icon">${ic('lock')}</span><span class="row-main"><span class="row-title">用户协议</span></span><span class="chevron">${ic('chevron')}</span></button>
    <button class="row clickable has-icon" data-drawer="new"><span class="row-icon">${ic('refresh')}</span><span class="row-main"><span class="row-title">切换新版</span></span><span class="chevron">${ic('chevron')}</span></button>
  </div>
  <div class="authors-box" aria-label="作者与贡献者">
    <button class="author-item" type="button" data-drawer="profile"><span class="author-role">作者</span><img class="author-avatar" src="./assets/avatar.png" alt=""><span class="author-name">SurinChi</span></button>
    <button class="author-item" type="button" data-drawer="ack"><span class="author-role">贡献者</span><img class="author-avatar" src="./assets/chunli.jpg" alt=""><span class="author-name">春离安然～</span></button>
  </div></aside>`;
  overlays.appendChild(layer);
  layer.querySelector('.drawer-scrim').addEventListener('click', closeDrawer);
  $$('[data-drawer]', layer).forEach(btn => btn.addEventListener('click', () => {
    const target = btn.dataset.drawer;
    if (target === 'profile') { closeDrawer(); window.open('https://surinchi.github.io', '_blank', 'noopener'); return; }
    if (target === 'ack') return;
    if (target === 'new') { closeDrawer(); location.href = '../?force=new' + (location.hash || '#/practice'); return; }
    if (['practice', 'knowledge', 'terms'].includes(currentRoute.name)) returnHash = currentHash();
    navigate(target);
  }));
}

function openSheet(html, after) {
  closeSheet();
  const layer = document.createElement('div');
  layer.className = 'sheet-layer';
  layer.id = 'sheet-layer';
  layer.innerHTML = `<div class="sheet-scrim"></div><section class="sheet" role="dialog" aria-modal="true">${html}</section>`;
  overlays.appendChild(layer);
  layer.querySelector('.sheet-scrim').addEventListener('click', closeSheet);
  if (after) after(layer);
}

// ---------- OOBE ----------

function renderOobe() {
  if (oobeStep === 0) {
    return `<div class="screen"><div class="oobe">
      <h1>欢迎使用军理刷题</h1>
      <p class="lead">开始前，请先阅读并同意《用户协议》。</p>
      <div class="agree-section">${AGREEMENT_SECTIONS.map(([h, b]) => `<h2>${esc(h)}</h2><p>${esc(b)}</p>`).join('')}</div>
      <button class="next-fab" id="oobe-next" aria-label="下一步">${ic('chevron')}</button>
    </div></div>`;
  }
  return `<div class="screen"><div class="oobe welcome">
    <h1>准备好开始了吗？</h1>
    <p class="lead">${questions.length} 道单选题、${knowledge.length} 条知识点和 ${terms.length} 个名词解释，随时刷题、随时复习。<br><br>所有学习记录只保存在你的浏览器里。</p>
    <div class="stats">点击右下角按钮，即表示你已阅读并同意《用户协议》。</div>
    <button class="next-fab" id="oobe-finish" aria-label="开始使用">${ic('chevron')}</button>
  </div></div>`;
}

function bindOobe() {
  $('#oobe-next')?.addEventListener('click', () => { oobeStep = 1; renderApp(false); });
  $('#oobe-finish')?.addEventListener('click', () => {
    state.onboarded = true;
    saveState();
    try { localStorage.setItem(ANNOUNCEMENT_SEEN_KEY, APP_VERSION); } catch (_) {}
    history.replaceState(null, '', '#/practice');
    renderApp(false);
    setTimeout(() => maybeShowBankNotice(), 100);
  });
}

// ---------- root pages ----------

function modeSaveCount(mode) { return state.quizSaves.filter(s => s.mode === mode).length; }

function renderPracticeScreen() {
  const rows = MODE_ORDER.map(mode => {
    const m = MODES[mode];
    return `<button class="row clickable has-icon" data-mode="${mode}">
      <span class="row-icon">${ic(m.icon)}</span>
      <span class="row-main"><span class="row-title">${m.title}</span></span>
      <span class="row-value">${modeSaveCount(mode)}</span><span class="chevron">${ic('chevron')}</span>
    </button>`;
  }).join('');
  return screenWrap(`${topbarRoot()}<h1 class="large-title">刷题</h1>
    <div class="content"><div class="section-header">练习模式</div><div class="card mode-card">${rows}</div></div>${tabbar('practice')}`, 'with-tab');
}

function renderKnowledgeListScreen() {
  const saves = sortSaves(state.knowledgeSaves);
  return screenWrap(`${topbarRoot()}<h1 class="large-title">速记</h1>
    <div class="content">
      <button class="btn primary" id="new-knowledge">新速记</button>
      ${saves.length ? `<div class="section-header">存档</div><div class="card">${saves.map(s => saveRowHtml('knowledge', s)).join('')}</div>` : emptyState('还没有速记存档', '点击上方按钮开始记忆知识点。')}
    </div>${tabbar('knowledge')}`, 'with-tab');
}

function renderTermsListScreen() {
  const saves = sortSaves(state.termSaves);
  return screenWrap(`${topbarRoot()}<h1 class="large-title">名词</h1>
    <div class="content">
      <button class="btn primary" id="new-term">新名词</button>
      ${saves.length ? `<div class="section-header">存档</div><div class="card">${saves.map(s => saveRowHtml('term', s)).join('')}</div>` : emptyState('还没有名词存档', '点击上方按钮开始看名词解释。')}
    </div>${tabbar('terms')}`, 'with-tab');
}

function bindRootShell() {
  $$('[data-open="search"]').forEach(b => b.addEventListener('click', () => {
    if (['practice', 'knowledge', 'terms'].includes(currentRoute.name)) returnHash = currentHash();
    navigate('#/search');
  }));
  $$('[data-open="drawer"]').forEach(b => b.addEventListener('click', openDrawer));
  $$('.tab-item').forEach(b => b.addEventListener('click', () => navigate(b.dataset.tab)));
}

function bindPractice() {
  bindRootShell();
  $$('[data-mode]').forEach(btn => btn.addEventListener('click', () => navigate(`#/mode/${btn.dataset.mode}`)));
}

function bindKnowledgeList() {
  bindRootShell();
  $('#new-knowledge')?.addEventListener('click', startNewKnowledgeSave);
  bindSaveRows('knowledge');
}

function bindTermsList() {
  bindRootShell();
  $('#new-term')?.addEventListener('click', startNewTermSave);
  bindSaveRows('term');
}

// ---------- save cards / management ----------

function quizAnsweredCount(save) {
  if (save.mode === 'exam') return Object.values(save.answers || {}).filter(a => a && a.length).length;
  return (save.submittedIds || []).filter(id => qById.has(Number(id))).length;
}
function quizCorrectCount(save) {
  let count = 0;
  for (const id of save.questionIds || []) {
    const q = qById.get(Number(id));
    if (!q) continue;
    const chosen = save.answers?.[id];
    if (!chosen || !chosen.length) continue;
    const counted = save.mode === 'exam' ? true : (save.submittedIds || []).some(x => Number(x) === q.id);
    if (counted && sameSet(chosen, q.answers)) count++;
  }
  return count;
}
function knowledgeMasteredCount(save) { return (save.masteredIds || []).filter(id => kById.has(Number(id))).length; }
function termSeenCount(save) { return (save.seenIds || []).filter(id => tById.has(Number(id))).length; }
function isSaveComplete(kind, save) {
  if (kind === 'quiz') return !!save.completed;
  if (kind === 'knowledge') return !save.currentId;
  return termSeenCount(save) >= terms.length && terms.length > 0;
}
function saveMeta(kind, save) {
  const st = state.settings;
  const parts = [];
  if (kind === 'quiz') {
    const total = (save.questionIds || []).length;
    const answered = quizAnsweredCount(save);
    const showAcc = st.saveCardShowAccuracy && total > 0 && (save.completed || (save.mode !== 'exam' && answered > 0));
    if (showAcc) parts.push(`${answered ? Math.round(quizCorrectCount(save) * 100 / answered) : 0}%`);
    if (st.saveCardShowTime) parts.push(formatDuration(save.timeSpentMs || 0));
    if (st.saveCardShowStatus) parts.push(save.completed ? '已完成' : '进行中');
  } else if (kind === 'knowledge') {
    if (st.saveCardShowTime) parts.push(formatDuration(save.timeSpentMs || 0));
    if (st.saveCardShowStatus) parts.push(isSaveComplete(kind, save) ? '已完成' : '进行中');
  } else {
    if (st.saveCardShowTime) parts.push(formatDuration(save.timeSpentMs || 0));
    if (st.saveCardShowStatus) parts.push(isSaveComplete(kind, save) ? '本轮已完成' : `第 ${(save.rounds || 0) + 1} 轮`);
  }
  return parts.join(' · ');
}
function saveFraction(kind, save) {
  if (kind === 'quiz') {
    const total = (save.questionIds || []).length;
    return total ? quizAnsweredCount(save) / total : 0;
  }
  if (kind === 'knowledge') return knowledge.length ? knowledgeMasteredCount(save) / knowledge.length : 0;
  return terms.length ? termSeenCount(save) / terms.length : 0;
}
function saveRowHtml(kind, save) {
  const meta = saveMeta(kind, save);
  const frac = clamp(saveFraction(kind, save), 0, 1);
  const st = state.settings;
  return `<div class="row clickable save-row" role="button" tabindex="0" data-save-kind="${kind}" data-save-id="${esc(save.id)}">
    <span class="row-main"><span class="row-title">${esc(displayName(save))}</span></span>
    ${meta ? `<span class="row-value">${esc(meta)}</span>` : ''}
    ${save.pinned ? '<span class="pin-label">置顶</span>' : ''}
    <button class="mini-btn" type="button" data-save-act="rename" aria-label="重命名">${ic('edit')}</button>
    <button class="mini-btn" type="button" data-save-act="more" aria-label="更多操作">${ic('more')}</button>
    <span class="chevron">${ic('chevron')}</span>
    ${st.saveCardShowProgress ? `<span class="save-progress"><i style="width:${Math.round(frac * 100)}%"></i></span>` : ''}
  </div>`;
}

function openSave(kind, id) {
  if (kind === 'quiz') openQuizSave(id);
  else if (kind === 'knowledge') navigate(`#/knowledge/run/${encodeParam(id)}`);
  else navigate(`#/terms/run/${encodeParam(id)}`);
}

function bindSaveRows(kind) {
  $$(`.save-row[data-save-kind="${kind}"]`).forEach(row => {
    const id = row.dataset.saveId;
    const save = findSave(kind, id);
    if (!save) return;
    row.addEventListener('click', e => {
      if (e.target.closest('.mini-btn')) return;
      if (Date.now() < suppressClickUntil) return;
      openSave(kind, id);
    });
    row.querySelector('[data-save-act="rename"]')?.addEventListener('click', async e => {
      e.stopPropagation();
      if (Date.now() < suppressClickUntil) return;
      await renameSave(kind, save);
    });
    row.querySelector('[data-save-act="more"]')?.addEventListener('click', async e => {
      e.stopPropagation();
      if (Date.now() < suppressClickUntil) return;
      await moreSave(kind, save);
    });
  });
}

async function renameSave(kind, save) {
  const v = await inputDialog({ title: '重命名存档', initial: save.name || '', placeholder: formatTime(save.createdAt), maxLength: 24, okLabel: '保存' });
  if (v === null) return;
  save.name = String(v).trim().slice(0, 24);
  save.updatedAt = Date.now();
  saveState();
  renderApp(true);
}

async function moreSave(kind, save) {
  const choice = await showDialog({
    title: displayName(save),
    actions: [
      { label: save.pinned ? '取消置顶' : '置顶', value: 'pin' },
      { label: '重命名', value: 'rename' },
      { label: '删除', value: 'delete', role: 'destructive' },
      { label: '取消', value: 'cancel', role: 'cancel' },
    ],
  });
  if (choice === 'pin') {
    save.pinned = !save.pinned;
    saveState();
    renderApp(true);
  } else if (choice === 'rename') {
    await renameSave(kind, save);
  } else if (choice === 'delete') {
    const ok = await showDialog({
      title: '删除存档',
      message: `确定删除「${displayName(save)}」吗？此操作无法撤销。`,
      actions: [{ label: '取消', value: 'cancel', role: 'cancel' }, { label: '删除', value: 'ok', role: 'destructive' }],
    });
    if (ok !== 'ok') return;
    if (activeTiming && activeTiming.kind === kind && activeTiming.id === save.id) stopTiming();
    state[saveKey(kind)] = state[saveKey(kind)].filter(s => s.id !== save.id);
    saveState();
    if (currentRoute.name === 'quiz' && currentRoute.params[0] === save.id) { navigate(parentHashFor(currentRoute)); return; }
    if (currentRoute.name === 'knowledgeRun' && kind === 'knowledge' && currentRoute.params[0] === save.id) { navigate('#/knowledge'); return; }
    if (currentRoute.name === 'termRun' && kind === 'term' && currentRoute.params[0] === save.id) { navigate('#/terms'); return; }
    renderApp(true);
  }
}

// ---------- mode saves ----------

function renderModeSavesScreen(mode) {
  const saves = sortSaves(state.quizSaves.filter(s => s.mode === mode));
  const title = MODE_LABEL[mode];
  const newLabel = mode === 'exam' ? '新考试' : '新练习';
  return screenWrap(`${topbarBack(title, '#/practice', MODES[mode].subtitle)}
    <div class="content">
      <button class="btn primary" id="new-quiz">${newLabel}</button>
      ${saves.length ? `<div class="section-header">存档</div><div class="card">${saves.map(s => saveRowHtml('quiz', s)).join('')}</div>` : emptyState('还没有存档', `点击上方按钮开始${title}。`)}
    </div>`);
}
function bindModeSaves(mode) {
  bindBackButtons();
  $('#new-quiz')?.addEventListener('click', () => startNewQuizSave(mode));
  bindSaveRows('quiz');
}

// ---------- quiz creation / lifecycle ----------

function startNewQuizSave(mode) {
  let pool;
  if (mode === 'sequential') pool = questions.slice();
  else if (mode === 'random') pool = shuffle(questions).slice(0, RANDOM_COUNT);
  else if (mode === 'wrong') {
    pool = shuffle(questions.filter(q => (state.questionRecords[q.id]?.wrongs || 0) > 0));
    if (!pool.length) { toast('错题本是空的，先去练习吧'); return; }
  } else if (mode === 'exam') pool = shuffle(questions).slice(0, EXAM_COUNT);
  else return;
  const now = Date.now();
  const save = {
    id: uid('q'), mode, createdAt: now, updatedAt: now, pinned: false, timeSpentMs: 0, name: '',
    questionIds: pool.map(q => q.id), answers: {}, submittedIds: [], index: 0,
    deadlineEpochMs: mode === 'exam' ? now + EXAM_DURATION_MS : null, completed: false, autoSubmitted: false,
  };
  state.quizSaves.push(save);
  saveState();
  navigate(`#/quiz/${encodeParam(save.id)}`);
}

function recordAttempt(id, correct) {
  const key = String(id);
  const r = state.questionRecords[key] || { attempts: 0, wrongs: 0, lastCorrect: false };
  r.attempts += 1;
  if (!correct) r.wrongs += 1;
  r.lastCorrect = !!correct;
  state.questionRecords[key] = r;
}

function openQuizSave(id) {
  const save = findSave('quiz', id);
  if (!save) return;
  if (save.completed) { navigate(`#/result/${encodeParam(id)}`); return; }
  if (save.mode === 'exam' && save.deadlineEpochMs && save.deadlineEpochMs <= Date.now()) { submitExamSave(save, true); return; }
  navigate(`#/quiz/${encodeParam(id)}`);
}

function finishPracticeSave(save) {
  if (!save || save.completed) return;
  save.completed = true;
  save.autoSubmitted = false;
  save.updatedAt = Date.now();
  if (activeTiming && activeTiming.kind === 'quiz' && activeTiming.id === save.id) stopTiming();
  if (quizRuntime) quizRuntime.autoUntil = 0;
  saveState();
  navigate(`#/result/${encodeParam(save.id)}`);
}

function submitExamSave(save, auto) {
  if (!save || save.completed) return;
  for (const [id, chosen] of Object.entries(save.answers || {})) {
    if (!chosen || !chosen.length) continue;
    const q = qById.get(Number(id));
    if (q) recordAttempt(q.id, sameSet(chosen, q.answers));
  }
  save.completed = true;
  save.autoSubmitted = !!auto;
  save.updatedAt = Date.now();
  if (activeTiming && activeTiming.kind === 'quiz' && activeTiming.id === save.id) stopTiming();
  if (quizRuntime) quizRuntime.finishing = true;
  saveState();
  navigate(`#/result/${encodeParam(save.id)}`);
}

function advanceAfterAuto(save) {
  if (!save || save.completed) return;
  if (save.index < save.questionIds.length - 1) {
    save.index += 1;
    save.updatedAt = Date.now();
    saveState();
    renderApp(true);
  } else {
    finishPracticeSave(save);
  }
}

function ensureQuizRuntime(save) {
  if (quizRuntime && quizRuntime.saveId === save.id) return;
  quizRuntime = { saveId: save.id, autoUntil: 0, finishing: false, timer: null };
  quizRuntime.timer = addInterval(quizTick, 200);
}

function quizTick() {
  if (!quizRuntime) return;
  const save = findSave('quiz', quizRuntime.saveId);
  if (!save || save.completed) return;
  const now = Date.now();
  if (save.mode === 'exam') {
    const remain = Math.max(0, (save.deadlineEpochMs || 0) - now);
    const el = document.getElementById('exam-timer');
    if (el) el.textContent = formatClock(remain);
    if (remain <= 0) {
      if (!quizRuntime.finishing) { quizRuntime.finishing = true; submitExamSave(save, true); }
      return;
    }
  }
  if (quizRuntime.autoUntil) {
    const rem = quizRuntime.autoUntil - now;
    if (rem <= 0) {
      quizRuntime.autoUntil = 0;
      advanceAfterAuto(save);
    } else {
      const el = document.getElementById('auto-countdown');
      if (el) el.textContent = `${Math.ceil(rem / 1000)} 秒后自动下一题`;
    }
  }
}

function autoCountdownText() {
  if (!quizRuntime || !quizRuntime.autoUntil) return '';
  return `${Math.max(1, Math.ceil((quizRuntime.autoUntil - Date.now()) / 1000))} 秒后自动下一题`;
}

// ---------- quiz screen ----------

function renderQuizScreen(id) {
  const save = findSave('quiz', id);
  if (!save) { setTimeout(() => navigate('#/practice'), 0); return screenWrap(''); }
  if (save.completed) { setTimeout(() => navigate(`#/result/${encodeParam(id)}`), 0); return screenWrap(''); }
  if (save.mode === 'exam' && save.deadlineEpochMs && save.deadlineEpochMs <= Date.now()) {
    setTimeout(() => submitExamSave(save, true), 0);
    return screenWrap('');
  }
  ensureQuizRuntime(save);
  startTiming('quiz', save);
  const total = save.questionIds.length;
  save.index = clamp(Number(save.index) || 0, 0, Math.max(0, total - 1));
  const idx = save.index;
  const q = qById.get(Number(save.questionIds[idx]));
  if (!q) { setTimeout(() => navigate(parentHashFor(currentRoute)), 0); return screenWrap(''); }
  const chosen = Array.isArray(save.answers?.[q.id]) ? save.answers[q.id] : [];
  const selected = chosen.length > 0;
  const submitted = save.mode !== 'exam' && (save.submittedIds || []).some(x => Number(x) === q.id);
  const correct = submitted && sameSet(chosen, q.answers);
  const parent = `#/mode/${save.mode}`;
  const isExam = save.mode === 'exam';
  const remain = isExam ? Math.max(0, (save.deadlineEpochMs || 0) - Date.now()) : 0;
  const subtitle = `第 ${idx + 1} 题 / 共 ${total} 题${isExam ? ` · 剩余 <span id="exam-timer">${formatClock(remain)}</span>` : ''}`;
  const progress = total ? Math.round(((idx + 1) / total) * 100) : 0;

  const optionsHtml = q.options.map((text, i) => {
    let cls = '';
    let mark = '';
    if (isExam) {
      if (chosen.includes(i)) cls = 'selected';
    } else if (submitted) {
      if (q.answers.includes(i)) cls = 'correct';
      else if (chosen.includes(i)) cls = 'wrong';
      else cls = 'dim';
    } else if (chosen.includes(i)) cls = 'selected';
    if (!isExam && submitted) {
      if (cls === 'correct') mark = `<span class="o-mark">${ic('checkCircle')}</span>`;
      else if (cls === 'wrong') mark = `<span class="o-mark">${ic('xCircle')}</span>`;
    }
    const disabledAttr = (!isExam && submitted) ? 'disabled' : '';
    return `<button class="option ${cls}" data-opt="${i}" ${disabledAttr}>
      <span class="letter">${String.fromCharCode(65 + i)}</span><span class="o-text">${esc(text)}</span>${mark}
    </button>`;
  }).join('');

  let feedback = '';
  if (!isExam && submitted) {
    const countdown = (correct && quizRuntime?.autoUntil) ? ` · <span id="auto-countdown">${autoCountdownText()}</span>` : '';
    feedback = `<div class="feedback-card">
      <div class="feedback-title ${correct ? 'ok' : 'bad'}">${ic(correct ? 'checkCircle' : 'xCircle')}<span>${correct ? '回答正确' : '回答错误'}</span></div>
      <div class="feedback-sub">正确答案：${lettersOf(q.answers)}${countdown}</div>
    </div>`;
  }

  let footer;
  if (isExam) {
    footer = `<button class="btn glass compact" id="prev-btn" ${idx === 0 ? 'disabled' : ''}>上一题</button>
      <button class="btn glass compact" id="next-btn" ${idx === total - 1 ? 'disabled' : ''}>下一题</button>
      <button class="btn primary compact" id="submit-exam">交卷</button>`;
  } else if (submitted) {
    footer = `<button class="btn glass compact" id="prev-btn" ${idx === 0 ? 'disabled' : ''}>上一题</button>
      <button class="btn primary compact" id="next-btn">${idx === total - 1 ? '查看结果' : '下一题'}</button>`;
  } else {
    const instant = !!state.settings.instantSubmit;
    footer = `<button class="btn glass compact" id="prev-btn" ${idx === 0 ? 'disabled' : ''}>上一题</button>
      <button class="btn glass compact" id="next-btn" ${idx === total - 1 ? 'disabled' : ''}>下一题</button>
      ${instant ? '' : `<button class="btn primary compact" id="submit-btn" ${selected ? '' : 'disabled'}>提交</button>`}`;
  }

  return screenWrap(`${topbarBack(MODE_LABEL[save.mode] || '练习', parent, subtitle, `<button class="top-right-text" id="open-panel">题目</button>`)}
    <div class="quiz-top-progress"><div class="hero-progress"><i style="width:${progress}%"></i></div></div>
    <div class="content quiz-content">
      <div class="quiz-question">${esc(q.stem)}</div>
      <div class="options">${optionsHtml}</div>
      ${feedback}
      ${isExam ? '<p class="form-note">考试进行中不显示对错；交卷后统一记录。</p>' : (!submitted && state.settings.instantSubmit ? '<p class="form-note">已开启「取消二次确认」，选中答案即提交。</p>' : '')}
    </div>
    <div class="quiz-footer">${footer}</div>`, 'quiz-screen');
}

function currentQuizSave() {
  if (currentRoute.name !== 'quiz') return null;
  return findSave('quiz', currentRoute.params[0]);
}
function currentQuizQuestion(save) {
  return qById.get(Number(save.questionIds[save.index])) || null;
}

function chooseOption(opt) {
  const save = currentQuizSave(); const q = currentQuizQuestion(save);
  if (!save || !q) return;
  const submitted = save.mode !== 'exam' && (save.submittedIds || []).some(x => Number(x) === q.id);
  if (submitted) return;
  save.answers = save.answers || {};
  save.answers[q.id] = [opt];
  save.updatedAt = Date.now();
  if (save.mode !== 'exam' && state.settings.instantSubmit) { submitCurrentAnswer(); return; }
  saveState();
  renderApp(true);
}

function submitCurrentAnswer() {
  const save = currentQuizSave(); const q = currentQuizQuestion(save);
  if (!save || !q || save.mode === 'exam') return;
  if ((save.submittedIds || []).some(x => Number(x) === q.id)) return;
  const chosen = save.answers?.[q.id];
  if (!chosen || !chosen.length) return;
  const correct = sameSet(chosen, q.answers);
  if (!Array.isArray(save.submittedIds)) save.submittedIds = [];
  save.submittedIds.push(q.id);
  recordAttempt(q.id, correct);
  save.updatedAt = Date.now();
  if (quizRuntime) quizRuntime.autoUntil = (correct && state.settings.autoAdvanceEnabled) ? Date.now() + Math.max(0, state.settings.autoAdvanceSeconds) * 1000 : 0;
  saveState();
  renderApp(true);
}

function goPrevQuestion() {
  const save = currentQuizSave(); if (!save) return;
  if (save.index > 0) { save.index -= 1; if (quizRuntime) quizRuntime.autoUntil = 0; save.updatedAt = Date.now(); saveState(); renderApp(true); }
}

function goNextQuestion() {
  const save = currentQuizSave(); if (!save) return;
  const total = save.questionIds.length;
  if (save.mode === 'exam') {
    if (save.index < total - 1) { save.index += 1; save.updatedAt = Date.now(); saveState(); renderApp(true); }
    return;
  }
  const q = currentQuizQuestion(save);
  const submitted = q && (save.submittedIds || []).some(x => Number(x) === q.id);
  if (submitted) {
    if (quizRuntime) quizRuntime.autoUntil = 0;
    if (save.index < total - 1) { save.index += 1; save.updatedAt = Date.now(); saveState(); renderApp(true); }
    else finishPracticeSave(save);
  } else if (save.index < total - 1) {
    save.index += 1; save.updatedAt = Date.now(); saveState(); renderApp(true);
  }
}

async function askSubmitExam() {
  const save = currentQuizSave(); if (!save || save.mode !== 'exam') return;
  const answered = quizAnsweredCount(save); const total = save.questionIds.length;
  const unanswered = Math.max(0, total - answered);
  const ok = await showDialog({
    title: '确认交卷',
    message: unanswered > 0 ? `还有 ${unanswered} 题未作答，交卷后不能修改。确定交卷吗？` : '交卷后不能修改，确定交卷吗？',
    actions: [{ label: '取消', value: 'cancel', role: 'cancel' }, { label: '交卷', value: 'ok', role: 'primary' }],
  });
  if (ok === 'ok') submitExamSave(save, false);
}

function openQuestionPanel() {
  const save = currentQuizSave(); if (!save) return;
  const isExam = save.mode === 'exam';
  const submittedSet = new Set((save.submittedIds || []).map(Number));
  const cells = save.questionIds.map((qid, i) => {
    const q = qById.get(Number(qid)); if (!q) return '';
    const chosen = Array.isArray(save.answers?.[q.id]) ? save.answers[q.id] : [];
    const selected = chosen.length > 0;
    const submitted = !isExam && submittedSet.has(q.id);
    const correct = submitted && sameSet(chosen, q.answers);
    let cls = ''; let label;
    if (isExam) { cls = selected ? 'selected' : ''; label = selected ? '已选' : '未答'; }
    else if (submitted) { cls = correct ? 'correct' : 'wrong'; label = correct ? '对' : '错'; }
    else { label = '未做'; }
    if (i === save.index) cls += ' current';
    return `<button class="qcell ${cls}" data-idx="${i}"><span class="qnum">${i + 1}</span><span class="qstate">${label}</span></button>`;
  }).join('');
  const html = `<div class="sheet-grabber"></div>
    <div class="sheet-head"><h2>题目面板</h2><button class="sheet-close" type="button">关闭</button></div>
    <div class="sheet-legend">${isExam ? '灰未答 · 蓝底已选 · 金圈当前' : '绿对 · 红错 · 灰未做 · 金圈当前'}</div>
    <div class="question-grid">${cells}</div>`;
  openSheet(html, layer => {
    layer.querySelector('.sheet-close').addEventListener('click', closeSheet);
    $$('.qcell', layer).forEach(cell => cell.addEventListener('click', () => {
      save.index = Number(cell.dataset.idx);
      if (quizRuntime) quizRuntime.autoUntil = 0;
      save.updatedAt = Date.now();
      saveState();
      closeSheet();
      renderApp(true);
    }));
    const cur = layer.querySelector('.qcell.current');
    if (cur) setTimeout(() => cur.scrollIntoView({ block: 'center' }), 60);
  });
}

function bindQuiz() {
  bindBackButtons();
  $$('.option').forEach(btn => btn.addEventListener('click', () => chooseOption(Number(btn.dataset.opt))));
  $('#open-panel')?.addEventListener('click', openQuestionPanel);
  $('#prev-btn')?.addEventListener('click', goPrevQuestion);
  $('#next-btn')?.addEventListener('click', goNextQuestion);
  $('#submit-btn')?.addEventListener('click', submitCurrentAnswer);
  $('#submit-exam')?.addEventListener('click', askSubmitExam);
}

// ---------- result ----------

function renderResultScreen(id) {
  const save = findSave('quiz', id);
  if (!save || !save.completed) { setTimeout(() => navigate('#/practice'), 0); return screenWrap(''); }
  reviewSaveId = null;
  const total = save.questionIds.length;
  const correct = quizCorrectCount(save);
  const answered = quizAnsweredCount(save);
  const wrong = Math.max(0, answered - correct);
  const unanswered = Math.max(0, total - answered);
  const pct = total ? Math.round(correct * 100 / total) : 0;
  const isExam = save.mode === 'exam';
  const parent = `#/mode/${save.mode}`;
  const msg = pct >= 90 ? '非常优秀' : pct >= 75 ? '表现不错' : pct >= 60 ? '继续加油' : '还需复习';
  const detail = isExam
    ? (save.autoSubmitted ? '考试时间到，已自动交卷。' : '模拟考试已完成。')
    : '练习已完成。';
  return screenWrap(`${topbarBack(isExam ? '考试结果' : '练习结果', parent)}
    <div class="content narrow">
      <div class="result-hero">
        <div class="result-ring" style="--p:${pct}"><div class="result-center"><div class="result-correct">${correct}</div><div class="result-total">/ ${total} 题</div></div></div>
        <div class="result-msg">${msg}</div>
        <div class="result-detail">正确率 ${pct}% · ${detail}</div>
      </div>
      <div class="card">
        <div class="row"><span class="row-main"><span class="row-title">答对</span></span><span class="row-value">${correct} 题</span></div>
        <div class="row"><span class="row-main"><span class="row-title">答错</span></span><span class="row-value">${wrong} 题</span></div>
        <div class="row"><span class="row-main"><span class="row-title">未答</span></span><span class="row-value">${unanswered} 题</span></div>
      </div>
      <button class="btn glass primary-text" id="review-btn" type="button">查看题目与答案</button>
      <button class="btn primary" id="retry-btn">再来一次</button>
      <button class="btn glass" id="back-saves-btn">返回存档</button>
    </div>`);
}
function bindResult() {
  bindBackButtons();
  const save = currentRoute.name === 'result' ? findSave('quiz', currentRoute.params[0]) : null;
  $('#review-btn')?.addEventListener('click', () => { if (save) navigate(`#/review/${encodeParam(save.id)}`); });
  $('#retry-btn')?.addEventListener('click', () => { if (save) startNewQuizSave(save.mode); });
  $('#back-saves-btn')?.addEventListener('click', () => { if (save) navigate(`#/mode/${save.mode}`); else navigate('#/practice'); });
}

// ---------- read-only review ----------

function renderReviewScreen(id) {
  const save = findSave('quiz', id);
  if (!save || !save.completed) { setTimeout(() => navigate('#/practice'), 0); return screenWrap(''); }
  const list = save.questionIds.map(qid => qById.get(Number(qid))).filter(Boolean);
  if (!list.length) { setTimeout(() => navigate(`#/result/${encodeParam(id)}`), 0); return screenWrap(''); }
  if (reviewSaveId !== id) {
    reviewSaveId = id;
    reviewIndex = clamp(Number(save.index) || 0, 0, list.length - 1);
  }
  reviewIndex = clamp(reviewIndex, 0, list.length - 1);
  const q = list[reviewIndex];
  const isExam = save.mode === 'exam';
  const selected = Array.isArray(save.answers?.[q.id]) ? save.answers[q.id] : [];
  const submitted = new Set((save.submittedIds || []).map(Number));
  const counted = selected.length > 0 && (isExam || submitted.has(q.id));
  const correct = counted && sameSet(selected, q.answers);
  const options = q.options.map((text, i) => {
    const isAnswer = q.answers.includes(i);
    const isChosen = counted && selected.includes(i);
    const wrong = isChosen && !isAnswer;
    const cls = isAnswer ? 'correct' : wrong ? 'wrong' : (counted ? 'dim' : '');
    const mark = isAnswer ? `<span class="o-mark">${ic('checkCircle')}</span>` : wrong ? `<span class="o-mark">${ic('xCircle')}</span>` : '';
    return `<div class="option readonly ${cls}"><span class="letter">${String.fromCharCode(65 + i)}</span><span class="o-text">${esc(text)}</span>${mark}</div>`;
  }).join('');
  const status = !counted ? '未作答' : correct ? '回答正确' : '回答错误';
  const statusClass = !counted ? 'neutral' : correct ? 'ok' : 'bad';
  const progress = Math.round((reviewIndex + 1) / list.length * 100);
  return screenWrap(`${topbarBack(isExam ? '考试回顾' : '题目回顾', `#/result/${encodeParam(save.id)}`, `第 ${reviewIndex + 1} 题 / 共 ${list.length} 题 · 只读`, `<button class="top-right-text" id="review-open-panel" type="button">题目</button>`)}
    <div class="quiz-top-progress"><div class="hero-progress"><i style="width:${progress}%"></i></div></div>
    <div class="content quiz-content review-content">
      <p class="form-note">交卷后的只读回顾，不能修改答案。</p>
      <div class="quiz-question">${esc(q.stem)}</div>
      <div class="options">${options}</div>
      <div class="feedback-card">
        <div class="feedback-title ${statusClass}">${ic(counted ? (correct ? 'checkCircle' : 'xCircle') : 'info')}<span>${status}</span></div>
        <div class="feedback-sub">正确答案：${lettersOf(q.answers)}<br>你的答案：${counted ? lettersOf(selected) : '未作答'}</div>
      </div>
    </div>
    <div class="quiz-footer">
      <button class="btn glass compact" id="review-prev" type="button" ${reviewIndex === 0 ? 'disabled' : ''}>上一题</button>
      <button class="btn primary compact" id="review-next" type="button" ${reviewIndex === list.length - 1 ? 'disabled' : ''}>下一题</button>
    </div>`, 'quiz-screen');
}

function bindReview() {
  bindBackButtons();
  const save = findSave('quiz', currentRoute.params[0]);
  if (!save) return;
  const list = save.questionIds.map(qid => qById.get(Number(qid))).filter(Boolean);
  $('#review-prev')?.addEventListener('click', () => { if (reviewIndex > 0) { reviewIndex -= 1; renderApp(true); } });
  $('#review-next')?.addEventListener('click', () => { if (reviewIndex < list.length - 1) { reviewIndex += 1; renderApp(true); } });
  $('#review-open-panel')?.addEventListener('click', () => openReviewPanel(save, list));
}

function openReviewPanel(save, list) {
  const isExam = save.mode === 'exam';
  const submitted = new Set((save.submittedIds || []).map(Number));
  const cells = list.map((q, i) => {
    const chosen = Array.isArray(save.answers?.[q.id]) ? save.answers[q.id] : [];
    const counted = chosen.length > 0 && (isExam || submitted.has(q.id));
    const correct = counted && sameSet(chosen, q.answers);
    let cls = ''; let label;
    if (correct) { cls = 'correct'; label = '对'; }
    else if (counted) { cls = 'wrong'; label = '错'; }
    else { label = '未答'; }
    if (i === reviewIndex) cls += ' current';
    return `<button class="qcell ${cls}" data-idx="${i}" type="button"><span class="qnum">${i + 1}</span><span class="qstate">${label}</span></button>`;
  }).join('');
  const html = `<div class="sheet-grabber"></div>
    <div class="sheet-head"><h2>题目面板</h2><button class="sheet-close" type="button">关闭</button></div>
    <div class="sheet-legend">绿对 · 红错 · 灰未答 · 金圈当前（只读）</div>
    <div class="question-grid">${cells}</div>`;
  openSheet(html, layer => {
    layer.querySelector('.sheet-close').addEventListener('click', closeSheet);
    $$('.qcell', layer).forEach(cell => cell.addEventListener('click', () => {
      reviewIndex = Number(cell.dataset.idx);
      closeSheet();
      renderApp(true);
    }));
    const cur = layer.querySelector('.qcell.current');
    if (cur) setTimeout(() => cur.scrollIntoView({ block: 'center' }), 60);
  });
}

// ---------- knowledge run ----------

function startNewKnowledgeSave() {
  if (!knowledge.length) { toast('暂无知识点'); return; }
  const now = Date.now();
  const save = { id: uid('k'), createdAt: now, updatedAt: now, pinned: false, timeSpentMs: 0, name: '', masteredIds: [], currentId: knowledge[0].id };
  state.knowledgeSaves.push(save);
  saveState();
  navigate(`#/knowledge/run/${encodeParam(save.id)}`);
}

function knowledgeSaveCompleted(save) { return !save.currentId || knowledgeMasteredCount(save) >= knowledge.length; }
function nextKnowledgeId(save, skipCurrent = false) {
  const mastered = new Set((save.masteredIds || []).map(Number));
  const start = Math.max(0, knowledge.findIndex(p => p.id === Number(save.currentId)));
  const skip = skipCurrent ? 1 : 0;
  for (let offset = skip; offset < knowledge.length; offset++) {
    const p = knowledge[(start + offset) % knowledge.length];
    if (!mastered.has(p.id)) return p.id;
  }
  return null;
}

function renderKnowledgeRunScreen(id) {
  const save = findSave('knowledge', id);
  if (!save) { setTimeout(() => navigate('#/knowledge'), 0); return screenWrap(''); }
  startTiming('knowledge', save);
  if (!save.currentId) {
    const next = nextKnowledgeId(save, false);
    if (next != null) save.currentId = next;
  }
  const mastered = knowledgeMasteredCount(save);
  const total = knowledge.length;
  const point = save.currentId ? kById.get(Number(save.currentId)) : null;
  const prog = total ? Math.round(mastered * 100 / total) : 0;
  const body = point ? `
    <div class="section-footer" style="color:var(--primary);margin:0 4px">${esc(point.chapter)} · 第 ${point.index} 条</div>
    <div class="card"><div style="padding:18px;font-size:17px;line-height:1.75;white-space:pre-wrap">${esc(point.content)}</div></div>
    <button class="btn primary" id="know-master">已记住</button>
    <button class="btn glass" id="know-skip">跳过</button>`
    : emptyState('全部记住了', `已记 ${total} 条。`, '<button class="btn primary" id="know-back">返回列表</button>');
  return screenWrap(`${topbarBack('知识点速记', '#/knowledge', `已记 ${mastered} / ${total} 条`)}
    <div class="content narrow">
      <div class="hero-progress"><i style="width:${prog}%"></i></div>
      ${body}
    </div>`);
}

function bindKnowledgeRun() {
  bindBackButtons();
  $('#know-back')?.addEventListener('click', () => navigate('#/knowledge'));
  $('#know-master')?.addEventListener('click', () => {
    const save = currentSaveForRun('knowledge'); if (!save) return;
    if (!Array.isArray(save.masteredIds)) save.masteredIds = [];
    if (!save.masteredIds.includes(Number(save.currentId))) save.masteredIds.push(Number(save.currentId));
    save.currentId = nextKnowledgeId(save, true);
    save.updatedAt = Date.now();
    saveState();
    renderApp(true);
  });
  $('#know-skip')?.addEventListener('click', () => {
    const save = currentSaveForRun('knowledge'); if (!save) return;
    const next = nextKnowledgeId(save, true);
    if (next != null) { save.currentId = next; save.updatedAt = Date.now(); saveState(); renderApp(true); }
  });
}

function currentSaveForRun(kind) {
  const name = kind === 'knowledge' ? 'knowledgeRun' : 'termRun';
  if (currentRoute.name !== name) return null;
  return findSave(kind, currentRoute.params[0]);
}

// ---------- term run ----------

function startNewTermSave() {
  if (!terms.length) { toast('暂无名词解释'); return; }
  const picked = terms[Math.floor(Math.random() * terms.length)].id;
  const now = Date.now();
  const save = { id: uid('t'), createdAt: now, updatedAt: now, pinned: false, timeSpentMs: 0, name: '', seenIds: [picked], currentId: picked, rounds: 0 };
  state.termSaves.push(save);
  saveState();
  navigate(`#/terms/run/${encodeParam(save.id)}`);
}

function termRoundComplete(save) { return termSeenCount(save) >= terms.length; }

function renderTermRunScreen(id) {
  const save = findSave('term', id);
  if (!save) { setTimeout(() => navigate('#/terms'), 0); return screenWrap(''); }
  startTiming('term', save);
  if (!save.currentId) {
    const picked = terms[Math.floor(Math.random() * terms.length)]?.id ?? null;
    save.currentId = picked;
    save.seenIds = picked != null ? [picked] : [];
    if (!picked) save.currentId = null;
  }
  if (!Array.isArray(save.seenIds)) save.seenIds = [];
  if (save.currentId && !save.seenIds.includes(Number(save.currentId))) save.seenIds.push(Number(save.currentId));
  const total = terms.length;
  const seen = termSeenCount(save);
  const complete = termRoundComplete(save);
  const term = save.currentId ? tById.get(Number(save.currentId)) : null;
  const revealed = save.currentId != null && revealedTermId === save.currentId;
  const prog = total ? Math.round(seen * 100 / total) : 0;
  let cardBody;
  if (!term) {
    cardBody = emptyState(total === 0 ? '暂无名词解释' : '正在准备下一轮…');
  } else {
    cardBody = `<div class="card"><div style="padding:18px">
      <div class="section-footer" style="color:var(--primary);margin:0">名词</div>
      <div style="font-size:26px;font-weight:700;margin-top:8px;line-height:1.35">${esc(term.term)}</div>
      ${!revealed ? `<button class="btn primary" id="term-reveal" style="margin-top:18px">显示解释</button>` : `
        <div class="section-footer" style="color:var(--primary);margin:20px 0 0">解释</div>
        <div style="font-size:17px;line-height:1.75;margin-top:8px;white-space:pre-wrap">${esc(term.definition)}</div>
        ${complete ? `<div style="margin-top:20px;color:var(--primary);font-size:16px">本轮已看完</div>
          <button class="btn primary" id="term-new-round" style="margin-top:16px">开始新一轮</button>` :
          `<button class="btn primary" id="term-next" style="margin-top:20px">下一个</button>`}
      `}
    </div></div>`;
  }
  return screenWrap(`${topbarBack('名词解释', '#/terms', complete ? `第 ${(save.rounds || 0) + 1} 轮 · 本轮已完成` : `第 ${(save.rounds || 0) + 1} 轮 · 本轮已看 ${seen} / ${total}`)}
    <div class="content narrow">
      <div class="hero-progress"><i style="width:${prog}%"></i></div>
      ${cardBody}
    </div>`);
}

function bindTermRun() {
  bindBackButtons();
  $('#term-reveal')?.addEventListener('click', () => {
    const save = currentSaveForRun('term'); if (!save) return;
    revealedTermId = save.currentId;
    renderApp(true);
  });
  $('#term-next')?.addEventListener('click', () => {
    const save = currentSaveForRun('term'); if (!save || termRoundComplete(save)) return;
    const unseen = terms.filter(t => !(save.seenIds || []).map(Number).includes(t.id));
    if (!unseen.length) return;
    const picked = unseen[Math.floor(Math.random() * unseen.length)].id;
    save.seenIds.push(picked);
    save.currentId = picked;
    save.updatedAt = Date.now();
    saveState();
    renderApp(true);
  });
  $('#term-new-round')?.addEventListener('click', () => {
    const save = currentSaveForRun('term'); if (!save || !termRoundComplete(save)) return;
    const picked = terms[Math.floor(Math.random() * terms.length)].id;
    save.rounds = (save.rounds || 0) + 1;
    save.seenIds = [picked];
    save.currentId = picked;
    save.updatedAt = Date.now();
    saveState();
    renderApp(true);
  });
}

// ---------- data export / import (format shared with Android) ----------

const BACKUP_APP = 'junli-quiz';
const BACKUP_VERSION = 1;
const BACKUP_QUIZ_MODES = ['sequential', 'random', 'wrong', 'exam'];

function isPlainObject(value) { return !!value && typeof value === 'object' && !Array.isArray(value); }
function backupStamp() {
  const d = new Date();
  return `${d.getFullYear()}${pad2Backup(d.getMonth() + 1)}${pad2Backup(d.getDate())}-${pad2Backup(d.getHours())}${pad2Backup(d.getMinutes())}${pad2Backup(d.getSeconds())}`;
}
function pad2Backup(n) { return String(n).padStart(2, '0'); }
function normalizeImportedName(name) { return String(name || '').trim().slice(0, 24); }
function readBackupNonNegInt(value, field) {
  if (typeof value !== 'number' || !Number.isFinite(value) || value < 0 || Math.floor(value) !== value) throw new Error(`${field}不是有效的非负整数。`);
  return value;
}
function readBackupPositive(value, field) {
  if (typeof value !== 'number' || !Number.isFinite(value) || value <= 0) throw new Error(`${field}无效。`);
  return Math.floor(value);
}
function readBackupBool(value, def) { return typeof value === 'boolean' ? value : def; }
function readBackupIntList(value, field) {
  if (value == null) return [];
  if (!Array.isArray(value)) throw new Error(`${field}不是数组。`);
  return value.map(v => readBackupNonNegInt(v, field));
}

function makeBackupObject() {
  const s = state.settings || {};
  const settings = {};
  for (const key of ['autoAdvanceEnabled', 'autoAdvanceSeconds', 'saveCardShowAccuracy', 'saveCardShowTime', 'saveCardShowStatus', 'saveCardShowProgress', 'instantSubmit']) settings[key] = s[key];
  const quizSaves = state.quizSaves.map(save => {
    const obj = {
      id: save.id, mode: String(save.mode || '').toUpperCase(), createdAt: save.createdAt, updatedAt: save.updatedAt,
      pinned: !!save.pinned, timeSpentMillis: save.timeSpentMs || 0,
      questionIds: (save.questionIds || []).map(Number),
      answers: Object.fromEntries(Object.entries(save.answers || {}).map(([qid, chosen]) => [qid, [...new Set((chosen || []).map(Number))].sort((a, b) => a - b)])),
      submittedIds: [...new Set((save.submittedIds || []).map(Number))].sort((a, b) => a - b),
      index: save.index || 0, completed: !!save.completed, autoSubmitted: !!save.autoSubmitted, name: save.name || '',
    };
    if (save.deadlineEpochMs != null) obj.deadlineEpochMs = save.deadlineEpochMs;
    return obj;
  });
  const knowledgeSaves = state.knowledgeSaves.map(save => {
    const obj = {
      id: save.id, createdAt: save.createdAt, updatedAt: save.updatedAt, pinned: !!save.pinned,
      timeSpentMillis: save.timeSpentMs || 0, masteredIds: [...new Set((save.masteredIds || []).map(Number))].sort((a, b) => a - b),
      name: save.name || '',
    };
    if (save.currentId != null) obj.currentId = save.currentId;
    return obj;
  });
  const termSaves = state.termSaves.map(save => {
    const obj = {
      id: save.id, createdAt: save.createdAt, updatedAt: save.updatedAt, pinned: !!save.pinned,
      timeSpentMillis: save.timeSpentMs || 0, seenIds: [...new Set((save.seenIds || []).map(Number))].sort((a, b) => a - b),
      rounds: save.rounds || 0, name: save.name || '',
    };
    if (save.currentId != null) obj.currentId = save.currentId;
    return obj;
  });
  return {
    app: BACKUP_APP, formatVersion: BACKUP_VERSION, exportedAt: Date.now(), source: 'web',
    data: { settings, questionRecords: JSON.parse(JSON.stringify(state.questionRecords || {})), quizSaves, knowledgeSaves, termSaves },
  };
}

function exportBackupFile() {
  const blob = new Blob([JSON.stringify(makeBackupObject(), null, 2)], { type: 'application/json' });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = `junli-quiz-backup-${backupStamp()}.json`;
  document.body.appendChild(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1500);
}

function parseBackupQuestionRecords(value) {
  const result = {};
  if (value == null) return result;
  if (!isPlainObject(value)) throw new Error('备份中的 questionRecords 格式无效。');
  for (const [key, item] of Object.entries(value)) {
    const id = Number(key);
    if (!Number.isInteger(id) || id < 0) throw new Error(`备份中存在无效的题目记录 ID：${key}`);
    if (!isPlainObject(item)) throw new Error(`题目记录 ${key} 格式无效。`);
    const attempts = item.attempts == null ? 0 : readBackupNonNegInt(item.attempts, `题目记录 ${key} 的 attempts `);
    const wrongs = item.wrongs == null ? 0 : readBackupNonNegInt(item.wrongs, `题目记录 ${key} 的 wrongs `);
    if (item.lastCorrect != null && typeof item.lastCorrect !== 'boolean') throw new Error(`题目记录 ${key} 的 lastCorrect 无效。`);
    const lastCorrect = typeof item.lastCorrect === 'boolean' ? item.lastCorrect : null;
    if (attempts > 0 || wrongs > 0 || lastCorrect != null) result[id] = { attempts, wrongs, lastCorrect };
  }
  return result;
}

function parseBackupQuizSave(raw, index) {
  if (!isPlainObject(raw)) throw new Error(`刷题存档第 ${index + 1} 项格式无效。`);
  const id = String(raw.id ?? '').trim();
  if (!id) throw new Error(`刷题存档第 ${index + 1} 项缺少 ID。`);
  const mode = String(raw.mode ?? '').toLowerCase();
  if (!BACKUP_QUIZ_MODES.includes(mode)) throw new Error(`刷题存档 ${id} 的模式无效。`);
  const createdAt = readBackupPositive(raw.createdAt, `刷题存档 ${id} 的创建时间`);
  const updatedAt = raw.updatedAt == null ? createdAt : readBackupPositive(raw.updatedAt, `刷题存档 ${id} 的更新时间`);
  const questionIds = [...new Set(readBackupIntList(raw.questionIds, `刷题存档 ${id} 的题目列表`))];
  if (!questionIds.length) throw new Error(`刷题存档 ${id} 没有题目。`);
  const answers = {};
  if (raw.answers != null) {
    if (!isPlainObject(raw.answers)) throw new Error(`刷题存档 ${id} 的答案格式无效。`);
    for (const [key, value] of Object.entries(raw.answers)) {
      const qid = Number(key);
      if (!Number.isInteger(qid) || qid < 0) throw new Error(`刷题存档 ${id} 的答案题目 ID 无效：${key}`);
      const chosen = [...new Set(readBackupIntList(value, `刷题存档 ${id} 的答案 ${key}`))];
      if (chosen.length) answers[key] = chosen;
    }
  }
  const save = {
    id, mode, createdAt, updatedAt, pinned: readBackupBool(raw.pinned, false),
    timeSpentMs: raw.timeSpentMillis == null ? 0 : readBackupNonNegInt(raw.timeSpentMillis, `刷题存档 ${id} 的用时`),
    questionIds, answers, submittedIds: [...new Set(readBackupIntList(raw.submittedIds, `刷题存档 ${id} 的已提交题目`))],
    index: raw.index == null ? 0 : readBackupNonNegInt(raw.index, `刷题存档 ${id} 的当前题号`),
    deadlineEpochMs: raw.deadlineEpochMs == null ? undefined : readBackupPositive(raw.deadlineEpochMs, `刷题存档 ${id} 的考试截止时间`),
    completed: readBackupBool(raw.completed, false), autoSubmitted: readBackupBool(raw.autoSubmitted, false), name: typeof raw.name === 'string' ? raw.name : '',
  };
  return save;
}

function normalizeBackupObject(root) {
  if (!isPlainObject(root)) throw new Error('备份文件不是有效的 JSON 对象。');
  if (root.app !== BACKUP_APP) throw new Error('这不是军理刷题导出的备份文件。');
  if (!Number.isInteger(root.formatVersion) || root.formatVersion < 1 || root.formatVersion > BACKUP_VERSION) throw new Error('不支持的备份格式版本。');
  if (!isPlainObject(root.data)) throw new Error('备份文件缺少 data 字段。');
  const data = root.data;
  let settings = null;
  if (data.settings != null) {
    if (!isPlainObject(data.settings)) throw new Error('备份中的 settings 格式无效。');
    const raw = data.settings;
    const secondsRaw = raw.autoAdvanceSeconds == null ? 0.7 : raw.autoAdvanceSeconds;
    if (typeof secondsRaw !== 'number' || !Number.isFinite(secondsRaw)) throw new Error('备份中的停留时间无效。');
    settings = {
      autoAdvanceEnabled: readBackupBool(raw.autoAdvanceEnabled, true),
      autoAdvanceSeconds: round1(clamp(secondsRaw, 0, 10)),
      saveCardShowAccuracy: readBackupBool(raw.saveCardShowAccuracy, true),
      saveCardShowTime: readBackupBool(raw.saveCardShowTime, false),
      saveCardShowStatus: readBackupBool(raw.saveCardShowStatus, false),
      saveCardShowProgress: readBackupBool(raw.saveCardShowProgress, true),
      instantSubmit: readBackupBool(raw.instantSubmit, false),
    };
  }
  const questionRecords = parseBackupQuestionRecords(data.questionRecords);
  const parseArray = (value, parser, field) => {
    if (value == null) return [];
    if (!Array.isArray(value)) throw new Error(`备份中的 ${field} 不是数组。`);
    return value.map(parser);
  };
  const quizSaves = parseArray(data.quizSaves, parseBackupQuizSave, 'quizSaves');
  const knowledgeSaves = parseArray(data.knowledgeSaves, (raw, index) => {
    if (!isPlainObject(raw)) throw new Error(`知识点存档第 ${index + 1} 项格式无效。`);
    const id = String(raw.id ?? '').trim();
    if (!id) throw new Error(`知识点存档第 ${index + 1} 项缺少 ID。`);
    const createdAt = readBackupPositive(raw.createdAt, `知识点存档 ${id} 的创建时间`);
    return {
      id, createdAt, updatedAt: raw.updatedAt == null ? createdAt : readBackupPositive(raw.updatedAt, `知识点存档 ${id} 的更新时间`),
      pinned: readBackupBool(raw.pinned, false), timeSpentMs: raw.timeSpentMillis == null ? 0 : readBackupNonNegInt(raw.timeSpentMillis, `知识点存档 ${id} 的用时`),
      masteredIds: [...new Set(readBackupIntList(raw.masteredIds, `知识点存档 ${id} 的已掌握列表`))],
      currentId: raw.currentId == null ? null : readBackupNonNegInt(raw.currentId, `知识点存档 ${id} 的当前条目`), name: typeof raw.name === 'string' ? raw.name : '',
    };
  }, 'knowledgeSaves');
  const termSaves = parseArray(data.termSaves, (raw, index) => {
    if (!isPlainObject(raw)) throw new Error(`名词存档第 ${index + 1} 项格式无效。`);
    const id = String(raw.id ?? '').trim();
    if (!id) throw new Error(`名词存档第 ${index + 1} 项缺少 ID。`);
    const createdAt = readBackupPositive(raw.createdAt, `名词存档 ${id} 的创建时间`);
    return {
      id, createdAt, updatedAt: raw.updatedAt == null ? createdAt : readBackupPositive(raw.updatedAt, `名词存档 ${id} 的更新时间`),
      pinned: readBackupBool(raw.pinned, false), timeSpentMs: raw.timeSpentMillis == null ? 0 : readBackupNonNegInt(raw.timeSpentMillis, `名词存档 ${id} 的用时`),
      seenIds: [...new Set(readBackupIntList(raw.seenIds, `名词存档 ${id} 的已看列表`))],
      currentId: raw.currentId == null ? null : readBackupNonNegInt(raw.currentId, `名词存档 ${id} 的当前条目`),
      rounds: raw.rounds == null ? 0 : readBackupNonNegInt(raw.rounds, `名词存档 ${id} 的轮数`), name: typeof raw.name === 'string' ? raw.name : '',
    };
  }, 'termSaves');
  return { settings, questionRecords, quizSaves, knowledgeSaves, termSaves };
}

function cleanImportedQuizSaves(saves) {
  const cleaned = [];
  for (const raw of saves) {
    const ids = [...new Set(raw.questionIds.filter(id => qById.has(Number(id))))];
    if (!ids.length) continue;
    const valid = new Set(ids);
    const originalIndex = clamp(raw.index, 0, Math.max(0, raw.questionIds.length - 1));
    const index = clamp(raw.questionIds.slice(0, originalIndex + 1).filter(id => valid.has(id)).length - 1, 0, ids.length - 1);
    const answers = {};
    for (const [qid, chosen] of Object.entries(raw.answers || {})) if (valid.has(Number(qid))) answers[Number(qid)] = chosen;
    cleaned.push({ ...raw, questionIds: ids, answers, submittedIds: raw.submittedIds.filter(id => valid.has(id)), index, name: normalizeImportedName(raw.name) });
  }
  return cleaned;
}
function cleanImportedKnowledgeSaves(saves) {
  return saves.map(raw => {
    const mastered = [...new Set(raw.masteredIds.filter(id => kById.has(id)))];
    const masteredSet = new Set(mastered);
    let current = raw.currentId != null && kById.has(raw.currentId) && !masteredSet.has(raw.currentId) ? raw.currentId : null;
    if (current == null) current = knowledge.find(p => !masteredSet.has(p.id))?.id ?? null;
    return { ...raw, masteredIds: mastered, currentId: current, name: normalizeImportedName(raw.name) };
  });
}
function cleanImportedTermSaves(saves) {
  const cleaned = [];
  for (const raw of saves) {
    const seen = [...new Set(raw.seenIds.filter(id => tById.has(id)))];
    let current = raw.currentId != null && tById.has(raw.currentId) ? raw.currentId : (seen[0] ?? null);
    if (current == null) continue;
    const normalizedSeen = seen.includes(current) ? seen : [...seen, current];
    cleaned.push({ ...raw, seenIds: normalizedSeen, currentId: current, rounds: raw.rounds, name: normalizeImportedName(raw.name) });
  }
  return cleaned;
}
function mergeBackupRecords(local, remote) {
  const merged = { ...local };
  for (const [key, incoming] of Object.entries(remote)) {
    const existing = merged[key];
    if (!existing) { merged[key] = incoming; continue; }
    const lastCorrect = incoming.attempts > existing.attempts ? incoming.lastCorrect : incoming.attempts < existing.attempts ? existing.lastCorrect : (incoming.lastCorrect ?? existing.lastCorrect);
    merged[key] = { attempts: (existing.attempts || 0) + incoming.attempts, wrongs: (existing.wrongs || 0) + incoming.wrongs, lastCorrect };
  }
  return merged;
}
function mergeBackupSaves(local, remote) {
  const map = new Map(local.map(item => [item.id, item]));
  for (const item of remote) {
    const existing = map.get(item.id);
    if (!existing || (item.updatedAt || 0) > (existing.updatedAt || 0)) map.set(item.id, item);
  }
  return [...map.values()];
}

function applyBackupImport(remote, mode) {
  const remoteRecords = {};
  for (const [key, record] of Object.entries(remote.questionRecords)) if (qById.has(Number(key))) remoteRecords[Number(key)] = record;
  const remoteQuiz = cleanImportedQuizSaves(remote.quizSaves);
  const remoteKnowledge = cleanImportedKnowledgeSaves(remote.knowledgeSaves);
  const remoteTerms = cleanImportedTermSaves(remote.termSaves);
  if (mode === 'overwrite') {
    state.settings = { ...defaultState().settings, ...(remote.settings || {}), autoAdvanceDefaultMigrated: true };
    state.questionRecords = remoteRecords;
    state.quizSaves = remoteQuiz;
    state.knowledgeSaves = remoteKnowledge;
    state.termSaves = remoteTerms;
  } else {
    state.questionRecords = mergeBackupRecords(state.questionRecords || {}, remoteRecords);
    state.quizSaves = mergeBackupSaves(state.quizSaves || [], remoteQuiz);
    state.knowledgeSaves = mergeBackupSaves(state.knowledgeSaves || [], remoteKnowledge);
    state.termSaves = mergeBackupSaves(state.termSaves || [], remoteTerms);
  }
  state.onboarded = true;
  saveState();
  const action = mode === 'overwrite' ? '覆盖导入' : '融合导入';
  return { ok: true, message: `已${action}：${Object.keys(state.questionRecords).length} 道题的答题记录、${state.quizSaves.length} 个刷题存档、${state.knowledgeSaves.length} 个知识点存档、${state.termSaves.length} 个名词存档。` };
}

// ---------- settings ----------

function switchRow(id, label, checked) {
  return `<div class="row"><span class="row-main"><span class="row-title">${label}</span></span><label class="switch"><input type="checkbox" id="${id}" ${checked ? 'checked' : ''}><span class="switch-track"></span><span class="switch-thumb"></span></label></div>`;
}
function switchRowSub(id, label, sub, checked) {
  return `<div class="row"><span class="row-main"><span class="row-title">${label}</span><span class="row-sub">${sub}</span></span><label class="switch"><input type="checkbox" id="${id}" ${checked ? 'checked' : ''}><span class="switch-track"></span><span class="switch-thumb"></span></label></div>`;
}

function renderSettingsScreen() {
  const s = state.settings;
  const records = Object.values(state.questionRecords || {});
  const recorded = Object.keys(state.questionRecords || {}).length;
  const wrongTotal = records.reduce((a, r) => a + (r.wrongs || 0), 0);
  const fill = Math.round(Number(s.autoAdvanceSeconds) / 10 * 100);
  const counts = { quiz: state.quizSaves.length, knowledge: state.knowledgeSaves.length, term: state.termSaves.length };
  return screenWrap(`${topbarBack('设置', returnHash || '#/practice')}
    <div class="content narrow">
      <div class="section-header">答题设置</div>
      <div class="card">
        <div class="row"><span class="row-main"><span class="row-title">答对后自动下一题</span></span><label class="switch"><input type="checkbox" id="set-auto-enabled" ${s.autoAdvanceEnabled ? 'checked' : ''}><span class="switch-track"></span><span class="switch-thumb"></span></label></div>
        <div class="slider-row no-swipe ${s.autoAdvanceEnabled ? '' : 'hidden'}" id="seconds-row">
          <div class="slider-head"><span>停留时间</span><span class="slider-value" id="seconds-value">${Number(s.autoAdvanceSeconds).toFixed(1)} 秒</span></div>
          <input type="range" id="seconds-slider" min="0" max="10" step="0.1" value="${Number(s.autoAdvanceSeconds)}" style="--fill:${fill}%">
        </div>
        <button class="row clickable ${s.autoAdvanceEnabled ? '' : 'hidden'}" id="seconds-exact" type="button"><span class="row-main"><span class="row-title">精确输入</span></span><span class="row-value">0–10 秒</span><span class="chevron">${ic('chevron')}</span></button>
        ${switchRowSub('set-instant-submit', '取消二次确认', '开启后选中答案即提交', s.instantSubmit)}
      </div>

      <div class="section-header">启动</div>
      <div class="card">
        ${switchRow('set-default-legacy', '默认进入旧版', isLegacyDefault())}
      </div>
      <div class="section-footer">开启后，下次从根地址打开会自动进入旧版；可在任意版本随时关闭。</div>

      <div class="section-header">存档卡片</div>
      <div class="card">
        ${switchRow('set-show-accuracy', '正确率', s.saveCardShowAccuracy)}
        ${switchRow('set-show-time', '用时', s.saveCardShowTime)}
        ${switchRow('set-show-status', '状态', s.saveCardShowStatus)}
        ${switchRow('set-show-progress', '进度条', s.saveCardShowProgress)}
      </div>

      <div class="section-header">答题记录</div>
      <div class="card"><button class="row clickable" id="clear-records" type="button"><span class="row-main"><span class="row-title">清除答题记录</span></span><span class="chevron">${ic('chevron')}</span></button></div>
      <div class="section-footer">已记录 ${recorded} 题 · 做错 ${wrongTotal} 次</div>

      <div class="section-header">存档</div>
      <div class="card">
        <button class="row clickable destructive ${counts.quiz ? '' : 'disabled'}" data-clear="quiz" type="button" ${counts.quiz ? '' : 'disabled'}><span class="row-main"><span class="row-title">删除全部刷题存档</span></span><span class="row-value">${counts.quiz} 个</span></button>
        <button class="row clickable destructive ${counts.knowledge ? '' : 'disabled'}" data-clear="knowledge" type="button" ${counts.knowledge ? '' : 'disabled'}><span class="row-main"><span class="row-title">删除全部知识点存档</span></span><span class="row-value">${counts.knowledge} 个</span></button>
        <button class="row clickable destructive ${counts.term ? '' : 'disabled'}" data-clear="term" type="button" ${counts.term ? '' : 'disabled'}><span class="row-main"><span class="row-title">删除全部名词解释存档</span></span><span class="row-value">${counts.term} 个</span></button>
      </div>
      <div class="section-footer">删除后无法恢复。</div>

      <div class="section-header">数据迁移</div>
      <div class="card">
        <button class="row clickable" id="export-data" type="button"><span class="row-main"><span class="row-title">导出数据</span></span><span class="row-value">JSON 备份</span><span class="chevron">${ic('chevron')}</span></button>
        <button class="row clickable" id="import-data" type="button"><span class="row-main"><span class="row-title">导入数据</span></span><span class="row-value">覆盖 / 融合</span><span class="chevron">${ic('chevron')}</span></button>
        <input type="file" id="import-file" accept=".json,application/json,text/plain" hidden>
      </div>
      <div class="section-footer">可在 Android 与网页版之间互通。覆盖会替换本机全部数据；融合会合并记录与存档。</div>

      <div class="section-header">题库</div>
      <div class="card">
        <div class="row"><span class="row-main"><span class="row-title">题库版本</span></span><span class="row-value">${esc(currentBankVersion())}</span></div>
        <div class="row"><span class="row-main"><span class="row-title">题库题目数量</span></span><span class="row-value">${questions.length} 题</span></div>
        ${pendingBankVersion() ? `<div class="row"><span class="row-main"><span class="row-title">待生效题库</span></span><span class="row-value">v${esc(pendingBankVersion())}（下次打开）</span></div>` : ''}
        ${switchRowSub('set-bank-auto', '题库静默更新', '启动时后台检查 Gitee 并下载新题库，下次打开生效', s.bankUpdateMode !== 'never')}
      </div>
      <div class="section-footer">更新只替换题库文件，原有答题记录和存档会保留；关闭后不再检查或下载。</div>
    </div>`);
}

function bindSettings() {
  bindBackButtons();
  const s = state.settings;
  const autoEnabled = $('#set-auto-enabled');
  const secondsRow = $('#seconds-row');
  const exactRow = $('#seconds-exact');
  const slider = $('#seconds-slider');
  const label = $('#seconds-value');
  const syncSliderVisual = () => {
    if (!slider) return;
    const v = Number(slider.value);
    if (label) label.textContent = `${v.toFixed(1)} 秒`;
    slider.style.setProperty('--fill', `${Math.round(v / 10 * 100)}%`);
  };
  autoEnabled?.addEventListener('change', () => {
    s.autoAdvanceEnabled = autoEnabled.checked;
    saveState();
    secondsRow?.classList.toggle('hidden', !s.autoAdvanceEnabled);
    exactRow?.classList.toggle('hidden', !s.autoAdvanceEnabled);
  });
  slider?.addEventListener('input', () => {
    s.autoAdvanceSeconds = round1(Number(slider.value));
    syncSliderVisual();
    saveStateSoon();
  });
  slider?.addEventListener('change', () => { s.autoAdvanceSeconds = round1(Number(slider.value)); saveState(); });
  exactRow?.addEventListener('click', async () => {
    const v = await inputDialog({
      title: '精确输入停留时间', message: '请输入 0 到 10 秒，最多一位小数。', initial: Number(s.autoAdvanceSeconds).toFixed(1), placeholder: '0.7', maxLength: 4, inputMode: 'decimal', okLabel: '确定',
      validate: txt => /^\d+(\.\d)?$/.test(txt.trim()) && Number(txt) >= 0 && Number(txt) <= 10,
      errorText: '请输入 0 到 10 之间的数字（最多一位小数）。',
    });
    if (v === null) return;
    s.autoAdvanceSeconds = round1(Number(v));
    saveState();
    if (slider) slider.value = String(s.autoAdvanceSeconds);
    syncSliderVisual();
  });
  const instantSubmitEl = $('#set-instant-submit');
  instantSubmitEl?.addEventListener('change', () => { s.instantSubmit = instantSubmitEl.checked; saveState(); });
  const legacyDefaultEl = $('#set-default-legacy');
  legacyDefaultEl?.addEventListener('change', () => {
    setLegacyDefault(legacyDefaultEl.checked);
    toast(legacyDefaultEl.checked ? '下次打开将默认进入旧版' : '下次打开将默认进入新版');
  });
  const bankAutoEl = $('#set-bank-auto');
  bankAutoEl?.addEventListener('change', () => {
    s.bankUpdateMode = bankAutoEl.checked ? 'silent' : 'never';
    saveState();
    if (bankAutoEl.checked) checkBankUpdate({ questions, knowledge, terms }, true).catch(() => {});
  });
  const toggles = [['set-show-accuracy', 'saveCardShowAccuracy'], ['set-show-time', 'saveCardShowTime'], ['set-show-status', 'saveCardShowStatus'], ['set-show-progress', 'saveCardShowProgress']];
  toggles.forEach(([id, key]) => {
    const el = document.getElementById(id);
    el?.addEventListener('change', () => { s[key] = el.checked; saveState(); });
  });
  $('#clear-records')?.addEventListener('click', async () => {
    const count = Object.keys(state.questionRecords || {}).length;
    if (!count) { toast('还没有答题记录'); return; }
    const ok = await showDialog({ title: '清除答题记录', message: '确定清除全部答题记录吗？此操作无法撤销。', actions: [{ label: '取消', value: 'cancel', role: 'cancel' }, { label: '清除', value: 'ok', role: 'destructive' }] });
    if (ok !== 'ok') return;
    state.questionRecords = {};
    saveState();
    renderApp(true);
    toast('答题记录已清除');
  });
  $$('[data-clear]').forEach(btn => btn.addEventListener('click', async () => {
    const kind = btn.dataset.clear;
    const key = saveKey(kind);
    const labelText = kind === 'quiz' ? '刷题' : kind === 'knowledge' ? '知识点' : '名词解释';
    if (!state[key].length) return;
    const ok = await showDialog({ title: `删除全部${labelText}存档`, message: '删除后无法恢复，确定继续吗？', actions: [{ label: '取消', value: 'cancel', role: 'cancel' }, { label: '删除', value: 'ok', role: 'destructive' }] });
    if (ok !== 'ok') return;
    state[key] = [];
    saveState();
    renderApp(true);
    toast('已删除全部存档');
  }));

  const fileInput = $('#import-file');
  $('#export-data')?.addEventListener('click', async () => {
    try {
      exportBackupFile();
      toast('已导出备份');
    } catch (err) {
      await showDialog({ title: '导出失败', message: err?.message || '无法创建备份文件。', actions: [{ label: '知道了', value: 'ok', role: 'cancel' }] });
    }
  });
  $('#import-data')?.addEventListener('click', () => fileInput?.click());
  fileInput?.addEventListener('change', async () => {
    const file = fileInput.files?.[0];
    fileInput.value = '';
    if (!file) return;
    try {
      if (file.size > 5 * 1024 * 1024) throw new Error('备份文件超过 5MB，无法导入。');
      const text = await file.text();
      let raw;
      try { raw = JSON.parse(text); } catch (_) { throw new Error('备份文件不是有效的 JSON。'); }
      const parsed = normalizeBackupObject(raw);
      const totalSaves = parsed.quizSaves.length + parsed.knowledgeSaves.length + parsed.termSaves.length;
      const mode = await showDialog({
        title: '导入数据',
        message: `备份包含 ${Object.keys(parsed.questionRecords).length} 道题的答题记录、${totalSaves} 个存档。\n\n覆盖导入：替换本机全部数据（含设置）。\n融合导入：累加答题记录；同一 ID 的存档保留较新的一份；保留本机设置。`,
        actions: [
          { label: '取消', value: null, role: 'cancel' },
          { label: '覆盖导入', value: 'overwrite', role: 'destructive' },
          { label: '融合导入', value: 'merge', role: 'primary' },
        ],
      });
      if (mode !== 'overwrite' && mode !== 'merge') return;
      const result = applyBackupImport(parsed, mode);
      renderApp(true);
      await showDialog({ title: '导入成功', message: result.message, actions: [{ label: '好的', value: 'ok', role: 'cancel' }] });
    } catch (err) {
      await showDialog({ title: '导入失败', message: err?.message || '无法读取所选文件。', actions: [{ label: '知道了', value: 'ok', role: 'cancel' }] });
    }
  });
}

// ---------- search ----------

function renderSearchScreen() {
  return screenWrap(`${topbarBack('搜索', returnHash || '#/practice')}
    <div class="content narrow">
      <div class="card"><div class="form-pad"><input class="field search-input" id="search-input" type="search" placeholder="搜索题目、答案、存档、知识点、名词" autocomplete="off" enterkeyhint="search"></div></div>
      <div id="search-results"></div>
    </div>`);
}

function bindSearch() {
  bindBackButtons();
  searchFilter = 'all';
  const input = $('#search-input');
  input?.addEventListener('input', updateSearchResults);
  updateSearchResults();
  setTimeout(() => input?.focus(), 80);
}

function searchMatch(text, q) { return String(text || '').toLowerCase().includes(q); }
function searchSnippet(text, max = 42) { const s = String(text || ''); return s.length <= max ? s : `${s.slice(0, max)}…`; }
function resultRowsHtml(rows) { return `<div class="card">${rows.join('')}</div>`; }

function updateSearchResults() {
  const input = $('#search-input');
  const box = $('#search-results');
  if (!input || !box) return;
  const q = input.value.trim().toLowerCase();
  if (!q) {
    box.innerHTML = emptyState('输入关键词搜索', '可以搜索题目、答案、存档、知识点和名词。');
    return;
  }
  // 题目：题干、选项（含正确答案选项文本）任意命中即列出
  const qMatches = questions.filter(x => searchMatch(x.stem, q) || x.options.some(o => searchMatch(o, q)) || x.answers.some(i => searchMatch(x.options[i], q)));
  // 知识点与名词解释：内容/术语/释义命中关键词也列出
  const knowItems = knowledge.filter(k => searchMatch(k.content, q) || searchMatch(k.chapter, q));
  const termItems = terms.filter(t => searchMatch(t.term, q) || searchMatch(t.definition, q));
  const quizMatches = sortSaves(state.quizSaves).filter(s => searchMatch(displayName(s), q) || searchMatch(MODE_LABEL[s.mode], q));
  const knowMatches = sortSaves(state.knowledgeSaves).filter(s => searchMatch(displayName(s), q) || searchMatch('知识点速记 速记', q));
  const termMatches = sortSaves(state.termSaves).filter(s => searchMatch(displayName(s), q) || searchMatch('名词解释 名词', q));
  const counts = {
    all: qMatches.length + quizMatches.length + knowItems.length + knowMatches.length + termItems.length + termMatches.length,
    questions: qMatches.length,
    quiz: quizMatches.length,
    knowledge: knowItems.length + knowMatches.length,
    terms: termItems.length + termMatches.length,
  };
  const filters = [['all', '全部'], ['questions', '题目'], ['quiz', '刷题'], ['knowledge', '知识点'], ['terms', '名词']];
  const chipHtml = `<div class="chip-row" role="tablist" aria-label="搜索结果分类">${filters.map(([key, label]) => `<button type="button" role="tab" aria-selected="${searchFilter === key}" class="chip ${searchFilter === key ? 'active' : ''}" data-search-filter="${key}">${label} ${counts[key]}</button>`).join('')}</div>`;
  if (counts.all === 0) {
    box.innerHTML = emptyState('没有找到相关内容', '换个关键词试试。');
    return;
  }
  if (!Object.prototype.hasOwnProperty.call(counts, searchFilter)) searchFilter = 'all';
  const sections = [];
  if ((searchFilter === 'all' || searchFilter === 'questions') && qMatches.length) {
    const rows = qMatches.slice(0, 40).map(x => `<button class="row clickable" data-search-q="${x.id}" type="button"><span class="row-main"><span class="row-title">${esc(x.stem)}</span></span><span class="row-value">答案 ${lettersOf(x.answers)}</span><span class="chevron">${ic('chevron')}</span></button>`);
    sections.push(`<div class="section-header">题目 · ${qMatches.length}${qMatches.length > 40 ? '（显示前 40 条）' : ''}</div>${resultRowsHtml(rows)}`);
  }
  if ((searchFilter === 'all' || searchFilter === 'quiz') && quizMatches.length) {
    const rows = quizMatches.slice(0, 20).map(s => `<button class="row clickable" data-search-save="quiz:${esc(s.id)}" type="button"><span class="row-main"><span class="row-title">${esc(displayName(s))}</span></span><span class="row-value">${esc(MODE_LABEL[s.mode])}</span><span class="chevron">${ic('chevron')}</span></button>`);
    sections.push(`<div class="section-header">刷题存档 · ${quizMatches.length}</div>${resultRowsHtml(rows)}`);
  }
  if ((searchFilter === 'all' || searchFilter === 'knowledge') && knowItems.length) {
    const rows = knowItems.slice(0, 40).map(k => `<button class="row clickable" data-search-know="${k.id}" type="button"><span class="row-main"><span class="row-title">${esc(searchSnippet(k.content))}</span><span class="row-sub">${esc(k.chapter)} · 第 ${k.index} 条</span></span><span class="chevron">${ic('chevron')}</span></button>`);
    sections.push(`<div class="section-header">知识点 · ${knowItems.length}${knowItems.length > 40 ? '（显示前 40 条）' : ''}</div>${resultRowsHtml(rows)}`);
  }
  if ((searchFilter === 'all' || searchFilter === 'knowledge') && knowMatches.length) {
    const rows = knowMatches.slice(0, 20).map(s => `<button class="row clickable" data-search-save="knowledge:${esc(s.id)}" type="button"><span class="row-main"><span class="row-title">${esc(displayName(s))}</span></span><span class="row-value">${knowledgeMasteredCount(s)}/${knowledge.length}</span><span class="chevron">${ic('chevron')}</span></button>`);
    sections.push(`<div class="section-header">知识点存档 · ${knowMatches.length}</div>${resultRowsHtml(rows)}`);
  }
  if ((searchFilter === 'all' || searchFilter === 'terms') && termItems.length) {
    const rows = termItems.slice(0, 40).map(t => `<button class="row clickable" data-search-term="${t.id}" type="button"><span class="row-main"><span class="row-title">${esc(t.term)}</span><span class="row-sub">${esc(searchSnippet(t.definition))}</span></span><span class="chevron">${ic('chevron')}</span></button>`);
    sections.push(`<div class="section-header">名词解释 · ${termItems.length}${termItems.length > 40 ? '（显示前 40 条）' : ''}</div>${resultRowsHtml(rows)}`);
  }
  if ((searchFilter === 'all' || searchFilter === 'terms') && termMatches.length) {
    const rows = termMatches.slice(0, 20).map(s => `<button class="row clickable" data-search-save="term:${esc(s.id)}" type="button"><span class="row-main"><span class="row-title">${esc(displayName(s))}</span></span><span class="row-value">${termSeenCount(s)}/${terms.length}</span><span class="chevron">${ic('chevron')}</span></button>`);
    sections.push(`<div class="section-header">名词存档 · ${termMatches.length}</div>${resultRowsHtml(rows)}`);
  }
  box.innerHTML = `${chipHtml}<div class="results">${sections.length ? sections.join('') : emptyState('这个分类下没有结果', '切换其他分类试试。')}</div>`;
  $$('[data-search-filter]', box).forEach(btn => btn.addEventListener('click', () => {
    searchFilter = btn.dataset.searchFilter;
    updateSearchResults();
  }));
  $$('[data-search-q]', box).forEach(btn => btn.addEventListener('click', () => {
    const x = qById.get(Number(btn.dataset.searchQ)); if (!x) return;
    showDialog({ title: '题目', message: `${x.stem}\n\n${x.options.map((o, i) => `${String.fromCharCode(65 + i)}. ${o}`).join('\n')}\n\n正确答案：${lettersOf(x.answers)}`, actions: [{ label: '关闭', value: 'ok', role: 'cancel' }] });
  }));
  $$('[data-search-save]', box).forEach(btn => btn.addEventListener('click', () => {
    const [kind, id] = btn.dataset.searchSave.split(':');
    openSave(kind, id);
  }));
  $$('[data-search-know]', box).forEach(btn => btn.addEventListener('click', () => {
    const k = kById.get(Number(btn.dataset.searchKnow)); if (!k) return;
    showDialog({ title: '知识点', message: `${k.chapter} · 第 ${k.index} 条\n\n${k.content}`, actions: [{ label: '关闭', value: 'ok', role: 'cancel' }] });
  }));
  $$('[data-search-term]', box).forEach(btn => btn.addEventListener('click', () => {
    const t = tById.get(Number(btn.dataset.searchTerm)); if (!t) return;
    showDialog({ title: '名词', message: `${t.term}\n\n${t.definition}`, actions: [{ label: '关闭', value: 'ok', role: 'cancel' }] });
  }));
}

// ---------- secondary info pages ----------

function renderAgreementScreen() {
  return screenWrap(`${topbarBack('用户协议', returnHash || '#/practice')}
    <div class="content narrow"><div class="card"><div class="form-pad agree-section">
      ${AGREEMENT_SECTIONS.map(([h, b]) => `<h2>${esc(h)}</h2><p>${esc(b)}</p>`).join('')}
    </div></div></div>`);
}

function renderLicensesScreen() {
  const rows = LICENSE_ENTRIES.map(([name, lic, url], i) => `<button class="row clickable" data-license="${i}" type="button"><span class="row-main"><span class="row-title">${esc(name)}</span></span><span class="row-value">${esc(lic)}</span><span class="chevron">${ic('chevron')}</span></button>`).join('');
  return screenWrap(`${topbarBack('开源软件许可', returnHash || '#/practice', '本站使用的开源组件')}
    <div class="content narrow"><div class="card">${rows}</div><div class="section-footer">本站为纯静态网页，不使用第三方 JavaScript 库；界面风格参考 Mochi Compose。</div></div>`);
}
function bindLicenses() {
  bindBackButtons();
  $$('[data-license]').forEach(btn => btn.addEventListener('click', () => {
    const entry = LICENSE_ENTRIES[Number(btn.dataset.license)];
    if (entry) window.open(entry[2], '_blank', 'noopener');
  }));
}

// ---------- feedback / bank update forms ----------

function baseFormFields(type) {
  return [
    ['_subject', `军理刷题${type === 'feedback' ? '网页反馈' : '网页题库勘误/新增'} · ${APP_VERSION}`],
    ['_template', 'table'],
    ['_captcha', 'false'],
    ['_url', location.href.split('#')[0]],
    ['类型', type === 'feedback' ? '网页反馈' : '网页题库勘误/新增'],
    ['应用版本', APP_VERSION],
    ['题库版本', currentBankVersion()],
    ['题库题目数量', String(questions.length)],
    ['设备 / 浏览器', navigator.userAgent],
    ['提交时间', formatTime(Date.now())],
  ];
}
function appendContact(fields, contact) {
  const c = String(contact || '').trim();
  if (!c) return;
  fields.push(['联系方式', c]);
  if (/^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$/.test(c)) fields.push(['_replyto', c]);
}

async function submitFormData(fields, files) {
  const fd = new FormData();
  fields.forEach(([k, v]) => fd.append(k, v));
  files.forEach(file => fd.append('attachment', file, file.name));
  const res = await fetch(FORM_ENDPOINT, { method: 'POST', body: fd, headers: { Accept: 'application/json' } });
  const text = await res.text();
  let data = null;
  try { data = JSON.parse(text); } catch (_) {}
  const message = String(data?.message || text || '').slice(0, 800);
  if (String(data?.success).toLowerCase() === 'true') return { status: 'success', message };
  if (/activat|激活/i.test(message)) return { status: 'activation', message };
  return { status: 'error', message: message || `服务器返回 HTTP ${res.status}` };
}

async function showFormResult(result, successText) {
  if (result.status === 'success') {
    await showDialog({ title: '已发送', message: result.message || successText, actions: [{ label: '好的', value: 'ok', role: 'cancel' }] });
  } else if (result.status === 'activation') {
    await showDialog({ title: '请先激活表单', message: 'FormSubmit 首次使用需要邮箱确认：激活邮件已经发到作者邮箱。打开邮件点击激活链接后，回到这里再发送一次即可。', actions: [{ label: '知道了', value: 'ok', role: 'cancel' }] });
  } else {
    await showDialog({ title: '发送失败', message: result.message || '请检查网络后重试。', actions: [{ label: '知道了', value: 'ok', role: 'cancel' }] });
  }
}
function setButtonBusy(btn, busy, busyText, idleText) {
  if (!btn) return;
  btn.disabled = busy;
  btn.innerHTML = busy ? `<span class="spinner"></span><span>${busyText}</span>` : idleText;
}

function renderFeedbackScreen() {
  return screenWrap(`${topbarBack('反馈', returnHash || '#/practice')}
    <div class="content narrow">
      <div class="section-header">反馈内容</div>
      <div class="card"><div class="form-pad form-stack">
        <div><textarea class="field" id="fb-content" maxlength="2000" placeholder="遇到的问题或建议"></textarea><div class="field-meta"><span id="fb-count">0</span> / 2000</div></div>
        <input class="field" id="fb-contact" maxlength="80" placeholder="联系方式（可选）" autocomplete="email">
      </div></div>
      <button class="btn primary" id="fb-send" disabled>发送反馈</button>
      <p class="form-note">会附带应用版本、题库版本和浏览器信息。</p>
    </div>`);
}

function bindFeedback() {
  bindBackButtons();
  const content = $('#fb-content'); const contact = $('#fb-contact'); const send = $('#fb-send'); const count = $('#fb-count');
  const refresh = () => { if (count) count.textContent = String(content.value.length); send.disabled = !content.value.trim(); };
  content.addEventListener('input', refresh); refresh();
  send.addEventListener('click', async () => {
    if (!content.value.trim()) return;
    send.disabled = true;
    setButtonBusy(send, true, '发送中…', '发送反馈');
    const fields = baseFormFields('feedback');
    fields.push(['反馈内容', content.value.trim()]);
    appendContact(fields, contact.value);
    let result;
    try { result = await submitFormData(fields, []); }
    catch (err) { result = { status: 'error', message: err?.message || '请检查网络后重试。' }; }
    setButtonBusy(send, false, '', '发送反馈');
    refresh();
    await showFormResult(result, '已发送，谢谢你的反馈。');
  });
}

function updateBankFilesUI() {
  const list = $('#bank-file-list'); const note = $('#bank-note'); const send = $('#bank-send'); const content = $('#bank-content');
  if (!list || !note || !send) return;
  list.innerHTML = bankFiles.map((f, i) => `<div class="row"><span class="row-main"><span class="row-title file-name">${esc(f.name)}</span></span><span class="row-value">${formatSize(f.size)}</span><button class="mini-btn" type="button" data-remove-file="${i}" aria-label="移除附件">${ic('close')}</button></div>`).join('');
  $$('[data-remove-file]', list).forEach(btn => btn.addEventListener('click', () => { bankFiles.splice(Number(btn.dataset.removeFile), 1); updateBankFilesUI(); }));
  const total = bankFiles.reduce((a, f) => a + (f.size || 0), 0);
  const tooLarge = total > MAX_ATTACHMENT_BYTES;
  note.textContent = tooLarge ? '附件总计超过 10MB，请移除或压缩后再试。' : `最多 ${MAX_ATTACHMENTS} 个，总计不超过 10MB。`;
  note.classList.toggle('error', tooLarge);
  if (content) send.disabled = !(content.value.trim() || bankFiles.length) || tooLarge;
}
function renderBankUpdateScreen() {
  bankFiles = [];
  return screenWrap(`${topbarBack('题库勘误/新增', returnHash || '#/practice')}
    <div class="content narrow">
      <div class="section-header">勘误/新增说明</div>
      <div class="card"><div class="form-pad form-stack">
        <div><textarea class="field" id="bank-content" maxlength="4000" placeholder="补充或修正的题目、选项、答案或知识点"></textarea><div class="field-meta"><span id="bank-count">0</span> / 4000</div></div>
        <input class="field" id="bank-contact" maxlength="80" placeholder="联系方式（可选）" autocomplete="email">
      </div></div>
      <div class="section-header">附件</div>
      <div class="card">
        <div id="bank-file-list"></div>
        <div class="form-pad"><button class="btn glass compact" id="bank-add" type="button">添加附件</button><input type="file" id="bank-file-input" multiple hidden></div>
      </div>
      <p class="form-note" id="bank-note">最多 ${MAX_ATTACHMENTS} 个，总计不超过 10MB。</p>
      <button class="btn primary" id="bank-send" type="button" disabled>发送勘误/新增</button>
      <p class="form-note">会附带应用版本、题库版本和浏览器信息。</p>
    </div>`);
}
function bindBankUpdate() {
  bindBackButtons();
  const content = $('#bank-content'); const contact = $('#bank-contact'); const count = $('#bank-count');
  const send = $('#bank-send'); const input = $('#bank-file-input'); const add = $('#bank-add');
  const refresh = () => { if (count) count.textContent = String(content.value.length); updateBankFilesUI(); };
  content.addEventListener('input', refresh);
  add.addEventListener('click', () => input.click());
  input.addEventListener('change', () => {
    const incoming = Array.from(input.files || []);
    input.value = '';
    for (const f of incoming) {
      if (bankFiles.length >= MAX_ATTACHMENTS) { toast(`最多添加 ${MAX_ATTACHMENTS} 个附件`); break; }
      if (bankFiles.some(x => x.name === f.name && x.size === f.size && x.lastModified === f.lastModified)) continue;
      bankFiles.push(f);
    }
    updateBankFilesUI();
  });
  send.addEventListener('click', async () => {
    const total = bankFiles.reduce((a, f) => a + (f.size || 0), 0);
    if (!content.value.trim() && !bankFiles.length) return;
    if (total > MAX_ATTACHMENT_BYTES) { toast('附件总计不能超过 10MB'); return; }
    send.disabled = true;
    setButtonBusy(send, true, '发送中…', '发送勘误/新增');
    const files = bankFiles.slice();
    const fields = baseFormFields('bank');
    fields.push(['勘误/新增说明', content.value.trim() || '（未填写，见附件）']);
    appendContact(fields, contact.value);
    if (files.length) fields.push(['附件数量', String(files.length)]);
    let result;
    try { result = await submitFormData(fields, files); }
    catch (err) { result = { status: 'error', message: err?.message || '请检查网络后重试。' }; }
    setButtonBusy(send, false, '', '发送勘误/新增');
    updateBankFilesUI();
    await showFormResult(result, '已发送，谢谢你的勘误/新增。');
  });
  refresh();
}

// ---------- route dispatch ----------

function bindBackButtons() {
  $$('[data-back]').forEach(btn => btn.addEventListener('click', () => navigate(btn.dataset.back)));
}

function renderApp(keepTimers = false) {
  if (!keepTimers) cleanupScreen();
  const prevScroll = keepTimers ? (app.querySelector('.screen')?.scrollTop || 0) : 0;
  if (!state.onboarded) {
    app.innerHTML = renderOobe();
    bindOobe();
    return;
  }
  const route = parseRoute();
  currentRoute = route;
  let html;
  switch (route.name) {
    case 'practice': html = renderPracticeScreen(); break;
    case 'knowledge': html = renderKnowledgeListScreen(); break;
    case 'terms': html = renderTermsListScreen(); break;
    case 'mode': html = renderModeSavesScreen(route.params[0]); break;
    case 'quiz': html = renderQuizScreen(route.params[0]); break;
    case 'result': html = renderResultScreen(route.params[0]); break;
    case 'review': html = renderReviewScreen(route.params[0]); break;
    case 'knowledgeRun': html = renderKnowledgeRunScreen(route.params[0]); break;
    case 'termRun': html = renderTermRunScreen(route.params[0]); break;
    case 'search': html = renderSearchScreen(); break;
    case 'settings': html = renderSettingsScreen(); break;
    case 'licenses': html = renderLicensesScreen(); break;
    case 'agreement': html = renderAgreementScreen(); break;
    case 'feedback': html = renderFeedbackScreen(); break;
    case 'bankUpdate': html = renderBankUpdateScreen(); break;
    default: html = renderPracticeScreen();
  }
  app.innerHTML = html;
  if (keepTimers) { const s = app.querySelector('.screen'); if (s) s.scrollTop = prevScroll; }
  bindForRoute(route);
}

function bindForRoute(route) {
  switch (route.name) {
    case 'practice': bindPractice(); break;
    case 'knowledge': bindKnowledgeList(); break;
    case 'terms': bindTermsList(); break;
    case 'mode': bindModeSaves(route.params[0]); break;
    case 'quiz': bindQuiz(); break;
    case 'result': bindResult(); break;
    case 'review': bindReview(); break;
    case 'knowledgeRun': bindKnowledgeRun(); break;
    case 'termRun': bindTermRun(); break;
    case 'search': bindSearch(); break;
    case 'settings': bindSettings(); break;
    case 'licenses': bindLicenses(); break;
    case 'agreement': bindBackButtons(); break;
    case 'feedback': bindFeedback(); break;
    case 'bankUpdate': bindBankUpdate(); break;
    default: bindPractice();
  }
}

// ---------- global gestures ----------

let swipe = null;
app.addEventListener('pointerdown', e => {
  if (!parentHashFor(currentRoute)) return;
  if (e.pointerType === 'mouse' && e.button !== 0) return;
  if (e.target.closest('textarea, select, input:not([type="checkbox"]):not([type="radio"]), .no-swipe')) return;
  swipe = { id: e.pointerId, x: e.clientX, y: e.clientY, active: false };
});
app.addEventListener('pointermove', e => {
  if (!swipe || e.pointerId !== swipe.id) return;
  const dx = e.clientX - swipe.x; const dy = e.clientY - swipe.y;
  if (dx > 14 && dx > Math.abs(dy) * 1.2) swipe.active = true;
});
app.addEventListener('pointerup', e => {
  if (!swipe || e.pointerId !== swipe.id) return;
  const s = swipe; swipe = null;
  const dx = e.clientX - s.x; const dy = e.clientY - s.y;
  if ((s.active || dx > 14) && dx > Math.abs(dy) * 1.2) {
    suppressClickUntil = Date.now() + 350;
    const parent = parentHashFor(currentRoute);
    if (parent && dx > Math.min(80, window.innerWidth * 0.18)) navigate(parent);
  }
});
app.addEventListener('pointercancel', () => { swipe = null; });
app.addEventListener('click', e => {
  if (Date.now() < suppressClickUntil) { e.preventDefault(); e.stopPropagation(); }
}, true);

// ---------- 重要更新公告 ----------

function maybeShowAnnouncement() {
  if (!state.onboarded) return;
  let seen = null;
  try { seen = localStorage.getItem(ANNOUNCEMENT_SEEN_KEY); } catch (_) {}
  if (seen === APP_VERSION) return;
  const body = `<div class="update-item">
      <div class="update-row"><span class="update-title">1. 取消二次确认</span><label class="switch"><input type="checkbox" id="update-instant-submit" ${state.settings.instantSubmit ? 'checked' : ''}><span class="switch-track"></span><span class="switch-thumb"></span></label></div>
      <div class="update-note">开启后答题不再展示“提交”，选中答案即提交。关闭此公告后，可以在设置中随时调整。</div>
    </div>
    <div class="update-item">
      <div class="update-title">2. 全新应用图标</div>
      <div class="update-note">启用全新的书本、金星与红花图标，浏览器标签与加载画面同步更新。</div>
    </div>
    <div class="update-item">
      <div class="update-title">3. 支持切换新版网站</div>
      <div class="update-note">可通过右上角菜单按钮展开的菜单栏中“切换新版”按钮切换新版网站。</div>
    </div>
    <div class="update-item">
      <div class="update-title">4. 优化查找策略</div>
      <div class="update-note">搜索题目时也会匹配答案内容，并支持按关键词搜索知识点和名词解释。</div>
    </div>`;
  return showDialog({
    title: '重要更新',
    body,
    dismissible: true,
    actions: [{ label: '知道了', value: 'ok', role: 'primary' }],
    onOpen(backdrop) {
      const el = $('#update-instant-submit', backdrop);
      el?.addEventListener('change', () => {
        state.settings.instantSubmit = el.checked;
        saveState();
        if (currentRoute.name === 'settings') renderApp(true);
      });
    },
  }).then(() => {
    try { localStorage.setItem(ANNOUNCEMENT_SEEN_KEY, APP_VERSION); } catch (_) {}
  });
}

function maybeShowBankNotice() {
  if (!state.onboarded) return;
  const notice = consumeBankNotice();
  if (!notice) return;
  const body = `<div class="update-item"><div class="update-note">题库已更新到 ${esc(notice.version)}。${notice.notes ? `<br><br>${esc(notice.notes)}` : ''}<br><br>你的答题记录和存档均已保留。</div></div>`;
  showDialog({
    title: '题库已更新', body, dismissible: true,
    actions: [{ label: '知道了', value: 'ok', role: 'primary' }],
  });
}

// ---------- boot ----------

async function init() {
  // 与 Android MainActivity.onCreate 一致：加载题库前先把上次下载好的 staged 题库提升为 active
  promoteStagedBank();
  const cloud = activeBank();
  try {
    if (cloud) {
      questions = cloud.questions; knowledge = cloud.knowledge; terms = cloud.terms;
    } else {
      const [qs, ks, ts] = await Promise.all([
        fetch('./data/questions.json').then(r => { if (!r.ok) throw new Error(`题库加载失败 HTTP ${r.status}`); return r.json(); }),
        fetch('./data/knowledge.json').then(r => { if (!r.ok) throw new Error(`知识点加载失败 HTTP ${r.status}`); return r.json(); }),
        fetch('./data/terms.json').then(r => { if (!r.ok) throw new Error(`名词加载失败 HTTP ${r.status}`); return r.json(); }),
      ]);
      questions = qs; knowledge = ks; terms = ts;
    }
    questions.forEach(q => qById.set(q.id, q));
    knowledge.forEach(k => kById.set(k.id, k));
    terms.forEach(t => tById.set(t.id, t));
  } catch (err) {
    app.innerHTML = `<div class="boot-screen"><img src="./assets/icon-192.png" class="boot-avatar" alt=""><h1>加载失败</h1><p>${esc(err?.message || '无法读取题库，请检查网络后重试。')}</p><button class="btn primary" style="width:auto;padding:12px 28px" onclick="location.reload()">重试</button></div>`;
    return;
  }
  if (!location.hash || location.hash === '#/' || location.hash === '#') history.replaceState(null, '', '#/practice');
  window.addEventListener('hashchange', () => renderApp(false));
  renderApp(false);
  if (/[?&]fallback=1(?:&|$)/.test(location.search)) setTimeout(() => toast('当前浏览器不支持新版，已自动切换到旧版'), 300);
  if (state.onboarded) Promise.resolve(maybeShowAnnouncement()).then(() => maybeShowBankNotice());
  // 启动后台静默检查：只下载到 staged，下次打开才生效，不阻塞首屏
  if (state.settings.bankUpdateMode !== 'never') {
    checkBankUpdate({ questions, knowledge, terms }).catch(() => {});
  }
  if ('serviceWorker' in navigator && !location.search.includes('nosw')) {
    navigator.serviceWorker.register('./sw.js', { scope: './' }).catch(() => {});
  }
}

init();
