const CACHE_NAME = 'markoking-tv-v72-pwa';
const STATIC_ASSETS = [
    './',
    './index.html',
    './style.css',
    './app.js',
    './manifest.json',
    './icon.png',
    './icon-192.png',
    './icon-512.png'
];

function isValidCacheResponse(url, res) {
    if (!res || !res.ok || res.type === 'opaqueredirect') return false;
    const ct = (res.headers.get('content-type') || '').toLowerCase();
    if (/\.(json|js|css|png|jpg|jpeg|webp)(\?|$)/i.test(url) && ct.includes('text/html')) {
        return false;
    }
    return true;
}

self.addEventListener('install', event => {
    self.skipWaiting();
    event.waitUntil(
        caches.open(CACHE_NAME).then(cache => {
            return Promise.allSettled(STATIC_ASSETS.map(url =>
                fetch(url, { credentials: 'include' }).then(res => {
                    if (isValidCacheResponse(url, res)) {
                        return cache.put(url, res.clone());
                    }
                }).catch(() => {})
            ));
        })
    );
});

self.addEventListener('activate', event => {
    event.waitUntil(
        caches.keys().then(keys => Promise.all(
            keys.filter(k => k !== CACHE_NAME).map(k => caches.delete(k))
        )).then(() => self.clients.claim())
    );
});

self.addEventListener('fetch', event => {
    const req = event.request;
    if (req.method !== 'GET') return;

    const url = req.url;
    if (url.includes('api.php') || url.includes('admin.php') || url.includes('.m3u8') || url.includes('.ts')) {
        return;
    }

    const isAppShell = req.mode === 'navigate' || url.includes('index.html') || url.includes('manifest.json') || url.includes('app.js') || url.includes('style.css');
    if (isAppShell) {
        event.respondWith(
            fetch(req).then(res => {
                if (isValidCacheResponse(url, res)) {
                    const copy = res.clone();
                    caches.open(CACHE_NAME).then(cache => cache.put(req, copy));
                }
                return res;
            }).catch(() => caches.match(req, { ignoreSearch: true }).then(r => r || caches.match('./index.html') || caches.match('./')))
        );
        return;
    }

    event.respondWith(
        caches.match(req, { ignoreSearch: true }).then(cached => cached || fetch(req).then(res => {
            if (isValidCacheResponse(url, res) && url.startsWith(self.location.origin)) {
                const copy = res.clone();
                caches.open(CACHE_NAME).then(cache => cache.put(req, copy));
            }
            return res;
        })).catch(() => caches.match('./index.html') || caches.match('./'))
    );
});
