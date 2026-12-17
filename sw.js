const CACHE_PREFIX = 'pokevault-cache-';
const CACHE_NAME = 'pokevault-cache-v1.6.0';
const ASSETS = [
  './',
  './index.html',
  './styles.css',
  './app.js',
  './manifest.json',
  './VERSION',
  './icons/badge-brillante.svg',
  './icons/badge-corona.svg',
  './icons/badge-huevo.svg',
  './icons/badge-mochila.svg',
  './icons/cat-energia.svg',
  './icons/cat-entrenador.svg',
  './icons/cat-pokemon.svg',
  './icons/greatball.svg',
  './icons/icon-192.svg',
  './icons/icon-512.svg',
  './icons/masterball.svg',
  './icons/nav-album.svg',
  './icons/nav-scanner.svg',
  './icons/nav-settings.svg',
  './icons/pokeball.svg',
  './icons/star-fav.svg',
  './icons/stat-euro.svg',
  './icons/stat-hp.svg',
  './icons/type-agua.svg',
  './icons/type-dragon.svg',
  './icons/type-fuego.svg',
  './icons/type-incoloro.svg',
  './icons/type-lucha.svg',
  './icons/type-metalico.svg',
  './icons/type-oscuro.svg',
  './icons/type-planta.svg',
  './icons/type-psiquico.svg',
  './icons/type-rayo.svg',
  './icons/ultraball.svg',
  './icons/nav-pet.svg',
  './pet/pet.js',
  './pet/pet.css',
  './pet/dex.json',
  './pet/mons/index.json'
];

self.addEventListener('install', (event) => {
  event.waitUntil(
    caches.open(CACHE_NAME).then((cache) => cache.addAll(ASSETS))
  );
  self.skipWaiting();
});

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches.keys().then((keys) =>
      Promise.all(
        keys
          .filter((k) => k.startsWith(CACHE_PREFIX) && k !== CACHE_NAME)
          .map((k) => caches.delete(k))
      )
    ).then(() => self.clients.claim())
  );
});

self.addEventListener('message', (event) => {
  if (event.data && event.data.type === 'SKIP_WAITING') {
    self.skipWaiting();
  }
  if (event.data && event.data.type === 'CLEAR_ALL_APP_CACHES') {
    event.waitUntil(
      caches.keys().then((keys) =>
        Promise.all(keys.filter((k) => k.startsWith(CACHE_PREFIX)).map((k) => caches.delete(k)))
      )
    );
  }
});

self.addEventListener('fetch', (event) => {
  if (event.request.method !== 'GET') return;
  const url = new URL(event.request.url);
  if (url.origin !== location.origin) {
    if (url.hostname.includes('jsdelivr.net') || url.hostname.includes('tesseract')) {
      event.respondWith(
        caches.match(event.request).then((cached) => cached || fetch(event.request).then((netRes) => {
          if (netRes && netRes.ok) {
            const copy = netRes.clone();
            caches.open(CACHE_NAME).then((cache) => cache.put(event.request, copy));
          }
          return netRes;
        }))
      );
    }
    return;
  }

  const isDocOrScript =
    event.request.mode === 'navigate' ||
    url.pathname.endsWith('.html') ||
    url.pathname.endsWith('.js') ||
    url.pathname.endsWith('.css') ||
    url.pathname.endsWith('/VERSION');

  if (isDocOrScript) {
    event.respondWith(
      fetch(new Request(event.request, { cache: 'no-store' }))
        .then((networkRes) => {
          if (networkRes && networkRes.ok) {
            const copy = networkRes.clone();
            caches.open(CACHE_NAME).then((cache) => cache.put(event.request, copy));
          }
          return networkRes;
        })
        .catch(() => caches.match(event.request, { ignoreSearch: true }))
    );
    return;
  }

  // Sprites de la mascota: se guardan en caché al usarlos para que funcionen sin conexión
  if (url.pathname.includes('/pet/')) {
    event.respondWith(
      caches.match(event.request).then((cached) => cached || fetch(event.request).then((netRes) => {
        if (netRes && netRes.ok) {
          const copy = netRes.clone();
          caches.open(CACHE_NAME).then((cache) => cache.put(event.request, copy));
        }
        return netRes;
      }))
    );
    return;
  }

  event.respondWith(
    caches.match(event.request).then((cached) => cached || fetch(event.request))
  );
});
