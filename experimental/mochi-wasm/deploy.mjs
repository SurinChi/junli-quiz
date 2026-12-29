#!/usr/bin/env node
// 把 experimental/mochi-wasm 的 wasmJs 生产构建产物部署到仓库根目录，并生成带构建哈希的 sw.js。
//
// 用法（先完成 gradle 构建）：
//   cd experimental/mochi-wasm
//   JAVA_HOME="C:/Program Files/Android/Android Studio/jbr" ./gradlew :app:wasmJsBrowserDistribution
//   node deploy.mjs
//
// 复制范围：index.html、app.js、app.js.LICENSE.txt、*.wasm、mochi-resources/（以及 dist 里若有的 composeResources/）。
// 不触碰仓库根目录的 data/、assets/、legacy/、manifest.webmanifest。
import { createHash } from 'node:crypto';
import { cpSync, existsSync, mkdirSync, readdirSync, readFileSync, rmSync, statSync, writeFileSync } from 'node:fs';
import { dirname, join, posix, relative, resolve, sep } from 'node:path';
import { fileURLToPath } from 'node:url';

const project = dirname(fileURLToPath(import.meta.url));
const repo = resolve(project, '../..');
const dist = join(project, 'app/build/dist/wasmJs/productionExecutable');

if (!existsSync(join(dist, 'index.html'))) {
  console.error(`找不到构建产物：${dist}\n请先运行 ./gradlew :app:wasmJsBrowserDistribution`);
  process.exit(1);
}

const walk = (dir) => {
  const out = [];
  for (const name of readdirSync(dir).sort()) {
    const full = join(dir, name);
    if (statSync(full).isDirectory()) out.push(...walk(full));
    else out.push(full);
  }
  return out;
};
const toPosix = (p) => p.split(sep).join('/');

// 1. 清理并复制根目录产物
const distFiles = readdirSync(dist);
for (const name of readdirSync(repo)) {
  if (name.endsWith('.wasm')) rmSync(join(repo, name));
}
for (const name of ['index.html', 'app.js', 'app.js.LICENSE.txt']) {
  cpSync(join(dist, name), join(repo, name));
}
for (const name of distFiles.filter((n) => n.endsWith('.wasm'))) {
  cpSync(join(dist, name), join(repo, name));
}
const wasmFiles = distFiles.filter((n) => n.endsWith('.wasm')).sort();

// 把本次构建的 wasm 文件名注入 index.html 的首屏提前下载清单（/*__EARLY_WASM__*/ 占位）：
// wasm 从 HTML 解析阶段就开始下载，与 app.js 并行，不用等 app.js 下载解析完才发起请求。
const rootIndex = join(repo, 'index.html');
const indexHtml = readFileSync(rootIndex, 'utf8');
if (indexHtml.includes('/*__EARLY_WASM__*/')) {
  writeFileSync(rootIndex, indexHtml.replace('/*__EARLY_WASM__*/', wasmFiles.map((n) => `'${n}'`).join(', ')), 'utf8');
} else {
  console.warn('index.html 缺少 /*__EARLY_WASM__*/ 占位，跳过 wasm 提前下载注入');
}
// 按文件同步 mochi-resources：覆盖同名文件并删除产物里已不存在的旧文件（避免整目录删除在部分环境被拦截）
const syncDir = (from, to) => {
  const wanted = new Set();
  for (const file of walk(from)) {
    const rel = relative(from, file);
    wanted.add(rel);
    const target = join(to, rel);
    mkdirSync(dirname(target), { recursive: true });
    cpSync(file, target);
  }
  if (!existsSync(to)) return;
  for (const file of walk(to)) {
    if (!wanted.has(relative(to, file))) rmSync(file);
  }
};
syncDir(join(dist, 'mochi-resources'), join(repo, 'mochi-resources'));
if (existsSync(join(dist, 'composeResources'))) {
  syncDir(join(dist, 'composeResources'), join(repo, 'composeResources'));
}

// 2. 生成预缓存清单（相对路径，运行时按 scope 解析）
const precache = [
  'index.html',
  'app.js',
  ...wasmFiles,
  // 头像只在打开菜单抽屉时才用，不进预缓存（首次打开时由运行时缓存按需缓存），减小首访安装体积
  ...walk(join(dist, 'mochi-resources'))
    .map((f) => toPosix(relative(dist, f)))
    .filter((p) => !p.startsWith('mochi-resources/files/avatars/')),
];
// 只预缓存应用运行真正会请求的资源：icon-192 是启动占位图标（离线重开也要显示），
// 其余 PWA 图标（icon-512 / apple-touch-icon）只给浏览器安装或添加到主屏幕时用，不进预缓存。
for (const shared of [
  'manifest.webmanifest',
  'assets/favicon.png',
  'assets/icon-192.png',
  'data/questions.json',
  'data/knowledge.json',
  'data/terms.json',
]) {
  if (existsSync(join(repo, shared))) precache.push(shared);
}

// 3. 用预缓存文件内容 + SW 模板内容计算构建哈希（任一文件或 SW 策略变化都会换新的缓存名）
const template = readFileSync(join(project, 'sw.template.js'), 'utf8');
const hash = createHash('sha256');
let totalBytes = 0;
for (const rel of precache) {
  const file = join(repo, rel);
  const buf = readFileSync(file);
  hash.update(rel).update('\0').update(buf);
  totalBytes += buf.length;
}
hash.update('sw.template.js\0').update(template);
const cacheName = `junli-wasm-${hash.digest('hex').slice(0, 10)}`;

const sw = template
  .replaceAll('__CACHE_NAME__', cacheName)
  .replace('__PRECACHE__', JSON.stringify(precache, null, 2));
writeFileSync(join(repo, 'sw.js'), sw, 'utf8');

console.log(`已部署 ${precache.length} 个预缓存文件，共 ${(totalBytes / 1024 / 1024).toFixed(2)} MiB`);
console.log(`缓存名：${cacheName}`);
console.log(`wasm：${wasmFiles.join(', ')}`);
