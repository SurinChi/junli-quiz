// 军理刷题 · 新版（Kotlin/Wasm）Service Worker 模板。
// 由 experimental/mochi-wasm/deploy.mjs 注入缓存名与预缓存清单后输出到仓库根目录 sw.js，请勿直接改根目录 sw.js。
//
// 策略：
//   - 安装：预缓存构建产物、字体、图标与题库（缓存名带构建内容哈希，发版即换新缓存）
//   - 导航请求：缓存优先（秒开、离线可用）；新版发布后由浏览器检查 sw.js 更新并安装新缓存
//   - 题库 JSON：stale-while-revalidate（先用缓存立即响应，后台拉新写回，题库更新下次打开生效）
//   - 其它同源静态资源：缓存优先，未命中再走网络并回填
//   - /legacy/ 路径完全不拦截，交给旧版自己的 SW；?nosw 调试页面直接走网络
const CACHE = 'junli-wasm-d966aa8755';
const PRECACHE = [
  "index.html",
  "app.js",
  "658820f72b4617efb380.wasm",
  "8bffe053a653aa5bd245.wasm",
  "mochi-resources/files/avatars/avatar.png",
  "mochi-resources/files/avatars/chunli.jpg",
  "mochi-resources/files/font/noto_sans.ttf",
  "mochi-resources/files/raw/noto_sans_sc_license.txt",
  "mochi-resources/font/noto_sans_common.ttf",
  "mochi-resources/mochi-icons/LICENSE-lucide.txt",
  "mochi-resources/mochi-icons/lucide-aliases.txt",
  "mochi-resources/mochi-icons/lucide.txt",
  "manifest.webmanifest",
  "assets/favicon.png",
  "assets/icon-192.png",
  "assets/icon-512.png",
  "assets/apple-touch-icon.png",
  "data/questions.json",
  "data/knowledge.json",
  "data/terms.json"
];
const CACHE_PREFIX = 'junli-wasm-';

const abs = (path) => new URL(path, self.registration.scope).href;

self.addEventListener('install', (event) => {
  event.waitUntil((async () => {
    const cache = await caches.open(CACHE);
    await Promise.all(PRECACHE.map(async (path) => {
      const url = abs(path);
      try {
        // wasm 文件名带构建哈希，可以复用 HTTP 缓存；
        // 其余同名文件（index.html / app.js / 字体 / 题库等）必须绕过 HTTP 缓存强制拉最新版：
        // GitHub Pages 的 Cache-Control: max-age=600 会让旧 SW 升级时把旧 app.js（引用已删除的旧 wasm）
        // 缓存进新 SW，导致重新进入时旧 wasm 404、页面一直卡在启动占位。
        const cacheMode = /^[0-9a-f]{20}\.wasm$/.test(path) ? 'default' : 'no-store';
        const response = await fetch(url, { cache: cacheMode });
        if (response && response.ok) await cache.put(url, response);
      } catch (_) {}
    }));
    await self.skipWaiting();
  })());
});

self.addEventListener('activate', (event) => {
  event.waitUntil((async () => {
    const keys = await caches.keys();
    // 只清理新版自己的旧缓存，不动旧版 legacy 的 junli-web-* 缓存
    await Promise.all(
      keys.filter((key) => key.startsWith(CACHE_PREFIX) && key !== CACHE).map((key) => caches.delete(key)),
    );
    await self.clients.claim();
  })());
});

self.addEventListener('fetch', (event) => {
  const request = event.request;
  if (request.method !== 'GET') return;
  const url = new URL(request.url);
  if (url.origin !== self.location.origin) return;
  const scope = new URL(self.registration.scope);
  if (!url.pathname.startsWith(scope.pathname)) return;
  if (url.pathname.startsWith(scope.pathname + 'legacy/')) return;
  if (request.referrer && request.referrer.indexOf('nosw') >= 0) return;

  if (request.mode === 'navigate') {
    event.respondWith((async () => {
      const cache = await caches.open(CACHE);
      const cached = await cache.match(abs('index.html'));
      if (cached) return cached;
      try {
        const response = await fetch(request);
        // 缓存被外部清理（例如旧版 SW 激活时清空所有缓存）后，下次打开会走网络并顺手把入口页补回缓存
        if (response && response.ok) cache.put(abs('index.html'), response.clone()).catch(() => {});
        return response;
      } catch (_) {
        return Response.error();
      }
    })());
    return;
  }

  if (/\/data\/[^/]+\.json$/.test(url.pathname)) {
    const network = fetch(request).then(async (response) => {
      if (response && response.ok) {
        const cache = await caches.open(CACHE);
        await cache.put(request, response.clone());
      }
      return response;
    }).catch(() => null);
    event.waitUntil(network.then(() => undefined));
    event.respondWith((async () => {
      const cache = await caches.open(CACHE);
      const cached = await cache.match(request, { ignoreSearch: true });
      if (cached) return cached;
      const fresh = await network;
      return fresh || Response.error();
    })());
    return;
  }

  event.respondWith((async () => {
    const cache = await caches.open(CACHE);
    const cached = await cache.match(request, { ignoreSearch: true });
    if (cached) return cached;
    try {
      const response = await fetch(request);
      if (response && response.ok && response.type === 'basic') {
        cache.put(request, response.clone()).catch(() => {});
      }
      return response;
    } catch (_) {
      return Response.error();
    }
  })());
});
