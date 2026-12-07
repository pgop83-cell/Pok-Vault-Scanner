const APP_VERSION = 'v1.1.0';
const DB_NAME = 'PokeVaultDeviceDB';
const DB_VERSION = 1;
const STORE_NAME = 'cards';
const USD_TO_EUR = 0.92;

let db = null;
let stream = null;
let currentImageDataUrl = '';
let pendingDeleteTarget = null; // { type: 'single', id } | { type: 'all' }
let activeAlbumPill = 'all'; // 'all' | 'fav'

// 1. Registro Service Worker PWA
if ('serviceWorker' in navigator) {
  window.addEventListener('load', () => {
    navigator.serviceWorker.register('./sw.js').catch(console.error);
  });
}

// 2. Solicitar almacenamiento persistente del navegador para evitar purgas automáticas
async function requestPersistentStorage() {
  const statusEl = document.getElementById('persistStatus');
  if (navigator.storage && navigator.storage.persist) {
    const granted = await navigator.storage.persist();
    statusEl.textContent = granted ? '🔒 Bóveda Blindada' : '🛡️ Álbum Local';
  }
}

// 3. Efecto de sonido suave con Web Audio API (sin archivos externos)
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

// 4. Inicialización de IndexedDB (compatible con v1.0.0 sin perder cartas previas)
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
    req.onsuccess = () => resolve(req.result.sort((a, b) => b.createdAt - a.createdAt));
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

// 5. Gestión de Cámara
async function startCamera() {
  const video = document.getElementById('cameraFeed');
  const preview = document.getElementById('previewImg');
  const guide = document.getElementById('cardGuide');
  const guideLabel = document.getElementById('guideLabel');
  const retakeRow = document.getElementById('retakeRow');

  preview.style.display = 'none';
  video.style.display = 'block';
  guide.style.display = 'block';
  guideLabel.style.display = 'block';
  retakeRow.style.display = 'none';

  try {
    if (stream) {
      stream.getTracks().forEach((t) => t.stop());
    }
    stream = await navigator.mediaDevices.getUserMedia({
      video: { facingMode: { ideal: 'environment' }, width: { ideal: 1280 } },
      audio: false
    });
    video.srcObject = stream;
  } catch (err) {
    guideLabel.textContent = 'Usa el botón Galería para elegir foto';
  }
}

function capturePhoto() {
  const video = document.getElementById('cameraFeed');
  const canvas = document.getElementById('captureCanvas');
  if (!video.videoWidth) return;

  canvas.width = video.videoWidth;
  canvas.height = video.videoHeight;
  const ctx = canvas.getContext('2d');
  ctx.drawImage(video, 0, 0, canvas.width, canvas.height);

  currentImageDataUrl = canvas.toDataURL('image/jpeg', 0.85);
  showCapturedImage(currentImageDataUrl);
}

function showCapturedImage(dataUrl) {
  const video = document.getElementById('cameraFeed');
  const preview = document.getElementById('previewImg');
  const guide = document.getElementById('cardGuide');
  const guideLabel = document.getElementById('guideLabel');
  const retakeRow = document.getElementById('retakeRow');

  preview.src = dataUrl;
  preview.style.display = 'block';
  video.style.display = 'none';
  guide.style.display = 'none';
  guideLabel.style.display = 'none';
  retakeRow.style.display = 'grid';
}

// 6. Búsqueda en Pokémon TCG API y conversión USD -> EUR
async function searchPokemonTCG() {
  const query = document.getElementById('tcgSearchInput').value.trim();
  const status = document.getElementById('tcgStatus');
  const container = document.getElementById('tcgResults');
  if (!query) return;

  status.textContent = 'Buscando cartas en la Pokédex de precios...';
  container.innerHTML = '';

  try {
    const res = await fetch(
      `https://api.pokemontcg.io/v2/cards?q=name:"${encodeURIComponent(query)}"&pageSize=12`
    );
    const data = await res.json();
    const cards = data.data || [];

    if (!cards.length) {
      status.textContent = 'No encontramos ese nombre exacto. Prueba solo con el nombre del Pokémon.';
      return;
    }

    status.textContent = `Toca tu carta (${cards.length} encontradas):`;
    cards.forEach((c) => {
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

      const el = document.createElement('div');
      el.className = 'api-card';
      el.innerHTML = `
        <img src="${c.images.small}" alt="${c.name}" loading="lazy" />
        <div class="name">${c.name}</div>
        <div style="font-size:0.7rem;color:var(--muted)">${c.set.name} (${c.number}/${c.set.printedTotal})</div>
        <div class="price">${eurMarket > 0 ? eurMarket.toFixed(2) + ' €' : 'Sin precio'}</div>
      `;
      el.addEventListener('click', () => {
        document.getElementById('cardName').value = c.name;
        document.getElementById('cardSet').value = c.set.name;
        document.getElementById('cardNumber').value = `${c.number}/${c.set.printedTotal}`;
        document.getElementById('priceMin').value = eurLow;
        document.getElementById('priceMarket').value = eurMarket;
        document.getElementById('priceMax').value = eurHigh;
        if (!currentImageDataUrl && c.images.large) {
          currentImageDataUrl = c.images.large;
          showCapturedImage(currentImageDataUrl);
        }
        showCelebrationToast(`✅ Datos de ${c.name} cargados`);
      });
      container.appendChild(el);
    });
  } catch (err) {
    status.textContent = 'Sin conexión para buscar precios. Puedes escribirlos tú mismo abajo.';
  }
}

// 7. Análisis opcional con Gemini Vision
async function analyzeWithGemini() {
  const apiKey = localStorage.getItem('pokevault_gemini_key');
  if (!apiKey) {
    alert('Pide a un adulto que configure la API Key de Gemini en Ajustes o usa el buscador de arriba.');
    return;
  }
  if (!currentImageDataUrl || !currentImageDataUrl.startsWith('data:image')) {
    alert('Primero haz una foto o elige una imagen de la galería.');
    return;
  }

  const btn = document.getElementById('btnAutoAnalyze');
  btn.textContent = '⏳ Leyendo carta...';
  btn.disabled = true;

  try {
    const base64 = currentImageDataUrl.split(',')[1];
    const prompt = `Analiza esta carta Pokémon y responde ÚNICAMENTE con un JSON válido con las claves:
{"name":"","set":"","number":"","rarity":"","priceMinEur":0,"priceMarketEur":0,"priceMaxEur":0}`;

    const res = await fetch(
      `https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=${encodeURIComponent(apiKey)}`,
      {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          contents: [{
            parts: [
              { text: prompt },
              { inline_data: { mime_type: 'image/jpeg', data: base64 } }
            ]
          }]
        })
      }
    );
    const data = await res.json();
    const raw = data.candidates?.[0]?.content?.parts?.[0]?.text || '';
    const jsonMatch = raw.match(/\{[\s\S]*\}/);
    if (jsonMatch) {
      const parsed = JSON.parse(jsonMatch[0]);
      if (parsed.name) document.getElementById('cardName').value = parsed.name;
      if (parsed.set) document.getElementById('cardSet').value = parsed.set;
      if (parsed.number) document.getElementById('cardNumber').value = parsed.number;
      if (parsed.priceMinEur) document.getElementById('priceMin').value = parsed.priceMinEur;
      if (parsed.priceMarketEur) document.getElementById('priceMarket').value = parsed.priceMarketEur;
      if (parsed.priceMaxEur) document.getElementById('priceMax').value = parsed.priceMaxEur;
      showCelebrationToast('✨ ¡Carta leída con éxito!');
    }
  } catch (err) {
    alert('No se pudo leer la carta automáticamente.');
  } finally {
    btn.textContent = '✨ Leer con IA';
    btn.disabled = false;
  }
}

// 8. Actualizar Insignias de Entrenador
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

// 9. Renderizado del Álbum
async function renderAlbum() {
  const cards = await getAllCards();
  const filterText = document.getElementById('albumFilter').value.trim().toLowerCase();
  const grid = document.getElementById('albumGrid');
  const emptyMsg = document.getElementById('emptyAlbumMsg');

  let totalQty = 0;
  let favCount = 0;
  let totalEur = 0;

  cards.forEach((c) => {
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

  updateTrainerBadges(cards, totalQty);

  const filtered = cards.filter((c) => {
    if (activeAlbumPill === 'fav' && !c.favorite) return false;
    return (
      c.name.toLowerCase().includes(filterText) ||
      (c.set || '').toLowerCase().includes(filterText) ||
      (c.rarity || '').toLowerCase().includes(filterText)
    );
  });

  grid.innerHTML = '';
  emptyMsg.style.display = filtered.length ? 'none' : 'block';

  filtered.forEach((card) => {
    const item = document.createElement('article');
    item.className = `album-item ${card.favorite ? 'is-fav' : ''}`;
    const imgSrc = card.image || './icons/icon-512.svg';
    item.innerHTML = `
      <button type="button" class="fav-star-btn" title="Marcar como favorita">
        ${card.favorite ? '⭐' : '☆'}
      </button>
      <img src="${imgSrc}" alt="${card.name}" loading="lazy" />
      <div class="album-info">
        <div>
          <div class="album-title">${card.name} ${card.qty > 1 ? `(x${card.qty})` : ''}</div>
          <div class="album-meta">${card.set || 'Colección propia'} · ${card.number || '-'}</div>
          <div class="album-meta">${card.rarity}</div>
        </div>
        <div>
          <div class="album-price">${Number(card.priceMarket).toFixed(2)} €</div>
          <button type="button" class="btn-danger delete-card-btn" style="width:100%;margin-top:8px;padding:7px;font-size:0.76rem;">
            Borrar
          </button>
        </div>
      </div>
    `;

    item.querySelector('.fav-star-btn').addEventListener('click', async () => {
      card.favorite = !card.favorite;
      await updateCardInDB(card);
      if (card.favorite) showCelebrationToast(`⭐ ¡${card.name} marcada como favorita!`);
      await renderAlbum();
    });

    item.querySelector('.delete-card-btn').addEventListener('click', () => {
      openDeleteModal({ type: 'single', id: card.id, name: card.name });
    });

    grid.appendChild(item);
  });
}

// 10. Modal de confirmación expresa de borrado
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

// 11. Exportar / Importar Backup JSON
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

// 12. Inicialización
document.addEventListener('DOMContentLoaded', async () => {
  document.getElementById('appVersionBadge').textContent = APP_VERSION;
  await initDB();
  await requestPersistentStorage();
  await startCamera();
  await renderAlbum();

  const savedKey = localStorage.getItem('pokevault_gemini_key');
  if (savedKey) document.getElementById('geminiApiKey').value = savedKey;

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
      if (btn.dataset.tab === 'tab-album') renderAlbum();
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

  document.getElementById('btnCapture').addEventListener('click', capturePhoto);
  document.getElementById('btnRetake').addEventListener('click', () => {
    currentImageDataUrl = '';
    startCamera();
  });

  document.getElementById('fileInput').addEventListener('change', (e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      currentImageDataUrl = reader.result;
      showCapturedImage(currentImageDataUrl);
    };
    reader.readAsDataURL(file);
  });

  document.getElementById('btnTcgSearch').addEventListener('click', searchPokemonTCG);
  document.getElementById('btnAutoAnalyze').addEventListener('click', analyzeWithGemini);

  document.getElementById('cardForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    const card = {
      id: crypto.randomUUID(),
      name: document.getElementById('cardName').value.trim(),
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
    e.target.reset();
    document.getElementById('cardQty').value = 1;
    currentImageDataUrl = '';
    startCamera();
    await renderAlbum();
    playCatchChime();
    showCelebrationToast(`🎉 ¡${card.name} atrapada en tu álbum!`);
  });

  document.getElementById('albumFilter').addEventListener('input', renderAlbum);

  document.getElementById('btnSaveApiKey').addEventListener('click', () => {
    const val = document.getElementById('geminiApiKey').value.trim();
    localStorage.setItem('pokevault_gemini_key', val);
    showCelebrationToast('🔑 API Key guardada en este dispositivo');
  });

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
