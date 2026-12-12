/* Minimal service worker: makes the app installable and shows a friendly page when the phone is offline.
   It deliberately caches no app pages, API calls, push or UI traffic: orders and stock must always be live. */
const CACHE = 'oda-shell-v1';
const OFFLINE = 'offline.html';

self.addEventListener('install', (event) => {
    event.waitUntil(
        caches.open(CACHE)
            .then((cache) => cache.addAll([OFFLINE, 'icons/icon-192.png']))
            .then(() => self.skipWaiting())
    );
});

self.addEventListener('activate', (event) => {
    event.waitUntil(
        caches.keys()
            .then((keys) => Promise.all(keys.filter((k) => k !== CACHE).map((k) => caches.delete(k))))
            .then(() => self.clients.claim())
    );
});

self.addEventListener('fetch', (event) => {
    const req = event.request;
    if (req.mode !== 'navigate') return;            // everything except page loads goes straight to the network
    event.respondWith(fetch(req).catch(() => caches.match(OFFLINE)));
});