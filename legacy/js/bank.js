// 题库云拉取更新（对齐 Android BankRepository.kt）：
// 远端为 Gitee 仓库 surinchi/junli-quiz-data 的 main 分支。题库 JSON 含军事理论内容，
// Gitee raw 会返回 451 且没有 CORS 头，因此统一走 OpenAPI contents 接口（base64，允许跨域）。
// 下载先写入 staged，下次打开时提升为 active 并弹「题库已更新」公告；不触碰答题记录与存档。

import { BANK_VERSION } from './core.js';

const API_CONTENTS = 'https://gitee.com/api/v5/repos/surinchi/junli-quiz-data/contents';
const ACTIVE_KEY = 'junli_bank_active_v1';
const STAGED_KEY = 'junli_bank_staged_v1';
const NOTICE_KEY = 'junli_bank_notice_v1';
const CHECK_AT_KEY = 'junli_bank_check_at_v1';
const CHECK_INTERVAL_MS = 30 * 60 * 1000;
const MAX_FILE_BYTES = 8 * 1024 * 1024;
const VERSION_RE = /^\d+(?:\.\d+)*$/;
const BANK_FILES = ['questions', 'knowledge', 'terms'];

function readJson(key) {
  try {
    const raw = localStorage.getItem(key);
    return raw ? JSON.parse(raw) : null;
  } catch (_) { return null; }
}
function writeJson(key, value) {
  try { localStorage.setItem(key, JSON.stringify(value)); return true; } catch (_) { return false; }
}
function removeKey(key) {
  try { localStorage.removeItem(key); } catch (_) {}
}
function validBank(obj) {
  if (!obj || !VERSION_RE.test(String(obj.version || ''))) return false;
  return BANK_FILES.every(name => Array.isArray(obj[name]) && obj[name].length > 0);
}

export function activeBank() {
  const obj = readJson(ACTIVE_KEY);
  return validBank(obj) ? obj : null;
}
export function currentBankVersion() {
  return activeBank()?.version || BANK_VERSION;
}
export function pendingBankVersion() {
  const obj = readJson(STAGED_KEY);
  return validBank(obj) ? obj.version : null;
}

/** 下次启动时调用：把完整 staged 提升为 active，记录待展示公告。 */
export function promoteStagedBank() {
  const staged = readJson(STAGED_KEY);
  if (!validBank(staged)) { removeKey(STAGED_KEY); return false; }
  if (!writeJson(ACTIVE_KEY, staged)) return false;
  writeJson(NOTICE_KEY, { version: staged.version, notes: staged.notes || '' });
  removeKey(STAGED_KEY);
  return true;
}

export function consumeBankNotice() {
  const notice = readJson(NOTICE_KEY);
  removeKey(NOTICE_KEY);
  return notice && VERSION_RE.test(String(notice.version || '')) ? notice : null;
}

export function compareVersions(a, b) {
  const left = String(a).split('.').map(n => Number(n) || 0);
  const right = String(b).split('.').map(n => Number(n) || 0);
  const count = Math.max(left.length, right.length);
  for (let i = 0; i < count; i++) {
    const diff = (left[i] || 0) - (right[i] || 0);
    if (diff !== 0) return diff < 0 ? -1 : 1;
  }
  return 0;
}

function decodeUtf8Base64(encoded) {
  const binary = atob(String(encoded || '').replace(/[\r\n\s]/g, ''));
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
  return new TextDecoder('utf-8').decode(bytes).replace(/^\uFEFF/, '');
}

async function fetchGiteeText(path) {
  const res = await fetch(`${API_CONTENTS}/${path}?ref=main`, { cache: 'no-store' });
  if (!res.ok) throw new Error(`题库下载 HTTP ${res.status}`);
  const obj = await res.json();
  if (obj.type !== 'file' || obj.encoding !== 'base64') throw new Error('题库接口返回格式不支持');
  if (typeof obj.size === 'number' && obj.size > MAX_FILE_BYTES) throw new Error('题库文件过大');
  return decodeUtf8Base64(obj.content);
}

function parseManifest(text) {
  const obj = JSON.parse(text.replace(/^\uFEFF/, ''));
  const version = String(obj.version || '').trim();
  if (!VERSION_RE.test(version)) throw new Error('题库版本格式无效');
  return { version, notes: String(obj.notes || '').trim() };
}

/**
 * 后台检查并下载到 staged。currentLists 为当前会话正在使用的三份题库数组，
 * 用于保护已有题号/知识点/名词 ID（与 Android 端同一规则）。
 */
export async function checkBankUpdate(currentLists, force = false) {
  // Gitee OpenAPI 对匿名请求有 WAF 频率限制，频繁刷新页面时 30 分钟内只检查一次
  const last = Number(localStorage.getItem(CHECK_AT_KEY) || 0);
  if (!force && Date.now() - last < CHECK_INTERVAL_MS) return null;
  try { localStorage.setItem(CHECK_AT_KEY, String(Date.now())); } catch (_) {}
  const manifest = parseManifest(await fetchGiteeText('version.json'));
  const current = currentBankVersion();
  if (compareVersions(manifest.version, current) <= 0) return null;
  const staged = readJson(STAGED_KEY);
  if (validBank(staged) && compareVersions(manifest.version, staged.version) <= 0) return staged.version;

  const [questionsText, knowledgeText, termsText] = await Promise.all([
    fetchGiteeText('data/questions.json'),
    fetchGiteeText('data/knowledge.json'),
    fetchGiteeText('data/terms.json'),
  ]);
  const parsed = [questionsText, knowledgeText, termsText].map(t => JSON.parse(t.replace(/^\uFEFF/, '')));
  if (parsed.some(list => !Array.isArray(list) || list.length === 0)) throw new Error('远端题库为空或格式不正确');

  for (let i = 0; i < BANK_FILES.length; i++) {
    const ids = parsed[i].map(x => x.id);
    const newIds = new Set(ids);
    if (ids.some(id => id == null) || newIds.size !== ids.length) throw new Error('远端题库存在重复 ID');
    const currentIds = (currentLists[BANK_FILES[i]] || []).map(x => x.id);
    if (!currentIds.every(id => newIds.has(id))) throw new Error('远端题库缺少已有条目 ID，已取消更新以保护答题记录');
  }

  const next = {
    version: manifest.version,
    notes: manifest.notes,
    questions: parsed[0],
    knowledge: parsed[1],
    terms: parsed[2],
  };
  if (!writeJson(STAGED_KEY, next)) throw new Error('本地存储空间不足');
  return manifest.version;
}
