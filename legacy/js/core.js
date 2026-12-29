export const APP_VERSION = '1.22';
export const BANK_VERSION = '1.6';
export const STORAGE_KEY = 'junli_web_v1';
export const DEFAULT_VERSION_KEY = 'junli_default_version';
export const ANNOUNCEMENT_SEEN_KEY = 'junli_announcement_seen';

export function isLegacyDefault() {
  try { return localStorage.getItem(DEFAULT_VERSION_KEY) === 'legacy'; } catch (_) { return false; }
}
export function setLegacyDefault(on) {
  try { localStorage.setItem(DEFAULT_VERSION_KEY, on ? 'legacy' : 'new'); } catch (_) {}
}
export const FORM_ENDPOINT = 'https://formsubmit.co/ajax/fefd9a52529fdb8abd5a26d33ed06ed4';
export const SITE_URL = 'https://surinchi.github.io/junli-quiz/';
export const RANDOM_COUNT = 20;
export const EXAM_COUNT = 100;
export const EXAM_DURATION_MS = 30 * 60 * 1000;
export const MAX_ATTACHMENTS = 5;
export const MAX_ATTACHMENT_BYTES = 10 * 1024 * 1024;

export const MODES = {
  sequential: { title: '顺序练习', subtitle: '按顺序逐题', icon: 'play' },
  random: { title: '随机练习', subtitle: '随机 20 题', icon: 'refresh' },
  wrong: { title: '错题本', subtitle: '历史错题', icon: 'warning' },
  exam: { title: '模拟考试', subtitle: '100 题 · 30 分钟', icon: 'calendar' },
};
export const MODE_ORDER = ['sequential', 'random', 'wrong', 'exam'];
export const MODE_LABEL = { sequential: '顺序练习', random: '随机练习', wrong: '错题本', exam: '模拟考试' };

const SVG_PATHS = {
  search: '<circle cx="11" cy="11" r="7"/><path d="M20 20l-3.6-3.6"/>',
  menu: '<path d="M4 7h16M4 12h16M4 17h16"/>',
  back: '<path d="M15 5l-7 7 7 7"/>',
  chevron: '<path d="M9 5l7 7-7 7"/>',
  close: '<path d="M6 6l12 12M18 6L6 18"/>',
  edit: '<path d="M4 20h4l11-11-4-4L4 16v4z"/><path d="M13.5 6.5l4 4"/>',
  play: '<path d="M7 4.5v15l13-7.5-13-7.5z" fill="currentColor" stroke="none"/>',
  star: '<path d="M12 3.6l2.5 5.2 5.7.8-4.1 4 .9 5.7-5-2.7-5 2.7.9-5.7-4.1-4 5.7-.8L12 3.6z" fill="currentColor" stroke="none"/>',
  list: '<path d="M8 6h12M8 12h12M8 18h12"/><circle cx="4.2" cy="6" r="1.2" fill="currentColor" stroke="none"/><circle cx="4.2" cy="12" r="1.2" fill="currentColor" stroke="none"/><circle cx="4.2" cy="18" r="1.2" fill="currentColor" stroke="none"/>',
  refresh: '<path d="M20 11a8 8 0 0 0-14.8-3M4 4v4h4M4 13a8 8 0 0 0 14.8 3M20 20v-4h-4"/>',
  warning: '<path d="M12 3.8l9.3 16.2H2.7L12 3.8z"/><path d="M12 9v5"/><circle cx="12" cy="17" r="0.9" fill="currentColor" stroke="none"/>',
  calendar: '<rect x="3.5" y="5" width="17" height="16" rx="3"/><path d="M3.5 10h17M8 3v4M16 3v4"/><path d="M8 14h2M14 14h2M8 17.5h2M14 17.5h2"/>',
  settings: '<circle cx="12" cy="12" r="3.1"/><path d="M19.3 14.6a1.7 1.7 0 0 0 .34 1.87l.06.06-2.65 2.65-.06-.06a1.7 1.7 0 0 0-1.87-.34 1.7 1.7 0 0 0-1.03 1.56v.08h-3.75v-.08a1.7 1.7 0 0 0-1.03-1.56 1.7 1.7 0 0 0-1.87.34l-.06.06-2.65-2.65.06-.06a1.7 1.7 0 0 0 .34-1.87 1.7 1.7 0 0 0-1.56-1.03h-.08v-3.75h.08a1.7 1.7 0 0 0 1.56-1.03 1.7 1.7 0 0 0-.34-1.87l-.06-.06 2.65-2.65.06.06a1.7 1.7 0 0 0 1.87.34 1.7 1.7 0 0 0 1.03-1.56v-.08h3.75v.08a1.7 1.7 0 0 0 1.03 1.56 1.7 1.7 0 0 0 1.87-.34l.06-.06 2.65 2.65-.06.06a1.7 1.7 0 0 0-.34 1.87 1.7 1.7 0 0 0 1.56 1.03h.08v3.75h-.08a1.7 1.7 0 0 0-1.56 1.03z"/>',
  info: '<circle cx="12" cy="12" r="9"/><path d="M12 11v6"/><circle cx="12" cy="7.6" r="1" fill="currentColor" stroke="none"/>',
  lock: '<rect x="5" y="10.5" width="14" height="10" rx="2.5"/><path d="M8 10.5V8a4 4 0 0 1 8 0v2.5"/>',
  mail: '<rect x="3" y="5.5" width="18" height="13" rx="2.6"/><path d="M4 7.5l8 6 8-6"/>',
  trash: '<path d="M4 7h16M9 7V4.5h6V7M6.5 7l1 13h9l1-13M10 11v5M14 11v5"/>',
  pin: '<path d="M9 3h6l-1 6 4 4H6l4-4-1-6zM12 13v8"/>',
  more: '<circle cx="5" cy="12" r="1.5" fill="currentColor" stroke="none"/><circle cx="12" cy="12" r="1.5" fill="currentColor" stroke="none"/><circle cx="19" cy="12" r="1.5" fill="currentColor" stroke="none"/>',
  check: '<path d="M5 12.5l4.5 4.5L19 7.5"/>',
  checkCircle: '<circle cx="12" cy="12" r="9.4" fill="currentColor" stroke="none"/><path d="M7.5 12.3l3.1 3.1 6-6.3" stroke="#fff" stroke-width="2.2"/>',
  xCircle: '<circle cx="12" cy="12" r="9.4" fill="currentColor" stroke="none"/><path d="M8.2 8.2l7.6 7.6M15.8 8.2l-7.6 7.6" stroke="#fff" stroke-width="2.2"/>',
  upload: '<path d="M12 16V4M7 9l5-5 5 5M4 16v3a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-3"/>',
  download: '<path d="M12 4v12M7 11l5 5 5-5M4 20h16"/>',
  heart: '<path d="M12 20s-7-4.4-7-9.4A4 4 0 0 1 12 8a4 4 0 0 1 7 2.6C19 15.6 12 20 12 20z"/>',
};

export function ico(name) {
  const inner = SVG_PATHS[name] || '';
  return `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${inner}</svg>`;
}

export const esc = (value) => String(value ?? '')
  .replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
  .replace(/"/g, '&quot;').replace(/'/g, '&#39;');
export const $ = (sel, root = document) => root.querySelector(sel);
export const $$ = (sel, root = document) => Array.from(root.querySelectorAll(sel));

export const round1 = (n) => Math.round(Number(n) * 10) / 10;
export const clamp = (n, min, max) => Math.min(max, Math.max(min, n));
export const pad2 = (n) => String(n).padStart(2, '0');

export function uid(prefix) {
  return `${prefix}${Date.now().toString(36)}${Math.random().toString(36).slice(2, 7)}`;
}
export function shuffle(list) {
  const a = [...list];
  for (let i = a.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1));
    [a[i], a[j]] = [a[j], a[i]];
  }
  return a;
}
export function formatTime(ts) {
  const d = new Date(ts);
  return `${d.getFullYear()}-${pad2(d.getMonth() + 1)}-${pad2(d.getDate())} ${pad2(d.getHours())}:${pad2(d.getMinutes())}:${pad2(d.getSeconds())}`;
}
export function formatDuration(ms) {
  const total = Math.max(0, Math.floor((ms || 0) / 1000));
  if (total < 60) return `${total}秒`;
  const m = Math.floor(total / 60);
  const s = total % 60;
  if (m < 60) return `${m}分${s}秒`;
  return `${Math.floor(m / 60)}小时${m % 60}分`;
}
export function formatDurationShort(ms) {
  const total = Math.max(0, Math.floor((ms || 0) / 1000));
  if (total < 60) return `${total}秒`;
  const m = Math.floor(total / 60);
  const s = total % 60;
  return `${m}:${pad2(s)}`;
}
export function formatSize(bytes) {
  if (bytes == null) return '大小未知';
  if (bytes >= 1024 * 1024) return `${(bytes / 1024 / 1024).toFixed(1)} MB`;
  if (bytes >= 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${bytes} B`;
}
export function formatClock(ms) {
  const total = Math.max(0, Math.ceil(ms / 1000));
  return `${pad2(Math.floor(total / 60))}:${pad2(total % 60)}`;
}
export function displayName(save) {
  return (save.name || '').trim() || formatTime(save.createdAt);
}
export function lettersOf(answers) {
  return [...answers].sort((a, b) => a - b).map(i => String.fromCharCode(65 + i)).join('、');
}

export function defaultState() {
  return {
    onboarded: false,
    settings: {
      autoAdvanceEnabled: true,
      autoAdvanceSeconds: 0.7,
      saveCardShowAccuracy: true,
      saveCardShowTime: false,
      saveCardShowStatus: false,
      saveCardShowProgress: true,
      instantSubmit: false,
      bankUpdateMode: 'silent',
    },
    questionRecords: {},
    quizSaves: [],
    knowledgeSaves: [],
    termSaves: [],
  };
}

export function loadState() {
  const def = defaultState();
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return def;
    const parsed = JSON.parse(raw);
    const settings = { ...def.settings, ...(parsed.settings || {}) };
    // 旧版本的默认停留时间是 3.0 秒。已有设置里正好是这个旧默认值时，一次性迁移到新默认 0.7 秒；用户自定义过的其他值不变。
    if (parsed.settings && !parsed.settings.autoAdvanceDefaultMigrated && Number(settings.autoAdvanceSeconds) === 3) {
      settings.autoAdvanceSeconds = def.settings.autoAdvanceSeconds;
    }
    settings.autoAdvanceDefaultMigrated = true;
    return {
      ...def,
      ...parsed,
      settings,
      questionRecords: parsed.questionRecords && typeof parsed.questionRecords === 'object' ? parsed.questionRecords : {},
      quizSaves: Array.isArray(parsed.quizSaves) ? parsed.quizSaves : [],
      knowledgeSaves: Array.isArray(parsed.knowledgeSaves) ? parsed.knowledgeSaves : [],
      termSaves: Array.isArray(parsed.termSaves) ? parsed.termSaves : [],
    };
  } catch (_) {
    return def;
  }
}

export const state = loadState();

let saveTimer = null;
export function saveState() {
  if (saveTimer) clearTimeout(saveTimer);
  try { localStorage.setItem(STORAGE_KEY, JSON.stringify(state)); } catch (_) { /* quota / private mode */ }
}
export function saveStateSoon() {
  if (saveTimer) clearTimeout(saveTimer);
  saveTimer = setTimeout(() => { saveTimer = null; try { localStorage.setItem(STORAGE_KEY, JSON.stringify(state)); } catch (_) {} }, 300);
}

export function toast(message, ms = 1800) {
  const el = $('#toast');
  if (!el) return;
  el.textContent = message;
  el.classList.add('show');
  clearTimeout(toast._timer);
  toast._timer = setTimeout(() => el.classList.remove('show'), ms);
}

export function showDialog({ title, message = '', body = '', actions = [{ label: '好的', value: 'ok', role: 'cancel' }], dismissible = true, onOpen = null }) {
  return new Promise(resolve => {
    const backdrop = document.createElement('div');
    backdrop.className = 'dialog-backdrop';
    backdrop.innerHTML = `<div class="dialog" role="dialog" aria-modal="true">
      <h2>${esc(title)}</h2>
      ${message ? `<p>${esc(message)}</p>` : ''}
      ${body ? `<div class="dialog-body">${body}</div>` : ''}
      ${actions.length ? `<div class="dialog-actions ${actions.length > 2 ? 'vertical' : ''}">${actions.map((a, i) => `<button type="button" class="dialog-btn ${esc(a.role || '')}" data-i="${i}" ${a.disabled ? 'disabled' : ''}>${esc(a.label)}</button>`).join('')}</div>` : ''}
    </div>`;
    document.body.appendChild(backdrop);
    if (onOpen) { try { onOpen(backdrop); } catch (_) {} }
    let closed = false;
    const close = (value) => {
      if (closed) return;
      closed = true;
      backdrop.remove();
      document.removeEventListener('keydown', onKey);
      resolve(value);
    };
    function onKey(e) { if (e.key === 'Escape' && dismissible) close(null); }
    document.addEventListener('keydown', onKey);
    $$('.dialog-btn', backdrop).forEach(btn => btn.addEventListener('click', () => {
      const a = actions[Number(btn.dataset.i)];
      if (a.onClick) {
        const ret = a.onClick({ backdrop, btn });
        if (ret === false) return;
      }
      close(a.value ?? null);
    }));
    backdrop.addEventListener('click', e => { if (e.target === backdrop && dismissible) close(null); });
  });
}

export function inputDialog({ title, message = '', initial = '', placeholder = '', maxLength = 200, inputMode = 'text', validate = () => true, errorText = '输入无效', okLabel = '保存' }) {
  return new Promise(resolve => {
    const backdrop = document.createElement('div');
    backdrop.className = 'dialog-backdrop';
    backdrop.innerHTML = `<div class="dialog" role="dialog" aria-modal="true">
      <h2>${esc(title)}</h2>
      ${message ? `<p>${esc(message)}</p>` : ''}
      <div class="dialog-body"><input class="field" id="dlg-input" type="text" inputmode="${esc(inputMode)}" placeholder="${esc(placeholder)}" maxlength="${maxLength}" value="${esc(initial)}" autocomplete="off" autofocus></div>
      <div class="dialog-error" id="dlg-error"></div>
      <div class="dialog-actions">
        <button type="button" class="dialog-btn cancel" id="dlg-cancel">取消</button>
        <button type="button" class="dialog-btn primary" id="dlg-save">${esc(okLabel)}</button>
      </div>
    </div>`;
    document.body.appendChild(backdrop);
    const input = $('#dlg-input', backdrop);
    const errorEl = $('#dlg-error', backdrop);
    let closed = false;
    const close = (value) => {
      if (closed) return;
      closed = true;
      backdrop.remove();
      document.removeEventListener('keydown', onKey);
      resolve(value);
    };
    const submit = () => {
      const value = input.value;
      if (!validate(value)) {
        errorEl.textContent = errorText;
        input.focus();
        return;
      }
      close(value);
    };
    function onKey(e) {
      if (e.key === 'Escape') close(null);
      if (e.key === 'Enter') { e.preventDefault(); submit(); }
    }
    document.addEventListener('keydown', onKey);
    $('#dlg-cancel', backdrop).addEventListener('click', () => close(null));
    $('#dlg-save', backdrop).addEventListener('click', submit);
    input.addEventListener('input', () => { errorEl.textContent = ''; });
    backdrop.addEventListener('click', e => { if (e.target === backdrop) close(null); });
    setTimeout(() => { input.focus(); input.select(); }, 50);
  });
}

export function sortSaves(list) {
  return [...list].sort((a, b) => (Number(b.pinned) - Number(a.pinned)) || ((b.updatedAt || 0) - (a.updatedAt || 0)));
}

export function modeTitle(mode) { return MODE_LABEL[mode] || mode; }
