const APP_VERSION = 'v1.6.0';
const DB_NAME = 'PokeVaultDeviceDB';
const DB_VERSION = 1;
const STORE_NAME = 'cards';
const USD_TO_EUR = 0.92;

const POKEMON_TYPE_ICON_FILES = {
  'Fuego': './icons/type-fuego.svg',
  'Agua': './icons/type-agua.svg',
  'Planta': './icons/type-planta.svg',
  'Rayo': './icons/type-rayo.svg',
  'Psíquico': './icons/type-psiquico.svg',
  'Lucha': './icons/type-lucha.svg',
  'Oscuro': './icons/type-oscuro.svg',
  'Metálico': './icons/type-metalico.svg',
  'Dragón': './icons/type-dragon.svg',
  'Incoloro': './icons/type-incoloro.svg',
  'Sin tipo': './icons/pokeball.svg'
};

const SUPERTYPE_ICON_FILES = {
  'Pokémon': './icons/cat-pokemon.svg',
  'Entrenador': './icons/cat-entrenador.svg',
  'Energía': './icons/cat-energia.svg'
};

const ALL_CUSTOM_ICONS = [
  { file: 'pokeball.svg', label: 'Poké Ball' },
  { file: 'greatball.svg', label: 'Super Ball' },
  { file: 'ultraball.svg', label: 'Ultra Ball' },
  { file: 'masterball.svg', label: 'Master Ball' },
  { file: 'type-fuego.svg', label: 'Fuego' },
  { file: 'type-agua.svg', label: 'Agua' },
  { file: 'type-planta.svg', label: 'Planta' },
  { file: 'type-rayo.svg', label: 'Rayo' },
  { file: 'type-psiquico.svg', label: 'Psíquico' },
  { file: 'type-lucha.svg', label: 'Lucha' },
  { file: 'type-oscuro.svg', label: 'Oscuro' },
  { file: 'type-metalico.svg', label: 'Metálico' },
  { file: 'type-dragon.svg', label: 'Dragón' },
  { file: 'type-incoloro.svg', label: 'Incoloro' },
  { file: 'cat-pokemon.svg', label: 'Pokémon' },
  { file: 'cat-entrenador.svg', label: 'Entrenador' },
  { file: 'cat-energia.svg', label: 'Energía' },
  { file: 'stat-hp.svg', label: 'Vida PS' },
  { file: 'stat-euro.svg', label: 'Euros' },
  { file: 'star-fav.svg', label: 'Favorita' },
  { file: 'badge-huevo.svg', label: 'Huevo' },
  { file: 'badge-mochila.svg', label: 'Mochila' },
  { file: 'badge-brillante.svg', label: 'Brillante' },
  { file: 'badge-corona.svg', label: 'Corona' }
];

const API_TYPE_MAP = {
  Fire: 'Fuego',
  Water: 'Agua',
  Grass: 'Planta',
  Lightning: 'Rayo',
  Psychic: 'Psíquico',
  Fighting: 'Lucha',
  Darkness: 'Oscuro',
  Metal: 'Metálico',
  Dragon: 'Dragón',
  Colorless: 'Incoloro',
  Fairy: 'Psíquico'
};

const API_SUPERTYPE_MAP = {
  'Pokémon': 'Pokémon',
  'Trainer': 'Entrenador',
  'Energy': 'Energía'
};

let db = null;
let stream = null;
let currentImageDataUrl = '';
let pendingDeleteTarget = null;
let activeAlbumPill = 'all'; // 'all' | 'fav'
let activeGroupMode = 'none'; // 'none' | 'pokemonType' | 'supertype'
let activeSortMode = 'hp-desc'; // 'hp-desc' | 'hp-asc' | 'price-desc' | 'price-asc' | 'recent'
let selectedGroupKeys = new Set();
let swRegistration = null;
let isApplyingUpdate = false;
let latestRemoteVersion = APP_VERSION;

function showUpdateBanner(msg, autoHideMs = 0) {
  const banner = document.getElementById('updateBanner');
  if (!banner) return;
  banner.textContent = msg;
  banner.classList.add('active');
  if (autoHideMs > 0) {
    setTimeout(() => {
      banner.classList.remove('active');
    }, autoHideMs);
  }
}

function hideUpdateBanner() {
  const banner = document.getElementById('updateBanner');
  if (banner) banner.classList.remove('active');
}

function isSameVersion(a, b) {
  return String(a || '').trim().replace(/^v/i, '') === String(b || '').trim().replace(/^v/i, '');
}

async function fetchRemoteVersion() {
  try {
    const res = await fetch(`./VERSION?t=${Date.now()}`, { cache: 'no-store' });
    if (!res.ok) return null;
    const text = (await res.text()).trim();
    return text || null;
  } catch (_) {
    return null;
  }
}

async function purgeOnlyStaleCaches() {
  try {
    if ('caches' in window) {
      const keys = await caches.keys();
      await Promise.all(
        keys
          .filter((k) => k.startsWith('pokevault-') && !k.endsWith(APP_VERSION))
          .map((k) => caches.delete(k))
      );
    }
  } catch (_) {}
}

function triggerSingleReload(targetVersion) {
  if (isApplyingUpdate) return;
  const reloadGuardKey = `pokevault_reloaded_to_${targetVersion}`;
  if (sessionStorage.getItem(reloadGuardKey) === '1') {
    hideUpdateBanner();
    return;
  }
  isApplyingUpdate = true;
  sessionStorage.setItem(reloadGuardKey, '1');
  setTimeout(() => {
    window.location.replace(`${window.location.pathname}?v=${encodeURIComponent(targetVersion)}`);
  }, 500);
}

async function checkRemoteVersionOnLoad() {
  const remoteVer = await fetchRemoteVersion();
  if (!remoteVer) {
    await purgeOnlyStaleCaches();
    return;
  }

  latestRemoteVersion = remoteVer;

  // Si ya estamos ejecutando la última versión, detener cualquier búsqueda o recarga
  if (isSameVersion(remoteVer, APP_VERSION)) {
    sessionStorage.removeItem(`pokevault_reloaded_to_${APP_VERSION}`);
    await purgeOnlyStaleCaches();
    hideUpdateBanner();
    return;
  }

  // Hay una versión remota distinta: limpiar cachés antiguas y recargar una sola vez
  showUpdateBanner(`🚀 Nueva versión ${remoteVer} disponible. Actualizando...`);
  if ('caches' in window) {
    const keys = await caches.keys();
    await Promise.all(keys.map((k) => caches.delete(k)));
  }
  if (swRegistration) {
    try {
      await swRegistration.update();
      if (swRegistration.waiting) {
        swRegistration.waiting.postMessage({ type: 'SKIP_WAITING' });
      }
    } catch (_) {}
  }
  triggerSingleReload(remoteVer);
}

if ('serviceWorker' in navigator) {
  window.addEventListener('load', async () => {
    try {
      swRegistration = await navigator.serviceWorker.register('./sw.js', { updateViaCache: 'none' });
      swRegistration.addEventListener('updatefound', () => {
        const installing = swRegistration.installing;
        if (!installing) return;
        installing.addEventListener('statechange', () => {
          if (installing.state === 'installed' && navigator.serviceWorker.controller) {
            // Solo recargar si realmente la versión remota es distinta a la actual
            if (!isSameVersion(latestRemoteVersion, APP_VERSION)) {
              showUpdateBanner(`✨ Actualizando a ${latestRemoteVersion}...`);
              installing.postMessage({ type: 'SKIP_WAITING' });
              triggerSingleReload(latestRemoteVersion);
            }
          }
        });
      });
      await checkRemoteVersionOnLoad();
    } catch (err) {
      console.error(err);
    }
  });
}

async function requestPersistentStorage() {
  const statusEl = document.getElementById('persistStatus');
  if (navigator.storage && navigator.storage.persist) {
    const granted = await navigator.storage.persist();
    statusEl.querySelector('span').textContent = granted ? 'Bóveda Blindada' : 'Álbum Local';
  }
}

function isSoundEnabled() {
  return localStorage.getItem('pokevault_sound') !== 'off';
}

function playCatchChime() {
  if (!isSoundEnabled()) return;
  try {
    const AudioCtx = window.AudioContext || window.webkitAudioContext;
    const ctx = new AudioCtx();
    const notes = [523.25, 659.25, 783.99, 1046.5];
    notes.forEach((freq, i) => {
      const osc = ctx.createOscillator();
      const gain = ctx.createGain();
      osc.type = 'triangle';
      osc.frequency.value = freq;
      gain.gain.setValueAtTime(0.08, ctx.currentTime + i * 0.09);
      gain.gain.exponentialRampToValueAtTime(0.001, ctx.currentTime + i * 0.09 + 0.25);
      osc.connect(gain);
      gain.connect(ctx.destination);
      osc.start(ctx.currentTime + i * 0.09);
      osc.stop(ctx.currentTime + i * 0.09 + 0.26);
    });
  } catch (_) {}
}

function showCelebrationToast(msg) {
  const toast = document.getElementById('celebrationToast');
  toast.textContent = msg;
  toast.classList.add('show');
  setTimeout(() => toast.classList.remove('show'), 2800);
}

// IndexedDB
function initDB() {
  return new Promise((resolve, reject) => {
    const req = indexedDB.open(DB_NAME, DB_VERSION);
    req.onupgradeneeded = (e) => {
      const database = e.target.result;
      if (!database.objectStoreNames.contains(STORE_NAME)) {
        const store = database.createObjectStore(STORE_NAME, { keyPath: 'id' });
        store.createIndex('createdAt', 'createdAt', { unique: false });
      }
    };
    req.onsuccess = (e) => {
      db = e.target.result;
      resolve(db);
    };
    req.onerror = (e) => reject(e.target.error);
  });
}

function getAllCards() {
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE_NAME, 'readonly');
    const req = tx.objectStore(STORE_NAME).getAll();
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error);
  });
}

function addCardToDB(card) {
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE_NAME, 'readwrite');
    const req = tx.objectStore(STORE_NAME).add(card);
    req.onsuccess = () => resolve();
    req.onerror = () => reject(req.error);
  });
}

function updateCardInDB(card) {
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE_NAME, 'readwrite');
    const req = tx.objectStore(STORE_NAME).put(card);
    req.onsuccess = () => resolve();
    req.onerror = () => reject(req.error);
  });
}

function deleteCardFromDB(id) {
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE_NAME, 'readwrite');
    const req = tx.objectStore(STORE_NAME).delete(id);
    req.onsuccess = () => resolve();
    req.onerror = () => reject(req.error);
  });
}

function clearAllCardsFromDB() {
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE_NAME, 'readwrite');
    const req = tx.objectStore(STORE_NAME).clear();
    req.onsuccess = () => resolve();
    req.onerror = () => reject(req.error);
  });
}

let autoScanEnabled = localStorage.getItem('pokevault_autoscan') !== 'off';
let autoScanLoopTimer = null;
let prevFrameGray = null;
let stableCardFrames = 0;
let isScanningCardNow = false;
let ocrWorkerInstance = null;

function setGuideFeedback(text, detecting = false) {
  const guide = document.getElementById('cardGuide');
  const label = document.getElementById('guideLabel');
  const laser = document.getElementById('scanLaser');
  if (label) label.textContent = text;
  if (guide) guide.classList.toggle('detecting', detecting);
  if (laser) laser.classList.toggle('active', autoScanEnabled && !currentImageDataUrl);
}

function stopAutoScanLoop() {
  if (autoScanLoopTimer) {
    clearInterval(autoScanLoopTimer);
    autoScanLoopTimer = null;
  }
  const laser = document.getElementById('scanLaser');
  if (laser) laser.classList.remove('active');
}

function evaluateGuideFramePresence(video) {
  const probeCanvas = document.createElement('canvas');
  const w = 120;
  const h = 160;
  probeCanvas.width = w;
  probeCanvas.height = h;
  const ctx = probeCanvas.getContext('2d', { willReadFrequently: true });

  const vw = video.videoWidth;
  const vh = video.videoHeight;
  const cropW = Math.floor(vw * 0.64);
  const cropH = Math.min(vh, Math.floor(cropW * (88 / 63)));
  const cropX = Math.floor((vw - cropW) / 2);
  const cropY = Math.floor((vh - cropH) / 2);

  ctx.drawImage(video, cropX, cropY, cropW, cropH, 0, 0, w, h);
  const imgData = ctx.getImageData(0, 0, w, h).data;
  const gray = new Uint8Array(w * h);

  let sum = 0;
  let sumSq = 0;
  let edgeSum = 0;
  let motionSum = 0;

  for (let i = 0, p = 0; i < imgData.length; i += 4, p++) {
    const lum = (imgData[i] * 0.299 + imgData[i + 1] * 0.587 + imgData[i + 2] * 0.114) | 0;
    gray[p] = lum;
    sum += lum;
    sumSq += lum * lum;
    if (prevFrameGray) {
      motionSum += Math.abs(lum - prevFrameGray[p]);
    }
  }

  for (let y = 1; y < h - 1; y++) {
    for (let x = 1; x < w - 1; x++) {
      const idx = y * w + x;
      const gx = Math.abs(gray[idx + 1] - gray[idx - 1]);
      const gy = Math.abs(gray[idx + w] - gray[idx - w]);
      edgeSum += gx + gy;
    }
  }

  const n = w * h;
  const mean = sum / n;
  const variance = sumSq / n - mean * mean;
  const edgeDensity = edgeSum / n;
  const avgMotion = prevFrameGray ? motionSum / n : 99;
  prevFrameGray = gray;

  const hasCardDetail = variance > 650 && edgeDensity > 14 && mean > 30 && mean < 245;
  const isSteady = avgMotion < 12.5;
  return { hasCardDetail, isSteady };
}

function startAutoScanLoop() {
  stopAutoScanLoop();
  prevFrameGray = null;
  stableCardFrames = 0;

  if (!autoScanEnabled) {
    setGuideFeedback('Auto-detección en pausa · Pulsa Foto Manual', false);
    return;
  }

  setGuideFeedback('Encuadra una carta en el marco...', false);

  autoScanLoopTimer = setInterval(() => {
    if (!autoScanEnabled || currentImageDataUrl || isScanningCardNow) return;
    const video = document.getElementById('cameraFeed');
    if (!video || !video.videoWidth || video.readyState < 2) return;

    const { hasCardDetail, isSteady } = evaluateGuideFramePresence(video);
    if (hasCardDetail && isSteady) {
      stableCardFrames = 0;
      isScanningCardNow = true;
      setGuideFeedback('📸 ¡Carta detectada! Capturando...', true);
      stopAutoScanLoop();
      capturePhoto(true);
    } else if (hasCardDetail && !isSteady) {
      setGuideFeedback('✋ Quieto un instante...', true);
    } else {
      setGuideFeedback('Encuadra una carta en el marco...', false);
    }
  }, 360);
}

// Cámara
async function startCamera() {
  const video = document.getElementById('cameraFeed');
  const preview = document.getElementById('previewImg');
  const guide = document.getElementById('cardGuide');
  const guideLabel = document.getElementById('guideLabel');
  
  isScanningCardNow = false;
  preview.style.display = 'none';
  video.style.display = 'block';
  guide.style.display = 'block';
  guideLabel.style.display = 'block';
  guideLabel.textContent = 'Activando cámara...';

  if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
    stopAutoScanLoop();
    guideLabel.textContent = 'Cámara no disponible · Usa Galería';
    return;
  }

  try {
    if (stream) {
      stream.getTracks().forEach((t) => t.stop());
      stream = null;
    }

    try {
      stream = await navigator.mediaDevices.getUserMedia({
        video: { facingMode: { ideal: 'environment' }, width: { ideal: 1280 } },
        audio: false
      });
    } catch (_) {
      stream = await navigator.mediaDevices.getUserMedia({ video: true, audio: false });
    }

    video.srcObject = stream;
    await video.play().catch(() => {});
    startAutoScanLoop();
  } catch (err) {
    stopAutoScanLoop();
    guideLabel.textContent = 'Permite la cámara o usa Galería';
  }
}

function capturePhoto(autoIdentify = false) {
  const video = document.getElementById('cameraFeed');
  const canvas = document.getElementById('captureCanvas');
  if (!video.videoWidth) {
    isScanningCardNow = false;
    return;
  }

  stopAutoScanLoop();
  canvas.width = video.videoWidth;
  canvas.height = video.videoHeight;
  const ctx = canvas.getContext('2d');
  ctx.drawImage(video, 0, 0, canvas.width, canvas.height);

  currentImageDataUrl = canvas.toDataURL('image/jpeg', 0.88);
  showCapturedImage(currentImageDataUrl);

  if (autoIdentify) {
    analyzeCardFree();
  }
}

function openScanResultModal(dataUrl = '') {
  const modal = document.getElementById('scanResultModal');
  const modalImg = document.getElementById('modalCardPreview');
  if (modalImg) {
    modalImg.src = dataUrl || './icons/icon-512.svg';
  }
  if (modal) modal.classList.add('open');
}

function closeScanResultModalAndResume() {
  const modal = document.getElementById('scanResultModal');
  if (modal) modal.classList.remove('open');
  document.getElementById('cardForm').reset();
  document.getElementById('cardQty').value = 1;
  document.getElementById('tcgResults').innerHTML = '';
  document.getElementById('tcgSearchInput').value = '';
  currentImageDataUrl = '';
  startCamera();
}

function showCapturedImage(dataUrl) {
  const video = document.getElementById('cameraFeed');
  const preview = document.getElementById('previewImg');
  const guide = document.getElementById('cardGuide');
  const guideLabel = document.getElementById('guideLabel');

  stopAutoScanLoop();
  preview.src = dataUrl;
  preview.style.display = 'block';
  video.style.display = 'none';
  guide.style.display = 'none';
  guideLabel.style.display = 'none';
  openScanResultModal(dataUrl);
}

function applyTcgCardToForm(c, silentToast = false) {
  const prices = c.tcgplayer?.prices || {};
  const priceObj =
    prices.holofoil ||
    prices.reverseHolofoil ||
    prices.normal ||
    prices['1stEditionHolofoil'] ||
    Object.values(prices)[0] ||
    {};

  const eurMarket = priceObj.market ? +(priceObj.market * USD_TO_EUR).toFixed(2) : 0;
  const eurLow = priceObj.low ? +(priceObj.low * USD_TO_EUR).toFixed(2) : eurMarket;
  const eurHigh = priceObj.high ? +(priceObj.high * USD_TO_EUR).toFixed(2) : eurMarket;

  const mappedSuper = API_SUPERTYPE_MAP[c.supertype] || 'Pokémon';
  const rawType = Array.isArray(c.types) && c.types.length ? c.types[0] : '';
  const mappedPokeType = mappedSuper === 'Pokémon'
    ? (API_TYPE_MAP[rawType] || 'Incoloro')
    : 'Sin tipo';
  const hpVal = parseInt(c.hp, 10) || 0;

  document.getElementById('cardName').value = c.name;
  document.getElementById('cardSupertype').value = mappedSuper;
  document.getElementById('cardPokemonType').value = mappedPokeType;
  document.getElementById('cardHp').value = hpVal || '';
  document.getElementById('cardSet').value = c.set.name;
  document.getElementById('cardNumber').value = `${c.number}/${c.set.printedTotal}`;
  document.getElementById('priceMin').value = eurLow;
  document.getElementById('priceMarket').value = eurMarket;
  document.getElementById('priceMax').value = eurHigh;

  if (!currentImageDataUrl && c.images?.large) {
    currentImageDataUrl = c.images.large;
    showCapturedImage(currentImageDataUrl);
  }
  if (!silentToast) {
    showCelebrationToast(`✅ ${c.name} (${hpVal ? hpVal + ' PS · ' : ''}${mappedPokeType}) detectada`);
  }
}

async function fetchJsonWithTimeout(url, timeoutMs = 6500) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  try {
    const res = await fetch(url, { signal: controller.signal });
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    return await res.json();
  } finally {
    clearTimeout(timer);
  }
}

async function queryPokemonTcgApi(nameQuery, extraQuery = '', pageSize = 36) {
  const parts = [];
  if (nameQuery) parts.push(`name:"${nameQuery}"`);
  if (extraQuery) parts.push(extraQuery);
  if (!parts.length) return [];
  const data = await fetchJsonWithTimeout(
    `https://api.pokemontcg.io/v2/cards?q=${encodeURIComponent(parts.join(' '))}&pageSize=${pageSize}`,
    6500
  );
  return data.data || [];
}

async function queryTcgdexFallback(nameQuery) {
  // Respaldo gratuito TCGdex (ES/EN) si Pokémon TCG API tarda o responde vacío
  const baseName = nameQuery.replace(/\b(VMAX|VSTAR|V|GX|EX|ex)\b/gi, '').trim() || nameQuery;
  for (const lang of ['es', 'en']) {
    try {
      const list = await fetchJsonWithTimeout(
        `https://api.tcgdex.net/v2/${lang}/cards?name=${encodeURIComponent(baseName)}`,
        5000
      );
      if (Array.isArray(list) && list.length > 0) {
        const detailed = await Promise.all(
          list.slice(0, 8).map(async (item) => {
            try {
              const full = await fetchJsonWithTimeout(
                `https://api.tcgdex.net/v2/${lang}/cards/${encodeURIComponent(item.id)}`,
                4500
              );
              const rawType = Array.isArray(full.types) && full.types.length ? full.types[0] : '';
              const esTypeToEn = {
                'Fuego': 'Fire', 'Agua': 'Water', 'Planta': 'Grass', 'Rayo': 'Lightning',
                'Psíquico': 'Psychic', 'Lucha': 'Fighting', 'Oscuro': 'Darkness',
                'Metálico': 'Metal', 'Dragón': 'Dragon', 'Incoloro': 'Colorless'
              };
              return {
                name: full.name || item.name,
                supertype: full.category === 'Trainer' || full.category === 'Entrenador' ? 'Trainer' : (full.category === 'Energy' || full.category === 'Energía' ? 'Energy' : 'Pokémon'),
                types: rawType ? [esTypeToEn[rawType] || rawType] : [],
                hp: full.hp || '',
                set: { name: full.set?.name || 'TCGdex', printedTotal: full.set?.cardCount?.official || '' },
                number: full.localId || '',
                images: {
                  small: full.image ? `${full.image}/low.webp` : './icons/icon-192.svg',
                  large: full.image ? `${full.image}/high.webp` : './icons/icon-512.svg'
                },
                tcgplayer: {}
              };
            } catch (_) {
              return null;
            }
          })
        );
        const valid = detailed.filter(Boolean);
        if (valid.length) return valid;
      }
    } catch (_) {}
  }
  return [];
}

// ===== Emparejamiento inteligente de la carta escaneada =====
// Combina nombre, número de colección (ej. 025/198), PS, colección y parecido de la ilustración
// para elegir sola la carta correcta y mostrar opciones solo cuando hay dudas.

function normalizeCardNumber(value) {
  const s = String(value || '').toUpperCase().replace(/\s+/g, '');
  return s.replace(/^([A-Z]*)0+(\d)/, '$1$2');
}

function parseCollectorNumber(rawText) {
  if (!rawText) return null;
  const text = String(rawText).toUpperCase().replace(/[\\|]/g, '/');
  const re = /([A-Z]{0,3}\d{1,3})\s*\/\s*([A-Z]{0,3}\d{2,3})/g;
  let m;
  while ((m = re.exec(text)) !== null) {
    const number = normalizeCardNumber(m[1]);
    const total = normalizeCardNumber(m[2]);
    const totalDigits = parseInt(total.replace(/\D/g, ''), 10) || 0;
    const numberDigits = parseInt(number.replace(/\D/g, ''), 10) || 0;
    if (totalDigits < 5 || totalDigits > 400 || numberDigits < 1) continue;
    // Las secretas superan el total, pero nunca por más del doble
    if (numberDigits > totalDigits * 2 + 10) continue;
    return { number, total };
  }
  return null;
}

function baseCardName(name) {
  return String(name || '')
    .toLowerCase()
    .normalize('NFD').replace(/[\u0300-\u036f]/g, '')
    .replace(/[^a-z0-9\s-]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
}

function nameSimilarity(a, b) {
  const x = baseCardName(a);
  const y = baseCardName(b);
  if (!x || !y) return 0;
  if (x === y) return 1;
  const dist = levenshteinDistance(x, y);
  return Math.max(0, 1 - dist / Math.max(x.length, y.length));
}

function loadImageForPixels(src, timeoutMs = 3500) {
  return new Promise((resolve) => {
    if (!src) return resolve(null);
    const img = new Image();
    if (!src.startsWith('data:')) img.crossOrigin = 'anonymous';
    const timer = setTimeout(() => resolve(null), timeoutMs);
    img.onload = () => { clearTimeout(timer); resolve(img); };
    img.onerror = () => { clearTimeout(timer); resolve(null); };
    img.src = src;
  });
}

// Huella de la ilustración: zona del dibujo (parte superior central de la carta)
function computeArtSignature(img) {
  try {
    const w = img.naturalWidth || img.width;
    const h = img.naturalHeight || img.height;
    if (!w || !h) return null;
    const sx = w * 0.09, sy = h * 0.11, sw = w * 0.82, sh = h * 0.38;

    const hc = document.createElement('canvas');
    hc.width = 9; hc.height = 8;
    const hctx = hc.getContext('2d', { willReadFrequently: true });
    hctx.filter = 'grayscale(1)';
    hctx.drawImage(img, sx, sy, sw, sh, 0, 0, 9, 8);
    const g = hctx.getImageData(0, 0, 9, 8).data;
    const bits = [];
    for (let y = 0; y < 8; y++) {
      for (let x = 0; x < 8; x++) {
        const i = (y * 9 + x) * 4;
        bits.push(g[i] > g[i + 4] ? 1 : 0);
      }
    }

    const cc = document.createElement('canvas');
    cc.width = 4; cc.height = 4;
    const cctx = cc.getContext('2d', { willReadFrequently: true });
    cctx.drawImage(img, sx, sy, sw, sh, 0, 0, 4, 4);
    const c = cctx.getImageData(0, 0, 4, 4).data;
    // Normalizar por el brillo medio para tolerar la luz de la cámara
    let sum = 0;
    for (let i = 0; i < c.length; i += 4) sum += c[i] + c[i + 1] + c[i + 2];
    const mean = sum / (16 * 3) || 1;
    const colors = [];
    for (let i = 0; i < c.length; i += 4) colors.push(c[i] / mean, c[i + 1] / mean, c[i + 2] / mean);

    return { bits, colors };
  } catch (_) {
    // Imagen sin permisos CORS: no se puede comparar, se ignora
    return null;
  }
}

function compareArtSignatures(a, b) {
  if (!a || !b) return null;
  let ham = 0;
  for (let i = 0; i < 64; i++) if (a.bits[i] !== b.bits[i]) ham++;
  const hashSim = 1 - ham / 64;
  let diff = 0;
  for (let i = 0; i < a.colors.length; i++) diff += Math.abs(a.colors[i] - b.colors[i]);
  const colorSim = Math.max(0, 1 - (diff / a.colors.length) * 1.6);
  return hashSim * 0.6 + colorSim * 0.4;
}

function scoreCandidateText(c, hints) {
  let score = 0;
  const info = {};

  if (hints.number) {
    info.numberMatch = normalizeCardNumber(c.number) === hints.number;
    score += info.numberMatch ? 50 : -10;
  }
  if (hints.total) {
    const t = normalizeCardNumber(c.set?.printedTotal);
    info.totalMatch = !!t && t === hints.total;
    if (info.totalMatch) score += 20;
  }
  if (hints.hp) {
    const hp = parseInt(c.hp, 10) || 0;
    if (hp === hints.hp) score += 20;
    else if (hp) score -= 15;
  }
  if (hints.name) {
    score += Math.round(nameSimilarity(c.name, hints.name) * 20);
  }
  if (hints.setName && c.set?.name) {
    const sim = nameSimilarity(c.set.name, hints.setName);
    if (sim >= 0.75) score += 20;
  }
  if (hints.supertype) {
    const mapped = API_SUPERTYPE_MAP[c.supertype] || c.supertype;
    if (mapped && mapped !== hints.supertype) score -= 10;
  }
  return { score, info };
}

async function rankCandidates(cards, hints) {
  const ranked = cards.map((c) => {
    const { score, info } = scoreCandidateText(c, hints);
    return { card: c, score, textScore: score, info, visual: null };
  });
  ranked.sort((a, b) => b.score - a.score);

  // Comparar la ilustración con las mejores candidatas (si hay más de una)
  if (hints.cardImage && ranked.length > 1) {
    const capturedImg = await loadImageForPixels(hints.cardImage);
    const capturedSig = capturedImg ? computeArtSignature(capturedImg) : null;
    if (capturedSig) {
      const top = ranked.slice(0, 12);
      await Promise.all(top.map(async (r) => {
        const img = await loadImageForPixels(r.card.images?.small);
        const sim = img ? compareArtSignatures(capturedSig, computeArtSignature(img)) : null;
        if (sim !== null) {
          r.visual = sim;
          r.score += Math.round(Math.max(0, Math.min(1, (sim - 0.55) / 0.35)) * 30);
        }
      }));
      ranked.sort((a, b) => b.score - a.score);
    }
  }
  return ranked;
}

function isConfidentMatch(ranked, hints) {
  if (!ranked.length) return false;
  const top = ranked[0];
  if (ranked.length === 1) return top.score >= 15 || !!top.info.numberMatch;
  const margin = top.score - ranked[1].score;
  if (top.info.numberMatch && top.info.totalMatch && margin >= 10) return true;
  return top.score >= 50 && margin >= 15;
}

async function fetchScanCandidates(name, hints) {
  const requests = [];
  if (name) requests.push(queryPokemonTcgApi(name, '', 40));
  if (name && hints.number) requests.push(queryPokemonTcgApi(name, `number:"${hints.number}"`, 20));
  if (hints.number && hints.total && /^\d+$/.test(hints.total)) {
    requests.push(queryPokemonTcgApi('', `number:"${hints.number}" set.printedTotal:${hints.total}`, 20));
  }
  const results = await Promise.allSettled(requests);
  if (results.length && results.every((r) => r.status === 'rejected')) {
    throw results[0].reason;
  }
  const byId = new Map();
  results.forEach((r) => {
    if (r.status === 'fulfilled') r.value.forEach((c) => byId.set(c.id || `${c.name}-${c.set?.name}-${c.number}`, c));
  });
  return [...byId.values()];
}

function renderCandidateList(container, rankedOrCards, onPick, priced = true) {
  container.innerHTML = '';
  rankedOrCards.forEach((entry, idx) => {
    const c = entry.card || entry;
    const prices = c.tcgplayer?.prices || {};
    const priceObj =
      prices.holofoil ||
      prices.reverseHolofoil ||
      prices.normal ||
      prices['1stEditionHolofoil'] ||
      Object.values(prices)[0] ||
      {};
    const eurMarket = priceObj.market ? +(priceObj.market * USD_TO_EUR).toFixed(2) : 0;
    const hpVal = parseInt(c.hp, 10) || 0;
    const numberTxt = c.number ? ` · Nº ${c.number}${c.set?.printedTotal ? '/' + c.set.printedTotal : ''}` : '';

    const el = document.createElement('div');
    el.className = `api-card${entry.card && idx === 0 ? ' is-best' : ''}`;
    el.innerHTML = `
      ${entry.card && idx === 0 ? '<div class="best-tag">⭐ Más probable</div>' : ''}
      <img src="${c.images.small}" alt="${c.name}" loading="lazy" />
      <div class="name">${c.name}</div>
      <div style="font-size:0.7rem;color:var(--muted)">${hpVal ? `${hpVal} PS · ` : ''}${c.set.name}${numberTxt}</div>
      <div class="price">${priced && eurMarket > 0 ? eurMarket.toFixed(2) + ' €' : 'Sin precio'}</div>
    `;
    el.addEventListener('click', () => {
      container.querySelectorAll('.api-card.selected').forEach((n) => n.classList.remove('selected'));
      el.classList.add('selected');
      onPick(c);
    });
    container.appendChild(el);
  });
}

// Búsqueda Pokémon TCG gratuita (Pokémon TCG API + respaldo TCGdex)
// hints = null → búsqueda manual (muestra todas las opciones)
// hints = { name, hp, number, total, setName, supertype, cardImage } → escaneo (elige sola si está clara)
async function searchPokemonTCG(customQuery = null, hints = null) {
  const inputEl = document.getElementById('tcgSearchInput');
  const query = (customQuery !== null ? customQuery : inputEl.value).trim();
  const status = document.getElementById('tcgStatus');
  const container = document.getElementById('tcgResults');
  const autoMode = !!hints;
  const h = hints || {};
  if (!query && !(h.number && h.total)) return [];

  if (customQuery !== null && query) inputEl.value = query;
  status.textContent = query
    ? `Buscando "${query}" en la Pokédex...`
    : `Buscando la carta nº ${h.number}/${h.total}...`;
  container.innerHTML = '';
  container.classList.remove('collapsed');

  let cards = [];
  let fromTcgdex = false;
  let apiFailed = false;
  try {
    cards = autoMode ? await fetchScanCandidates(query, h) : await queryPokemonTcgApi(query);

    if (!cards.length && query.includes(' ')) {
      const firstWord = query.split(/\s+/)[0];
      if (firstWord.length >= 3) {
        try {
          cards = await queryPokemonTcgApi('', `name:"${firstWord}*"`, 24);
        } catch (_) {}
      }
    }
  } catch (_) {
    apiFailed = true;
  }

  if (!cards.length && query) {
    cards = await queryTcgdexFallback(query);
    fromTcgdex = cards.length > 0;
  }

  if (!cards.length) {
    if (apiFailed) {
      status.textContent = navigator.onLine
        ? 'El servidor de cartas tardó en responder. Pulsa Buscar de nuevo o escríbelo.'
        : 'Sin conexión a internet. Escribe el nombre y el valor en euros tú mismo abajo.';
    } else {
      status.textContent = `No encontramos "${query || h.number + '/' + h.total}". Escribe un nombre válido (ej. Charizard, Pikachu) y pulsa Buscar.`;
    }
    return [];
  }

  if (!autoMode) {
    status.textContent = `Toca tu carta (${cards.length} encontradas):`;
    renderCandidateList(container, cards, (c) => applyTcgCardToForm(c, false), !fromTcgdex);
    return cards;
  }

  status.textContent = '🔎 Comparando número, PS e ilustración...';
  const ranked = await rankCandidates(cards, { ...h, name: h.name || query });
  const best = ranked[0].card;
  const confident = isConfidentMatch(ranked, h);

  renderCandidateList(container, ranked, (c) => applyTcgCardToForm(c, false), !fromTcgdex);
  container.firstElementChild?.classList.add('selected');
  applyTcgCardToForm(best, !confident);

  const numberTxt = best.number ? ` · Nº ${best.number}${best.set?.printedTotal ? '/' + best.set.printedTotal : ''}` : '';
  if (confident) {
    container.classList.add('collapsed');
    status.innerHTML = '';
    const msg = document.createElement('div');
    msg.textContent = `✅ ${best.name} · ${best.set?.name || ''}${numberTxt}`;
    status.appendChild(msg);
    if (ranked.length > 1) {
      const btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'btn-link-alt';
      btn.textContent = `¿No es esta? Ver otras ${ranked.length - 1}`;
      btn.addEventListener('click', () => {
        container.classList.remove('collapsed');
        btn.remove();
      });
      status.appendChild(btn);
    }
  } else {
    status.textContent = `🤔 Hay varias parecidas. He marcado la más probable; toca la tuya si es otra (${ranked.length}):`;
  }
  return ranked.map((r) => r.card);
}

const KNOWN_POKEMON_NAMES = [
  'Pikachu', 'Charizard', 'Blastoise', 'Venusaur', 'Mewtwo', 'Mew', 'Eevee', 'Vaporeon',
  'Jolteon', 'Flareon', 'Espeon', 'Umbreon', 'Leafeon', 'Glaceon', 'Sylveon', 'Lucario',
  'Gengar', 'Rayquaza', 'Gardevoir', 'Greninja', 'Snorlax', 'Dragonite', 'Gyarados',
  'Arcanine', 'Alakazam', 'Machamp', 'Lapras', 'Articuno', 'Zapdos', 'Moltres', 'Lugia',
  'Ho-Oh', 'Celebi', 'Blaziken', 'Sceptile', 'Swampert', 'Metagross', 'Salamence',
  'Latias', 'Latios', 'Kyogre', 'Groudon', 'Dialga', 'Palkia', 'Giratina', 'Arceus',
  'Darkrai', 'Zoroark', 'Reshiram', 'Zekrom', 'Kyurem', 'Sylveon', 'Decidueye',
  'Incineroar', 'Primarina', 'Mimikyu', 'Solgaleo', 'Lunala', 'Necrozma', 'Zacian',
  'Zamazenta', 'Eternatus', 'Cinderace', 'Inteleon', 'Rillaboom', 'Coalossal', 'Corviknight',
  'Dragapult', 'Urshifu', 'Calyrex', 'Koraidon', 'Miraidon', 'Meowscarada', 'Skeledirge',
  'Quaquaval', 'Ceruledge', 'Armarouge', 'Tinkaton', 'Roaring Moon', 'Iron Valiant',
  'Terapagos', 'Ogerpon', 'Bulbasaur', 'Charmander', 'Squirtle', 'Jigglypuff', 'Meowth',
  'Psyduck', 'Growlithe', 'Poliwrath', 'Abra', 'Kadabra', 'Geodude', 'Golem', 'Slowpoke',
  'Magnemite', 'Gastly', 'Haunter', 'Onix', 'Cubone', 'Rhyhorn', 'Chansey', 'Scyther',
  'Electabuzz', 'Magmar', 'Pinsir', 'Tauros', 'Magikarp', 'Ditto', 'Porygon', 'Omanyte',
  'Kabuto', 'Aerodactyl', 'Chikorita', 'Cyndaquil', 'Totodile', 'Togepi', 'Ampharos',
  'Scizor', 'Heracross', 'Houndoom', 'Tyranitar', 'Treecko', 'Torchic', 'Mudkip',
  'Ralts', 'Kirlia', 'Sableye', 'Mawile', 'Aggron', 'Absol', 'Bagon', 'Beldum',
  'Turtwig', 'Chimchar', 'Piplup', 'Staraptor', 'Luxray', 'Garchomp', 'Riolu', 'Weavile',
  'Magnezone', 'Electivire', 'Magmortar', 'Togekiss', 'Gallade', 'Rotom', 'Snivy',
  'Tepig', 'Oshawott', 'Excadrill', 'Chandelure', 'Haxorus', 'Hydreigon', 'Volcarona',
  'Chespin', 'Fennekin', 'Froakie', 'Talonflame', 'Aegislash', 'Goodra', 'Noivern',
  'Rowlet', 'Litten', 'Popplio', 'Lycanroc', 'Toxapex', 'Bewear', 'Kommo-o', 'Grookey',
  'Scorbunny', 'Sobble', 'Toxtricity', 'Grimmsnarl', 'Duraludon', 'Sprigatito', 'Fuecoco',
  'Quaxly', 'Pawmot', 'Gholdengo', 'Baxcalibur', 'Chien-Pao', 'Chi-Yu', 'Ting-Lu', 'Wo-Chien'
];

function levenshteinDistance(a, b) {
  const m = a.length;
  const n = b.length;
  const dp = Array.from({ length: m + 1 }, () => new Array(n + 1).fill(0));
  for (let i = 0; i <= m; i++) dp[i][0] = i;
  for (let j = 0; j <= n; j++) dp[0][j] = j;
  for (let i = 1; i <= m; i++) {
    for (let j = 1; j <= n; j++) {
      const cost = a[i - 1] === b[j - 1] ? 0 : 1;
      dp[i][j] = Math.min(dp[i - 1][j] + 1, dp[i][j - 1] + 1, dp[i - 1][j - 1] + cost);
    }
  }
  return dp[m][n];
}

function matchClosestKnownPokemon(rawCandidate) {
  if (!rawCandidate) return '';
  const suffixMatch = rawCandidate.match(/\b(VMAX|VSTAR|V|GX|EX|ex)\b/i);
  const suffix = suffixMatch ? ` ${suffixMatch[1].toUpperCase()}` : '';
  const base = rawCandidate.replace(/\b(VMAX|VSTAR|V|GX|EX|ex)\b/gi, '').trim();
  if (base.length < 4) return '';

  const lowerBase = base.toLowerCase();
  let bestName = '';
  let bestDist = 99;

  for (const name of KNOWN_POKEMON_NAMES) {
    const lowerKnown = name.toLowerCase();
    if (lowerKnown === lowerBase) {
      return `${name}${suffix}`;
    }
    const dist = levenshteinDistance(lowerBase, lowerKnown);
    const maxAllowed = lowerKnown.length >= 7 ? 2 : 1;
    if (dist <= maxAllowed && dist < bestDist) {
      bestDist = dist;
      bestName = name;
    }
  }

  return bestName ? `${bestName}${suffix}` : '';
}

function extractCardAndTitleCrops(dataUrl) {
  return new Promise((resolve) => {
    const img = new Image();
    img.onload = () => {
      // 1. Extraer la carta dentro del marco guía central (66% ancho, proporción 63/88)
      const cardCanvas = document.createElement('canvas');
      const cardW = Math.floor(img.width * 0.68);
      const cardH = Math.min(img.height, Math.floor(cardW * (88 / 63)));
      const cardX = Math.floor((img.width - cardW) / 2);
      const cardY = Math.floor((img.height - cardH) / 2);
      cardCanvas.width = cardW;
      cardCanvas.height = cardH;
      const cardCtx = cardCanvas.getContext('2d');
      cardCtx.drawImage(img, cardX, cardY, cardW, cardH, 0, 0, cardW, cardH);

      // 2. Franja exclusiva de cabecera de la carta (donde va el nombre y los PS, arriba del todo)
      const headerH = Math.max(60, Math.floor(cardH * 0.16));
      const scale = 3;

      const makeProcessedHeader = (filterCss, invert = false) => {
        const c = document.createElement('canvas');
        c.width = cardW * scale;
        c.height = headerH * scale;
        const ctx = c.getContext('2d');
        ctx.filter = filterCss;
        ctx.drawImage(cardCanvas, 0, 0, cardW, headerH, 0, 0, c.width, c.height);
        if (invert) {
          const id = ctx.getImageData(0, 0, c.width, c.height);
          const d = id.data;
          for (let i = 0; i < d.length; i += 4) {
            d[i] = 255 - d[i];
            d[i + 1] = 255 - d[i + 1];
            d[i + 2] = 255 - d[i + 2];
          }
          ctx.putImageData(id, 0, 0);
        }
        return c.toDataURL('image/png');
      };

      // También preparar recorte de cabecera sobre imagen completa por si la foto viene de Galería ya recortada
      const fullHeader = document.createElement('canvas');
      const fhH = Math.max(60, Math.floor(img.height * 0.16));
      fullHeader.width = img.width * 2;
      fullHeader.height = fhH * 2;
      const fhCtx = fullHeader.getContext('2d');
      fhCtx.filter = 'grayscale(1) contrast(2.1) brightness(0.95)';
      fhCtx.drawImage(img, 0, 0, img.width, fhH, 0, 0, fullHeader.width, fullHeader.height);

      // 3. Franjas inferiores donde va el número de colección (ej. 025/198): esquina izquierda y derecha
      const makeNumberCrop = (source, sw, sh, fromLeft) => {
        const stripH = Math.max(24, Math.floor(sh * 0.085));
        const stripW = Math.floor(sw * 0.5);
        const sx = fromLeft ? 0 : sw - stripW;
        const sy = sh - stripH;
        const c = document.createElement('canvas');
        c.width = stripW * 3;
        c.height = stripH * 3;
        const ctx = c.getContext('2d');
        ctx.filter = 'grayscale(1) contrast(2.2) brightness(1.05)';
        ctx.drawImage(source, sx, sy, stripW, stripH, 0, 0, c.width, c.height);
        return c.toDataURL('image/png');
      };
      const numberVariants = [
        makeNumberCrop(cardCanvas, cardW, cardH, true),
        makeNumberCrop(cardCanvas, cardW, cardH, false),
        makeNumberCrop(img, img.width, img.height, true),
        makeNumberCrop(img, img.width, img.height, false)
      ];

      resolve({
        numberVariants,
        cardDataUrl: cardCanvas.toDataURL('image/jpeg', 0.9),
        variants: [
          makeProcessedHeader('grayscale(1) contrast(2.2) brightness(0.95)', false),
          makeProcessedHeader('grayscale(1) contrast(2.4) brightness(1.15)', true),
          fullHeader.toDataURL('image/png')
        ]
      });
    };
    img.onerror = () => resolve({ cardDataUrl: dataUrl, variants: [dataUrl], numberVariants: [] });
    img.src = dataUrl;
  });
}

function isPlausiblePokemonName(str) {
  if (!str || str.length < 4 || str.length > 22) return false;
  const words = str.split(/\s+/).filter(Boolean);
  if (!words.length || words.length > 2) return false;
  if (words.length >= 2 && words[words.length - 1].length === 1) return false;
  const mainWord = words[0];
  if (mainWord.length < 4 || mainWord.length > 13) return false;
  const vowels = (mainWord.match(/[aeiouáéíóúü]/gi) || []).length;
  if (vowels < 2) return false;
  // Rechazar repeticiones absurdas como "PEE" o "AAA"
  if (/([a-zA-Z])\1\1/.test(mainWord)) return false;
  const hasWeirdMixedCase = words.some((w) => /^[^aeiouáéíóúüAEIOUÁÉÍÓÚÜ]{2,}[a-z]{3,}/.test(w));
  if (hasWeirdMixedCase) return false;
  return true;
}

function parseCardOcrText(rawText) {
  const lines = rawText
    .split(/\r?\n/)
    .map((l) => l.trim())
    .filter((l) => l.length >= 4);

  let detectedHp = 0;
  const hpMatch = rawText.match(/(?:PS|HP)\s*(\d{2,3})|(\d{2,3})\s*(?:PS|HP)/i);
  if (hpMatch) {
    const val = parseInt(hpMatch[1] || hpMatch[2], 10) || 0;
    if (val >= 30 && val <= 990 && val % 10 === 0) {
      detectedHp = val;
    }
  }

  let detectedSupertype = 'Pokémon';
  if (/entrenador|trainer|partidario|objeto|estadio/i.test(rawText)) {
    detectedSupertype = 'Entrenador';
  } else if (/energ[ií]a|energy/i.test(rawText)) {
    detectedSupertype = 'Energía';
  }

  const noiseWords = /^(b[aá]sico|fase\s*[12]|evoluci[oó]n|evoluciona|stage|basic|vmax|vstar|entrenador|trainer|energ[ií]a|ps|hp|debilidad|resistencia|retirada|ataque|da[ñn]o|gigaplacaje|el[eé]ctrico|regla|reglas|gigamax)$/i;
  let candidateName = '';

  for (const line of lines.slice(0, 4)) {
    let cleaned = line
      .replace(/^(?:VMAX|VSTAR|V|GX|EX|vax|vmax|vstar)\s+/i, '')
      .replace(/(?:PS|HP)\s*\d{2,3}/gi, '')
      .replace(/\d{2,3}\s*(?:PS|HP)?/gi, '')
      .replace(/[^A-Za-zÁÉÍÓÚÜÑáéíóúüñ\s\-'.]/g, ' ')
      .replace(/\s+/g, ' ')
      .trim();

    cleaned = cleaned.replace(/^[A-Za-z]{1,2}\s+(?=[A-ZÁÉÍÓÚÜÑ])/, '').trim();
    if (!cleaned || noiseWords.test(cleaned)) continue;

    // Primero intentar emparejar con el diccionario oficial de Pokémon (corrige brillos leves)
    const dictMatch = matchClosestKnownPokemon(cleaned);
    if (dictMatch) {
      candidateName = dictMatch;
      break;
    }

    if (isPlausiblePokemonName(cleaned)) {
      candidateName = cleaned;
      break;
    }
  }

  return { candidateName, detectedHp, detectedSupertype };
}

async function identifyCardWithGoogleVision(cardDataUrl, apiKey) {
  const base64Data = cardDataUrl.split(',')[1];
  if (!base64Data) return null;

  const endpoint = `https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=${encodeURIComponent(apiKey)}`;
  const prompt = [
    'Eres un experto en cartas Pokémon TCG (como Google Lens).',
    'Analiza esta fotografía de una carta Pokémon e identifica exactamente qué carta es.',
    'Responde ÚNICAMENTE con un objeto JSON válido con estas claves exactas:',
    '{"name":"Nombre exacto del Pokémon o carta (ej: Pikachu VMAX)","supertype":"Pokémon | Entrenador | Energía","pokemonType":"Fuego | Agua | Planta | Rayo | Psíquico | Lucha | Oscuro | Metálico | Dragón | Incoloro | Sin tipo","hp":310,"set":"Nombre de la colección si es reconocible o vacío","number":"Número de carta ej TG17/TG30 o vacío","rarity":"Común | Infrecuente | Rara | Rara Holo | Ultra Rara (ex / V / GX) | Ilustración Especial (SIR / Alt Art) | Hiper Rara / Secreta"}'
  ].join(' ');

  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 12000);
  try {
    const res = await fetch(endpoint, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      signal: controller.signal,
      body: JSON.stringify({
        contents: [{
          parts: [
            { text: prompt },
            { inline_data: { mime_type: 'image/jpeg', data: base64Data } }
          ]
        }],
        generationConfig: {
          temperature: 0.1,
          responseMimeType: 'application/json'
        }
      })
    });
    if (!res.ok) return null;
    const data = await res.json();
    const rawText = data?.candidates?.[0]?.content?.parts?.[0]?.text || '';
    const jsonMatch = rawText.match(/\{[\s\S]*\}/);
    if (!jsonMatch) return null;
    return JSON.parse(jsonMatch[0]);
  } catch (_) {
    return null;
  } finally {
    clearTimeout(timer);
  }
}

// Reconocimiento visual inteligente (Google Vision IA si hay clave gratuita + Motor local recortado + Pokédex TCG)
async function readCollectorNumberWithOcr(numberVariants) {
  if (!ocrWorkerInstance || !numberVariants?.length) return null;
  try {
    await ocrWorkerInstance.setParameters({ tessedit_char_whitelist: '0123456789/TGSVH' });
    for (const imgVariant of numberVariants) {
      const result = await ocrWorkerInstance.recognize(imgVariant);
      const found = parseCollectorNumber(result?.data?.text || '');
      if (found) return found;
    }
  } catch (_) {
    // si falla, seguimos sin número
  } finally {
    try { await ocrWorkerInstance.setParameters({ tessedit_char_whitelist: '' }); } catch (_) {}
  }
  return null;
}

async function analyzeCardFree() {
  if (!currentImageDataUrl || !currentImageDataUrl.startsWith('data:image')) {
    isScanningCardNow = false;
    return;
  }

  const btn = document.getElementById('btnAutoAnalyze');
  const status = document.getElementById('tcgStatus');
  if (btn) btn.disabled = true;
  status.textContent = '🧠 Analizando carta visualmente...';

  try {
    const { cardDataUrl, variants, numberVariants } = await extractCardAndTitleCrops(currentImageDataUrl);
    const savedGeminiKey = (localStorage.getItem('pokevault_gemini_key') || '').trim();

    // 1. Si el usuario activó el motor visual de Google (clave gratuita en Ajustes), usarlo primero
    if (savedGeminiKey) {
      status.textContent = '✨ Identificando carta con IA Visual de Google...';
      const visionData = await identifyCardWithGoogleVision(cardDataUrl, savedGeminiKey);
      if (visionData && visionData.name) {
        document.getElementById('cardName').value = visionData.name;
        if (visionData.supertype) document.getElementById('cardSupertype').value = visionData.supertype;
        if (visionData.pokemonType) document.getElementById('cardPokemonType').value = visionData.pokemonType;
        if (visionData.hp) document.getElementById('cardHp').value = parseInt(visionData.hp, 10) || '';
        if (visionData.set) document.getElementById('cardSet').value = visionData.set;
        if (visionData.number) document.getElementById('cardNumber').value = visionData.number;
        if (visionData.rarity) document.getElementById('cardRarity').value = visionData.rarity;
        const numInfo = parseCollectorNumber(visionData.number || '');
        await searchPokemonTCG(visionData.name, {
          name: visionData.name,
          hp: parseInt(visionData.hp, 10) || 0,
          number: numInfo?.number || (visionData.number ? normalizeCardNumber(visionData.number) : ''),
          total: numInfo?.total || '',
          setName: visionData.set || '',
          supertype: visionData.supertype || '',
          cardImage: cardDataUrl
        });
        return;
      }
    }

    // 2. Motor local integrado (sin clave): OCR del título + número de colección + diccionario de Pokémon
    if (!window.Tesseract) {
      await new Promise((resolve, reject) => {
        const s = document.createElement('script');
        s.src = 'https://cdn.jsdelivr.net/npm/tesseract.js@5/dist/tesseract.min.js';
        s.onload = resolve;
        s.onerror = reject;
        document.head.appendChild(s);
      }).catch(() => {});
    }
    if (!window.Tesseract) {
      status.textContent = '⚠️ Sin conexión. Escribe el nombre arriba para buscarla.';
      return;
    }

    if (!ocrWorkerInstance) {
      ocrWorkerInstance = await window.Tesseract.createWorker('eng+spa');
    }

    let parsed = { candidateName: '', detectedHp: 0, detectedSupertype: 'Pokémon' };
    for (const imgVariant of variants) {
      const result = await ocrWorkerInstance.recognize(imgVariant);
      const rawText = result?.data?.text || '';
      const attempt = parseCardOcrText(rawText);
      if (attempt.detectedHp > 0 && !parsed.detectedHp) parsed.detectedHp = attempt.detectedHp;
      if (attempt.detectedSupertype !== 'Pokémon') parsed.detectedSupertype = attempt.detectedSupertype;
      if (attempt.candidateName && !parsed.candidateName) parsed.candidateName = attempt.candidateName;
      if (parsed.candidateName && parsed.detectedHp) break;
    }

    status.textContent = '🔢 Leyendo el número de colección...';
    const numInfo = await readCollectorNumberWithOcr(numberVariants);

    document.getElementById('cardSupertype').value = parsed.detectedSupertype;
    if (parsed.detectedHp > 0) {
      document.getElementById('cardHp').value = parsed.detectedHp;
    }
    if (numInfo) {
      document.getElementById('cardNumber').value = `${numInfo.number}/${numInfo.total}`;
    }

    if (parsed.candidateName || numInfo) {
      if (parsed.candidateName) document.getElementById('cardName').value = parsed.candidateName;
      await searchPokemonTCG(parsed.candidateName || '', {
        name: parsed.candidateName,
        hp: parsed.detectedHp,
        number: numInfo?.number || '',
        total: numInfo?.total || '',
        supertype: parsed.detectedSupertype === 'Pokémon' ? '' : parsed.detectedSupertype,
        cardImage: cardDataUrl
      });
    } else {
      status.textContent = 'Reflejo fuerte en el título. Escribe el nombre arriba o activa la IA Visual en Ajustes.';
    }
  } catch (err) {
    status.textContent = 'No se pudo leer automáticamente. Escribe el nombre arriba.';
  } finally {
    isScanningCardNow = false;
    if (btn) btn.disabled = false;
  }
}

function updateTrainerBadges(cards, totalQty) {
  const hasSpecial = cards.some((c) => {
    const r = (c.rarity || '').toLowerCase();
    return r.includes('holo') || r.includes('ultra') || r.includes('especial') || r.includes('hiper');
  });

  document.getElementById('badge-first').classList.toggle('unlocked', totalQty >= 1);
  document.getElementById('badge-five').classList.toggle('unlocked', totalQty >= 5);
  document.getElementById('badge-holo').classList.toggle('unlocked', hasSpecial);
  document.getElementById('badge-ten').classList.toggle('unlocked', totalQty >= 10);
}

function sortCardsList(list, sortMode) {
  const arr = [...list];
  switch (sortMode) {
    case 'hp-desc':
      return arr.sort((a, b) => (Number(b.hp) || 0) - (Number(a.hp) || 0));
    case 'hp-asc':
      return arr.sort((a, b) => (Number(a.hp) || 0) - (Number(b.hp) || 0));
    case 'price-desc':
      return arr.sort((a, b) => (Number(b.priceMarket) || 0) - (Number(a.priceMarket) || 0));
    case 'price-asc':
      return arr.sort((a, b) => (Number(a.priceMarket) || 0) - (Number(b.priceMarket) || 0));
    case 'recent':
    default:
      return arr.sort((a, b) => (b.createdAt || 0) - (a.createdAt || 0));
  }
}

function getCardGroupKey(card, mode) {
  if (mode === 'pokemonType') return card.pokemonType || 'Sin tipo';
  if (mode === 'supertype') return card.supertype || 'Pokémon';
  return 'Todas';
}

function formatGroupHeaderHtml(key, mode) {
  if (mode === 'pokemonType') {
    const iconUrl = POKEMON_TYPE_ICON_FILES[key] || './icons/pokeball.svg';
    return `<img src="${iconUrl}" class="pk-ico" alt="" /><span>Tipo ${key}</span>`;
  }
  if (mode === 'supertype') {
    const iconUrl = SUPERTYPE_ICON_FILES[key] || './icons/cat-pokemon.svg';
    return `<img src="${iconUrl}" class="pk-ico" alt="" /><span>Cartas de ${key}</span>`;
  }
  return `<img src="./icons/pokeball.svg" class="pk-ico" alt="" /><span>Todas mis Cartas</span>`;
}

function createCardElement(card) {
  const item = document.createElement('article');
  item.className = `album-item ${card.favorite ? 'is-fav' : ''}`;
  const imgSrc = card.image || './icons/icon-512.svg';
  const hpNum = Number(card.hp) || 0;
  const pType = card.pokemonType || 'Sin tipo';
  const sType = card.supertype || 'Pokémon';

  item.innerHTML = `
    ${hpNum > 0 ? `<div class="hp-badge"><img src="./icons/stat-hp.svg" style="width:14px;height:14px;" alt="" /> ${hpNum} PS</div>` : ''}
    <button type="button" class="fav-star-btn" title="Marcar como favorita">
      <img src="./icons/star-fav.svg" style="width:20px;height:20px;opacity:${card.favorite ? '1' : '0.32'};filter:${card.favorite ? 'none' : 'grayscale(1)'};" alt="Favorita" />
    </button>
    <img src="${imgSrc}" class="card-photo" alt="${card.name}" loading="lazy" />
    <div class="album-info">
      <div>
        <div class="album-title">${card.name} ${card.qty > 1 ? `(x${card.qty})` : ''}</div>
        <div class="album-meta">${card.set || 'Colección propia'} · ${card.number || '-'}</div>
        <div class="album-tags">
          <span class="mini-tag"><img src="${SUPERTYPE_ICON_FILES[sType] || './icons/cat-pokemon.svg'}" alt="" />${sType}</span>
          ${pType !== 'Sin tipo' ? `<span class="mini-tag"><img src="${POKEMON_TYPE_ICON_FILES[pType] || './icons/pokeball.svg'}" alt="" />${pType}</span>` : ''}
        </div>
      </div>
      <div>
        <div class="album-price">${Number(card.priceMarket).toFixed(2)} €</div>
        <div class="card-actions-row">
          <button type="button" class="btn-edit-mini">✏️ Editar</button>
          <button type="button" class="btn-del-mini">🗑️ Borrar</button>
        </div>
      </div>
    </div>
  `;

  item.querySelector('.fav-star-btn').addEventListener('click', async () => {
    card.favorite = !card.favorite;
    await updateCardInDB(card);
    if (card.favorite) showCelebrationToast(`⭐ ¡${card.name} marcada como favorita!`);
    await renderAlbum();
  });

  item.querySelector('.btn-edit-mini').addEventListener('click', () => openEditModal(card));
  item.querySelector('.btn-del-mini').addEventListener('click', () => {
    openDeleteModal({ type: 'single', id: card.id, name: card.name });
  });

  return item;
}

async function renderAlbum() {
  const allCards = await getAllCards();
  const filterText = document.getElementById('albumFilter').value.trim().toLowerCase();
  const container = document.getElementById('albumContainer');
  const emptyMsg = document.getElementById('emptyAlbumMsg');
  const groupBox = document.getElementById('groupSelectorBox');
  const chipPool = document.getElementById('groupChipPool');
  const sortLabel = document.getElementById('sortLabel');

  let totalQty = 0;
  let favCount = 0;
  let totalEur = 0;

  allCards.forEach((c) => {
    const q = Number(c.qty) || 1;
    totalQty += q;
    if (c.favorite) favCount++;
    totalEur += (Number(c.priceMarket) || 0) * q;
  });

  document.getElementById('statTotalCards').textContent = totalQty;
  document.getElementById('statFavCards').textContent = favCount;
  document.getElementById('statTotalValue').textContent = totalEur.toLocaleString('es-ES', {
    style: 'currency',
    currency: 'EUR'
  });

  updateTrainerBadges(allCards, totalQty);

  const baseFiltered = allCards.filter((c) => {
    if (activeAlbumPill === 'fav' && !c.favorite) return false;
    return (
      c.name.toLowerCase().includes(filterText) ||
      (c.set || '').toLowerCase().includes(filterText) ||
      (c.rarity || '').toLowerCase().includes(filterText) ||
      (c.pokemonType || '').toLowerCase().includes(filterText) ||
      (c.supertype || '').toLowerCase().includes(filterText)
    );
  });

  container.innerHTML = '';

  if (activeGroupMode === 'none') {
    groupBox.style.display = 'none';
    sortLabel.textContent = '2. Ordenar cartas por:';

    const sorted = sortCardsList(baseFiltered, activeSortMode);
    emptyMsg.style.display = sorted.length ? 'none' : 'block';

    if (sorted.length) {
      const grid = document.createElement('div');
      grid.className = 'album-grid';
      sorted.forEach((c) => grid.appendChild(createCardElement(c)));
      container.appendChild(grid);
    }
    return;
  }

  groupBox.style.display = 'block';
  sortLabel.textContent = '3. Ordenar dentro de cada grupo por:';

  const groupsMap = new Map();
  baseFiltered.forEach((c) => {
    const key = getCardGroupKey(c, activeGroupMode);
    if (!groupsMap.has(key)) groupsMap.set(key, []);
    groupsMap.get(key).push(c);
  });

  chipPool.innerHTML = '';
  const allKeys = Array.from(groupsMap.keys());

  selectedGroupKeys.forEach((k) => {
    if (!groupsMap.has(k)) selectedGroupKeys.delete(k);
  });

  if (allKeys.length > 0) {
    const allChip = document.createElement('button');
    allChip.type = 'button';
    allChip.className = `group-chip ${selectedGroupKeys.size === 0 ? 'selected' : ''}`;
    allChip.textContent = `Todos (${baseFiltered.length})`;
    allChip.addEventListener('click', () => {
      selectedGroupKeys.clear();
      renderAlbum();
    });
    chipPool.appendChild(allChip);

    allKeys.forEach((key) => {
      const count = groupsMap.get(key).length;
      const chip = document.createElement('button');
      chip.type = 'button';
      const isSelected = selectedGroupKeys.has(key);
      chip.className = `group-chip ${isSelected ? 'selected' : ''}`;
      const iconUrl = activeGroupMode === 'pokemonType'
        ? (POKEMON_TYPE_ICON_FILES[key] || './icons/pokeball.svg')
        : (SUPERTYPE_ICON_FILES[key] || './icons/cat-pokemon.svg');
      chip.innerHTML = `<img src="${iconUrl}" style="width:16px;height:16px;" alt="" /><span>${isSelected ? '✓ ' : ''}${key} (${count})</span>`;
      chip.addEventListener('click', () => {
        if (selectedGroupKeys.has(key)) {
          selectedGroupKeys.delete(key);
        } else {
          selectedGroupKeys.add(key);
        }
        renderAlbum();
      });
      chipPool.appendChild(chip);
    });
  }

  const visibleKeys = selectedGroupKeys.size > 0
    ? allKeys.filter((k) => selectedGroupKeys.has(k))
    : allKeys;

  emptyMsg.style.display = visibleKeys.length ? 'none' : 'block';

  visibleKeys.forEach((key) => {
    const groupCards = sortCardsList(groupsMap.get(key), activeSortMode);
    const groupQty = groupCards.reduce((acc, c) => acc + (Number(c.qty) || 1), 0);
    const groupEur = groupCards.reduce((acc, c) => acc + (Number(c.priceMarket) || 0) * (Number(c.qty) || 1), 0);

    const section = document.createElement('section');
    section.className = 'album-group-section';

    const header = document.createElement('div');
    header.className = 'album-group-header';
    header.innerHTML = `
      <div class="album-group-title">${formatGroupHeaderHtml(key, activeGroupMode)}</div>
      <div class="album-group-stats">${groupQty} ${groupQty === 1 ? 'carta' : 'cartas'} · ${groupEur.toFixed(2)} €</div>
    `;

    const grid = document.createElement('div');
    grid.className = 'album-grid';
    groupCards.forEach((c) => grid.appendChild(createCardElement(c)));

    section.appendChild(header);
    section.appendChild(grid);
    container.appendChild(section);
  });
}

function openEditModal(card) {
  document.getElementById('editCardId').value = card.id;
  document.getElementById('editCardName').value = card.name;
  document.getElementById('editCardSupertype').value = card.supertype || 'Pokémon';
  document.getElementById('editCardPokemonType').value = card.pokemonType || 'Incoloro';
  document.getElementById('editCardHp').value = card.hp || '';
  document.getElementById('editCardPrice').value = card.priceMarket || 0;
  document.getElementById('editModal').classList.add('open');
}

function closeEditModal() {
  document.getElementById('editModal').classList.remove('open');
}

function openDeleteModal(target) {
  pendingDeleteTarget = target;
  const modal = document.getElementById('deleteModal');
  const text = document.getElementById('deleteModalText');
  const input = document.getElementById('deleteConfirmInput');

  input.value = '';
  text.innerHTML =
    target.type === 'all'
      ? 'Vas a borrar <strong>TODAS</strong> las cartas de este dispositivo. Escribe <strong>ELIMINAR</strong> para confirmar.'
      : `Vas a borrar <strong>${target.name}</strong> de tu álbum. Escribe <strong>ELIMINAR</strong> para confirmar.`;

  modal.classList.add('open');
  input.focus();
}

function closeDeleteModal() {
  pendingDeleteTarget = null;
  document.getElementById('deleteModal').classList.remove('open');
}

async function confirmDeleteAction() {
  const val = document.getElementById('deleteConfirmInput').value.trim();
  if (val !== 'ELIMINAR' || !pendingDeleteTarget) {
    alert('Debes escribir exactamente ELIMINAR en mayúsculas para confirmar.');
    return;
  }

  if (pendingDeleteTarget.type === 'single') {
    await deleteCardFromDB(pendingDeleteTarget.id);
  } else if (pendingDeleteTarget.type === 'all') {
    await clearAllCardsFromDB();
  }

  closeDeleteModal();
  await renderAlbum();
}

async function exportAlbumJson() {
  const cards = await getAllCards();
  const payload = {
    app: 'PokéVault Scanner',
    version: APP_VERSION,
    exportedAt: new Date().toISOString(),
    cards
  };
  const blob = new Blob([JSON.stringify(payload, null, 2)], { type: 'application/json' });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = `pokevault-album-${APP_VERSION}-${new Date().toISOString().slice(0, 10)}.json`;
  a.click();
  URL.revokeObjectURL(url);
}

async function importAlbumJson(file) {
  try {
    const text = await file.text();
    const parsed = JSON.parse(text);
    const list = Array.isArray(parsed) ? parsed : parsed.cards || [];
    const existing = await getAllCards();
    const existingIds = new Set(existing.map((c) => c.id));

    let added = 0;
    for (const item of list) {
      if (!item.id) item.id = crypto.randomUUID();
      if (!existingIds.has(item.id)) {
        await addCardToDB(item);
        added++;
      }
    }
    showCelebrationToast(`📦 ¡${added} cartas nuevas añadidas!`);
    await renderAlbum();
  } catch (err) {
    alert('Archivo JSON no válido.');
  }
}

function renderCustomIconsShowcase() {
  const box = document.getElementById('iconsShowcase');
  if (!box) return;
  box.innerHTML = '';
  ALL_CUSTOM_ICONS.forEach((ic) => {
    const tile = document.createElement('div');
    tile.className = 'icon-tile';
    tile.innerHTML = `<img src="./icons/${ic.file}" alt="${ic.label}" loading="lazy" /><span>${ic.label}</span>`;
    box.appendChild(tile);
  });
}

document.addEventListener('DOMContentLoaded', async () => {
  document.getElementById('appVersionBadge').textContent = APP_VERSION;
  renderCustomIconsShowcase();
  await initDB();
  await requestPersistentStorage();
  await startCamera();
  await renderAlbum();
  setTimeout(hideUpdateBanner, 3200);

  document.getElementById('btnForceUpdateCheck').addEventListener('click', async () => {
    showUpdateBanner('🔄 Comprobando versión...');
    const remoteVer = await fetchRemoteVersion();
    if (!remoteVer || isSameVersion(remoteVer, APP_VERSION)) {
      await purgeOnlyStaleCaches();
      showUpdateBanner(`✅ Ya tienes la última versión (${APP_VERSION}). No es necesario actualizar.`, 3000);
      return;
    }

    latestRemoteVersion = remoteVer;
    sessionStorage.removeItem(`pokevault_reloaded_to_${remoteVer}`);
    showUpdateBanner(`🚀 Nueva versión ${remoteVer} encontrada. Limpiando caché y cargando...`);
    if ('caches' in window) {
      const keys = await caches.keys();
      await Promise.all(keys.map((k) => caches.delete(k)));
    }
    if (swRegistration) {
      try {
        await swRegistration.update();
        if (swRegistration.waiting) {
          swRegistration.waiting.postMessage({ type: 'SKIP_WAITING' });
        }
      } catch (_) {}
    }
    triggerSingleReload(remoteVer);
  });

  const autoScanBtn = document.getElementById('btnToggleAutoScan');
  if (autoScanBtn) {
    autoScanBtn.classList.toggle('pressed', autoScanEnabled);
    autoScanBtn.textContent = autoScanEnabled ? '⚡ Auto-Escáner: ON' : '⏸️ Auto-Escáner: OFF';
    autoScanBtn.addEventListener('click', () => {
      autoScanEnabled = !autoScanEnabled;
      localStorage.setItem('pokevault_autoscan', autoScanEnabled ? 'on' : 'off');
      autoScanBtn.classList.toggle('pressed', autoScanEnabled);
      autoScanBtn.textContent = autoScanEnabled ? '⚡ Auto-Escáner: ON' : '⏸️ Auto-Escáner: OFF';
      if (autoScanEnabled && !currentImageDataUrl) {
        startAutoScanLoop();
      } else {
        stopAutoScanLoop();
        if (!currentImageDataUrl) setGuideFeedback('Auto-escáner en pausa · Pulsa Foto Manual', false);
      }
    });
  }

  const geminiKeyInput = document.getElementById('geminiApiKeyInput');
  if (geminiKeyInput) {
    geminiKeyInput.value = localStorage.getItem('pokevault_gemini_key') || '';
  }
  document.getElementById('btnSaveGeminiKey')?.addEventListener('click', () => {
    const val = (document.getElementById('geminiApiKeyInput')?.value || '').trim();
    if (!val) {
      alert('Pega primero tu clave de Google AI Studio o pulsa Borrar Clave.');
      return;
    }
    localStorage.setItem('pokevault_gemini_key', val);
    showCelebrationToast('✨ IA Visual de Google activada');
  });
  document.getElementById('btnClearGeminiKey')?.addEventListener('click', () => {
    localStorage.removeItem('pokevault_gemini_key');
    const inp = document.getElementById('geminiApiKeyInput');
    if (inp) inp.value = '';
    showCelebrationToast('🧹 Clave borrada · Modo local activo');
  });

  const soundBtn = document.getElementById('btnToggleSound');
  soundBtn.textContent = isSoundEnabled() ? '🔊 Sonido activado' : '🔇 Sonido silenciado';
  soundBtn.addEventListener('click', () => {
    const next = isSoundEnabled() ? 'off' : 'on';
    localStorage.setItem('pokevault_sound', next);
    soundBtn.textContent = next === 'on' ? '🔊 Sonido activado' : '🔇 Sonido silenciado';
    if (next === 'on') playCatchChime();
  });

  document.querySelectorAll('.nav-btn').forEach((btn) => {
    btn.addEventListener('click', () => {
      document.querySelectorAll('.nav-btn').forEach((b) => b.classList.remove('active'));
      document.querySelectorAll('.tab-panel').forEach((p) => p.classList.remove('active'));
      btn.classList.add('active');
      document.getElementById(btn.dataset.tab).classList.add('active');
      document.body.classList.toggle('scanner-mode', btn.dataset.tab === 'tab-scanner');
      if (btn.dataset.tab === 'tab-album') renderAlbum();
      if (btn.dataset.tab === 'tab-scanner' && !currentImageDataUrl) startAutoScanLoop();
      if (btn.dataset.tab !== 'tab-scanner') stopAutoScanLoop();
    });
  });

  // Botones pulsadores de Agrupación (se queda apretado el seleccionado)
  document.querySelectorAll('.group-mode-grid .tactile-btn').forEach((btn) => {
    btn.addEventListener('click', () => {
      document.querySelectorAll('.group-mode-grid .tactile-btn').forEach((b) => b.classList.remove('pressed'));
      btn.classList.add('pressed');
      activeGroupMode = btn.dataset.group;
      selectedGroupKeys.clear();
      renderAlbum();
    });
  });

  // Botones pulsadores de Ordenación (se queda apretado el seleccionado y el resto sin apretar)
  document.querySelectorAll('#sortBtnGrid .tactile-btn').forEach((btn) => {
    btn.addEventListener('click', () => {
      document.querySelectorAll('#sortBtnGrid .tactile-btn').forEach((b) => b.classList.remove('pressed'));
      btn.classList.add('pressed');
      activeSortMode = btn.dataset.sort;
      renderAlbum();
    });
  });

  document.querySelectorAll('.pill-btn').forEach((pill) => {
    pill.addEventListener('click', () => {
      document.querySelectorAll('.pill-btn').forEach((p) => p.classList.remove('active'));
      pill.classList.add('active');
      activeAlbumPill = pill.dataset.filter;
      renderAlbum();
    });
  });

  document.getElementById('btnCapture').addEventListener('click', () => capturePhoto(true));
  document.getElementById('btnManualEntry').addEventListener('click', () => {
    stopAutoScanLoop();
    document.getElementById('tcgStatus').textContent = 'Escribe el nombre o rellena los datos de la carta:';
    openScanResultModal(currentImageDataUrl);
  });
  document.getElementById('btnScanAnotherModal').addEventListener('click', closeScanResultModalAndResume);
  document.getElementById('btnCloseResultModal').addEventListener('click', closeScanResultModalAndResume);

  document.getElementById('fileInput').addEventListener('change', (e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      currentImageDataUrl = reader.result;
      showCapturedImage(currentImageDataUrl);
      analyzeCardFree();
    };
    reader.readAsDataURL(file);
  });

  document.getElementById('btnTcgSearch').addEventListener('click', () => searchPokemonTCG());
  document.getElementById('tcgSearchInput').addEventListener('keydown', (e) => {
    if (e.key === 'Enter') {
      e.preventDefault();
      searchPokemonTCG();
    }
  });
  document.getElementById('btnClearOcrName').addEventListener('click', () => {
    document.getElementById('tcgSearchInput').value = '';
    document.getElementById('cardName').value = '';
    document.getElementById('tcgResults').innerHTML = '';
    document.getElementById('tcgStatus').textContent = 'Escribe el nombre del Pokémon y pulsa Buscar.';
    document.getElementById('tcgSearchInput').focus();
  });
  document.getElementById('btnAutoAnalyze').addEventListener('click', analyzeCardFree);

  document.getElementById('cardForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    const supertype = document.getElementById('cardSupertype').value;
    const pokeType = supertype === 'Pokémon'
      ? document.getElementById('cardPokemonType').value
      : 'Sin tipo';

    const card = {
      id: crypto.randomUUID(),
      name: document.getElementById('cardName').value.trim(),
      supertype,
      pokemonType: pokeType,
      hp: parseInt(document.getElementById('cardHp').value, 10) || 0,
      set: document.getElementById('cardSet').value.trim(),
      number: document.getElementById('cardNumber').value.trim(),
      rarity: document.getElementById('cardRarity').value,
      condition: document.getElementById('cardCondition').value,
      priceMin: parseFloat(document.getElementById('priceMin').value) || 0,
      priceMarket: parseFloat(document.getElementById('priceMarket').value) || 0,
      priceMax: parseFloat(document.getElementById('priceMax').value) || 0,
      qty: parseInt(document.getElementById('cardQty').value, 10) || 1,
      notes: document.getElementById('cardNotes').value.trim(),
      image: currentImageDataUrl,
      favorite: false,
      createdAt: Date.now()
    };

    await addCardToDB(card);
    if (window.PokePet) window.PokePet.onCardSaved(card);
    closeScanResultModalAndResume();
    await renderAlbum();
    playCatchChime();
    showCelebrationToast(`🎉 ¡${card.name} guardada en tu álbum!`);
  });

  document.getElementById('editCardForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    const id = document.getElementById('editCardId').value;
    const all = await getAllCards();
    const target = all.find((c) => c.id === id);
    if (!target) return;

    const supertype = document.getElementById('editCardSupertype').value;
    target.name = document.getElementById('editCardName').value.trim();
    target.supertype = supertype;
    target.pokemonType = supertype === 'Pokémon'
      ? document.getElementById('editCardPokemonType').value
      : 'Sin tipo';
    target.hp = parseInt(document.getElementById('editCardHp').value, 10) || 0;
    target.priceMarket = parseFloat(document.getElementById('editCardPrice').value) || 0;

    await updateCardInDB(target);
    closeEditModal();
    await renderAlbum();
    showCelebrationToast(`✅ ${target.name} actualizada`);
  });

  document.getElementById('btnCancelEdit').addEventListener('click', closeEditModal);
  document.getElementById('albumFilter').addEventListener('input', renderAlbum);



  document.getElementById('btnExportJson').addEventListener('click', exportAlbumJson);
  document.getElementById('importJsonInput').addEventListener('change', (e) => {
    if (e.target.files?.[0]) importAlbumJson(e.target.files[0]);
  });

  document.getElementById('btnRequestWipeAll').addEventListener('click', () => {
    openDeleteModal({ type: 'all' });
  });
  document.getElementById('btnCancelDelete').addEventListener('click', closeDeleteModal);
  document.getElementById('btnConfirmDelete').addEventListener('click', confirmDeleteAction);
});
