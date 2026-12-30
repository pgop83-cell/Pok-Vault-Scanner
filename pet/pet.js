/*
 * PokéVault · Mascota (modo tamagotchi)
 *
 * Port a JavaScript de TamaPoke, de Quique Tortosa y los colaboradores de TamaPoke
 * https://github.com/socquique/TamaPoke
 * Código original y esta adaptación: CC BY-NC-SA 4.0
 * (https://creativecommons.org/licenses/by-nc-sa/4.0/). Uso personal, no comercial.
 *
 * La lógica del juego (estadísticas, huevos por rareza, evolución, racha, vínculo,
 * medallas, despedidas, minijuego y saco de entrenamiento) sigue los valores de
 * pet.cpp / dex.h de TamaPoke. La pantalla se ha rehecho para el móvil.
 *
 * Sprites: PMD SpriteCollab (CC BY-NC 4.0, https://github.com/PMDCollab/SpriteCollab).
 * Pokémon y sus nombres son © Nintendo / Game Freak / The Pokémon Company.
 */
(() => {
  'use strict';

  // carpeta de este script (sirve igual en la web y dentro del APK)
  const BASE = new URL('.', (document.currentScript && document.currentScript.src) || location.href);
  const asset = (p) => new URL(p, BASE).href;

  const PET_HTML = `
<div class="card-box pet-card">
  <div class="pet-header">
    <div id="petName" class="pet-name">Mascota</div>
    <div class="pet-header-right">
      <span id="petLevel" class="pet-chip"></span>
      <span id="petStreak" class="pet-chip">🔥 0</span>
    </div>
  </div>
  <div class="pet-stage">
    <canvas id="petCanvas" width="720" height="720" aria-label="Tu mascota"></canvas>
    <div id="petBanner" class="pet-banner"></div>
    <div id="petStarter" class="pet-starter">
      <div class="pet-starter-title">¡Elige tu primer compañero!</div>
      <div id="petStarterChoices" class="pet-starter-choices"></div>
    </div>
    <div id="petDialog" class="pet-dialog">
      <div class="pet-dialog-box">
        <p id="petDialogText"></p>
        <div id="petDialogButtons" class="pet-dialog-buttons"></div>
      </div>
    </div>
  </div>
  <div class="pet-bars">
    <div class="pet-bar"><span>🍖 Comida</span><div class="pet-bar-track"><div id="barFood" class="pet-bar-fill"></div></div></div>
    <div class="pet-bar"><span>😊 Alegría</span><div class="pet-bar-track"><div id="barJoy" class="pet-bar-fill"></div></div></div>
    <div class="pet-bar"><span>⚡ Energía</span><div class="pet-bar-track"><div id="barEnergy" class="pet-bar-fill"></div></div></div>
    <div class="pet-bar"><span>🫧 Limpieza</span><div class="pet-bar-track"><div id="barHyg" class="pet-bar-fill"></div></div></div>
    <div id="petStats" class="pet-bond-row"><span id="petBond"></span></div>
  </div>
  <div id="petBerryPick" class="pet-berry-pick">
    <button type="button" data-berry="0">🍓<span>Roja</span></button>
    <button type="button" data-berry="1">🫐<span>Azul</span></button>
    <button type="button" data-berry="2">🍏<span>Verde</span></button>
  </div>
  <div id="petActions" class="pet-actions">
    <button type="button" data-act="berry">🍓<span>Baya</span></button>
    <button type="button" data-act="candy">🍬<span>Chuche</span></button>
    <button type="button" data-act="play">⚽<span>Jugar</span></button>
    <button type="button" data-act="train">🥊<span>Entrenar</span></button>
    <button type="button" data-act="bath">🫧<span>Baño</span></button>
    <button type="button" data-act="sleep">🌙<span>Dormir</span></button>
  </div>
  <p class="pet-hint">Tócalo para acariciarlo · Mantén pulsado para liberarlo · Cada carta que guardes en el álbum le alegra</p>
</div>
<div class="card-box">
  <div class="pet-subtabs">
    <button type="button" class="pet-subtab" data-panel="petPanelFicha">📋 Ficha</button>
    <button type="button" class="pet-subtab" data-panel="petPanelDex">📖 Pokédex</button>
    <button type="button" class="pet-subtab" data-panel="petPanelMedals">🏅 Medallas</button>
  </div>
  <div id="petPanelFicha" class="pet-panel"></div>
  <div id="petPanelDex" class="pet-panel"></div>
  <div id="petPanelMedals" class="pet-panel"></div>
</div>
<p class="pet-credits">
  Basado en <a href="https://github.com/socquique/TamaPoke" target="_blank" rel="noopener">TamaPoke</a> de Quique Tortosa (CC BY-NC-SA 4.0) ·
  Sprites de <a href="https://github.com/PMDCollab/SpriteCollab" target="_blank" rel="noopener">PMD SpriteCollab</a> (CC BY-NC 4.0) ·
  Pokémon © Nintendo / Game Freak. Uso personal, no comercial.
</p>
`;

  // ---------- constantes (pet.h) ----------
  const STORE_KEY = 'pokevault_pet_v1';
  const TICK_MS = 60000;               // 1 tick = 1 minuto real
  const MINUTES_PER_LEVEL = 60;        // +1 nivel por hora
  const EAT_MS = 2500;
  const HEART_MS = 1500;
  const EVOLVE_MS = 5200;
  const CEREMONY_MS = 10000;
  const FAREWELL_AGE_MIN = 3 * 24 * 60;
  const RUNAWAY_TICKS = 60;
  const OFFLINE_CAP_MIN = 14 * 24 * 60;

  const R_COMUN = 1, R_RARO = 2, R_LEGENDARIO = 3;
  const CER_NONE = 0, CER_FAREWELL = 1, CER_RUNAWAY = 2, CER_RELEASE = 3;
  const DEX_EEVEE = 133;
  const CLASSIC_DEX = [1, 4, 7, 25, 133];
  const STARTERS = [1, 4, 7];

  const MEDALS = [
    { bit: 1 << 0, icon: '🔟', name: 'Nivel 10' },
    { bit: 1 << 1, icon: '🥈', name: 'Nivel 25' },
    { bit: 1 << 2, icon: '🥇', name: 'Nivel 50' },
    { bit: 1 << 3, icon: '🍓', name: 'Baya favorita descubierta' },
    { bit: 1 << 4, icon: '🔥', name: 'Racha de 7 días' },
    { bit: 1 << 5, icon: '💞', name: 'Vínculo máximo' },
    { bit: 1 << 6, icon: '🌟', name: 'Forma final' },
    { bit: 1 << 7, icon: '💪', name: 'En forma (sin peso ni descuidos)' }
  ];
  const BERRIES = [
    { emoji: '🍓', name: 'Baya roja', color: '#e8503a' },
    { emoji: '🫐', name: 'Baya azul', color: '#4c7bd9' },
    { emoji: '🍏', name: 'Baya verde', color: '#58b868' }
  ];
  const BIOME_SOIL = ['#7ec07f', '#dcca94', '#4f8a55', '#8a5544', '#a8906a', '#e6eef5'];
  const BIOME_NAMES = ['Pradera', 'Playa', 'Bosque', 'Volcán', 'Montaña', 'Nieve'];
  const RARITY_EGG = {
    [R_COMUN]: { base: '#fbf7ea', spot: '#7ec07f', label: 'Huevo común' },
    [R_RARO]: { base: '#eef4ff', spot: '#4c7bd9', label: '¡Huevo raro!' },
    [R_LEGENDARIO]: { base: '#fff6d8', spot: '#e0a800', label: '✨ ¡Huevo legendario!' }
  };

  // ---------- utilidades ----------
  const rnd = (n) => Math.floor(Math.random() * n);
  const clamp100 = (v) => Math.max(0, Math.min(100, Math.round(v)));
  // progresión offline: baja con suelo (vuelve hambriento, no "muerto")
  const dropTo = (v, d, fl) => (v <= fl ? v : (v - fl > d ? v - d : fl));
  const now = () => Date.now();
  const localDay = (ms) => {
    const d = new Date(ms);
    return Math.floor((ms - d.getTimezoneOffset() * 60000) / 86400000);
  };
  const $ = (id) => document.getElementById(id);

  let DEX = [];          // DEX[n] con n = 1..151
  let SPRITE_INDEX = {}; // metadatos de los atlas
  let S = null;          // estado guardado
  // estado efímero (no se guarda)
  const T = {
    eatUntil: 0, heartUntil: 0, evolveUntil: 0, ceremonyUntil: 0,
    medalUntil: 0, milestoneUntil: 0, newMedal: 0,
    berryColor: 0, mode: 'home', // home | game | train
    petX: 180, targetX: 180, walkUntil: 0, facing: 1, hurtUntil: 0, nextThink: 0,
    hearts: [], sparkles: [], lastFrame: 0, pressTimer: 0, active: false
  };

  function D(n) { return DEX[n] || DEX[0]; }

  // ---------- estado ----------
  function defaultState() {
    return {
      v: 1,
      fullness: 80, joy: 80, energy: 80, hygiene: 100, poops: 0, weight: 0,
      geneAtk: 100, geneDef: 100, geneSpe: 100, trAtk: 0, trDef: 0, trSpe: 0,
      berryKnown: false, shiny: false, ageMinutes: 0,
      speciesId: -1, prevSpeciesId: -1, careMistakes: 0, sleeping: false,
      lastSeen: now(), ceremony: CER_NONE, lastEnd: CER_NONE,
      dexReg: [], dexShiny: [],
      streak: 0, bestStreak: 0, lastCareDay: 0, bond: 0, bondToday: 0, bondDay: 0,
      nick: '', medals: 0, totalMedals: 0, lastMilestone: 0, gameHi: 0, strHi: 0,
      eggTarget: 1, eggShiny: false, eggTaps: 0, mistakeCooldown: 0,
      evoDeclinedLv: 0, farDeclinedAge: 0, starterPick: false,
      neglectTicks: 0, goodTicks: 0
    };
  }

  function save() {
    try { localStorage.setItem(STORE_KEY, JSON.stringify(S)); } catch (_) {}
  }

  function load() {
    try {
      const raw = localStorage.getItem(STORE_KEY);
      if (raw) {
        S = Object.assign(defaultState(), JSON.parse(raw));
        return true;
      }
    } catch (_) {}
    S = defaultState();
    return false;
  }

  // ---------- lógica (pet.cpp) ----------
  const isEgg = () => S.speciesId < 0;
  const level = () => Math.min(999, 1 + Math.floor(S.ageMinutes / MINUTES_PER_LEVEL));
  const lowestStat = () => Math.min(S.fullness, S.joy, S.energy, S.hygiene);
  const isRegistered = (n) => S.dexReg.includes(n);
  const isShinyRegistered = (n) => S.dexShiny.includes(n);
  const registeredCount = () => S.dexReg.length;
  const lovesBerry = (c) => !isEgg() && (S.speciesId % 3) === c;
  const eating = () => T.eatUntil > now();
  const showHeart = () => T.heartUntil > now();
  const evolving = () => T.evolveUntil > now();
  const petName = () => (isEgg() ? 'Huevo' : (S.nick || D(S.speciesId).name));

  function careBonus() {
    const s = Math.min(S.streak, 30);
    return Math.floor(s / 3) + Math.floor(S.bond / 25);
  }

  function lineHasUnregistered(base) {
    let cur = base;
    for (let guard = 0; cur >= 1 && cur <= 151 && guard < 6; guard++) {
      if (!isRegistered(cur)) return true;
      if (cur === DEX_EEVEE) {
        for (let b = 134; b <= 136; b++) if (!isRegistered(b)) return true;
        return false;
      }
      cur = D(cur).evolvesTo;
    }
    return false;
  }

  function pickEggSpecies() {
    if (registeredCount() === 0) return CLASSIC_DEX[rnd(CLASSIC_DEX.length)];
    let tier = R_COMUN;
    if (S.lastEnd !== CER_RUNAWAY) {
      const blessed = S.lastEnd === CER_FAREWELL;
      const rare = (blessed ? 45 : 27) + careBonus();
      const leg = registeredCount() >= 25 ? (blessed ? 10 : 3) + Math.floor(careBonus() / 3) : 0;
      const r = rnd(100);
      if (r < leg) tier = R_LEGENDARIO;
      else if (r < leg + rare) tier = R_RARO;
    }
    for (let pass = 0; pass < 2; pass++) {
      for (let t = tier; t >= R_COMUN; t--) {
        const cand = [];
        for (let d = 1; d <= 151; d++) {
          if (D(d).rarity !== t) continue;
          if (pass === 0 && !lineHasUnregistered(d)) continue;
          cand.push(d);
        }
        if (cand.length) return cand[rnd(cand.length)];
      }
    }
    return CLASSIC_DEX[rnd(CLASSIC_DEX.length)];
  }

  function newEgg() {
    S.ceremony = CER_NONE;
    S.neglectTicks = 0;
    S.weight = 0;
    S.speciesId = -1;
    S.prevSpeciesId = -1;
    S.eggTarget = pickEggSpecies();
    S.starterPick = registeredCount() === 0;
    let shinyBase = (S.lastEnd === CER_FAREWELL ? 24 : 48) - careBonus();
    if (shinyBase < 8) shinyBase = 8;
    S.eggShiny = rnd(shinyBase) === 0;
    S.eggTaps = 0;
    S.fullness = 80; S.joy = 80; S.energy = 80; S.hygiene = 100;
    S.poops = 0; S.ageMinutes = 0; S.careMistakes = 0; S.mistakeCooldown = 0;
    S.sleeping = false;
    save();
  }

  function registerSpecies(n) {
    if (n < 1 || n > 151) return;
    if (!S.dexReg.includes(n)) S.dexReg.push(n);
    if (S.shiny && !S.dexShiny.includes(n)) S.dexShiny.push(n);
  }

  function hatch() {
    S.speciesId = S.eggTarget;
    S.shiny = S.eggShiny;
    S.geneAtk = 90 + rnd(21);
    S.geneDef = 90 + rnd(21);
    S.geneSpe = 90 + rnd(21);
    S.trAtk = S.trDef = S.trSpe = 0;
    S.berryKnown = false;
    S.bond = 0; S.bondToday = 0;
    S.medals = 0; T.newMedal = 0;
    S.nick = '';
    registerSpecies(S.speciesId);
    checkMedals();
    sfx('hatch');
    vibrate([40, 60, 40]);
    toast(`🥚 ¡Ha nacido ${S.shiny ? '✨ ' : ''}${D(S.speciesId).name}!`);
    save();
    preloadSprite(S.speciesId, S.shiny);
    preloadHd(S.speciesId, S.shiny);
  }

  function addBond(amt) {
    const d = localDay(now());
    if (S.bondDay !== d) { S.bondDay = d; S.bondToday = 0; }
    if (S.bondToday >= 20) return; // tope diario
    S.bond = clamp100(S.bond + amt);
    S.bondToday += amt;
  }

  function registerCare() {
    if (isEgg() || S.ceremony !== CER_NONE) return;
    const d = localDay(now());
    if (d === S.lastCareDay) return;
    if (S.lastCareDay === 0 || d === S.lastCareDay + 1) {
      S.streak++;
    } else {
      S.streak = 1;
      S.lastMilestone = 0;
    }
    S.lastCareDay = d;
    S.bondDay = d; S.bondToday = 0;
    if (S.streak > S.bestStreak) S.bestStreak = S.streak;
    S.bond = clamp100(S.bond + 4);
    const ms = S.streak >= 100 ? 100 : S.streak >= 30 ? 30 : S.streak >= 7 ? 7 : S.streak >= 3 ? 3 : 0;
    if (ms > S.lastMilestone) {
      S.lastMilestone = ms;
      T.milestoneUntil = now() + 4500;
      toast(`🔥 ¡Racha de ${ms} días cuidando a ${petName()}!`);
    }
    checkMedals();
    save();
  }

  function checkMedals() {
    if (isEgg()) return;
    const before = S.medals;
    const lv = level();
    if (lv >= 10) S.medals |= MEDALS[0].bit;
    if (lv >= 25) S.medals |= MEDALS[1].bit;
    if (lv >= 50) S.medals |= MEDALS[2].bit;
    if (S.berryKnown) S.medals |= MEDALS[3].bit;
    if (S.streak >= 7) S.medals |= MEDALS[4].bit;
    if (S.bond >= 100) S.medals |= MEDALS[5].bit;
    if (D(S.speciesId).evolvesTo === 0) S.medals |= MEDALS[6].bit;
    if (S.weight === 0 && lv >= 5 && S.careMistakes === 0) S.medals |= MEDALS[7].bit;
    const gained = S.medals & ~before;
    if (gained) {
      MEDALS.forEach((m) => {
        if (gained & m.bit) {
          S.totalMedals++;
          toast(`${m.icon} ¡Medalla conseguida: ${m.name}!`);
        }
      });
      T.newMedal = gained;
      T.medalUntil = now() + 4000;
      if (!S.sleeping) sfx('medal');
      save();
    }
  }

  const calcStat = (base, gene, lvl, tr) => Math.floor(base * gene / 100) + lvl + tr;
  const atkStat = () => (isEgg() ? 0 : calcStat(D(S.speciesId).atk, S.geneAtk, level(), S.trAtk));
  const defStat = () => (isEgg() ? 0 : calcStat(D(S.speciesId).def, S.geneDef, level(), S.trDef));
  const speStat = () => (isEgg() ? 0 : calcStat(D(S.speciesId).spe, S.geneSpe, level(), S.trSpe));

  function canEvolveNow() {
    if (isEgg() || S.sleeping || S.ceremony !== CER_NONE) return false;
    const d = D(S.speciesId);
    if (!d.evolvesTo) return false;
    return level() >= d.evolveLevel + S.careMistakes && lowestStat() >= 40;
  }
  const wantEvolveButton = () => canEvolveNow() && level() > S.evoDeclinedLv;
  const canFarewellNow = () => !isEgg() && !S.sleeping && S.ceremony === CER_NONE &&
    D(S.speciesId).evolvesTo === 0 && S.ageMinutes >= FAREWELL_AGE_MIN;
  const wantFarewellButton = () => canFarewellNow() && S.ageMinutes >= S.farDeclinedAge;
  const canRunawayNow = () => !isEgg() && !S.sleeping && S.ceremony === CER_NONE && S.neglectTicks >= RUNAWAY_TICKS;

  function evolve() {
    if (!canEvolveNow()) return;
    S.prevSpeciesId = S.speciesId;
    let next = D(S.speciesId).evolvesTo;
    if (S.speciesId === DEX_EEVEE) {
      const opts = [];
      for (let b = 134; b <= 136; b++) if (!isRegistered(b)) opts.push(b);
      next = opts.length ? opts[rnd(opts.length)] : 134 + rnd(3);
    }
    S.speciesId = next;
    preloadSprite(next, S.shiny);
    preloadHd(next, S.shiny);
    registerSpecies(next);
    sfx('evolve');
    vibrate([30, 50, 30, 50, 80]);
    T.evolveUntil = now() + EVOLVE_MS;
    setTimeout(() => {
      toast(`🌟 ¡${D(S.prevSpeciesId).name} ha evolucionado en ${D(S.speciesId).name}!`);
      checkMedals();
      refreshUi();
    }, EVOLVE_MS);
    save();
  }

  function startCeremony(kind) {
    if (isEgg() || S.ceremony !== CER_NONE) return;
    S.lastEnd = kind;
    S.ceremony = kind;
    T.ceremonyUntil = now() + CEREMONY_MS;
    if (kind !== CER_RUNAWAY) T.heartUntil = T.ceremonyUntil;
    sfx('bye');
    save();
    refreshUi();
  }

  function tick() {
    if (S.ceremony !== CER_NONE || S.starterPick) return;
    S.ageMinutes++;
    if (isEgg()) {
      if (S.ageMinutes >= 3) hatch();
      return;
    }
    if (S.sleeping) {
      S.energy = clamp100(S.energy + 6);
      if (S.weight > 0 && S.ageMinutes % 3 === 0) S.weight--;
      if (S.ageMinutes % 2 === 0) {
        S.fullness = dropTo(S.fullness, 1, 30);
        S.joy = dropTo(S.joy, 1, 35);
      }
      if (S.ageMinutes % 3 === 0) S.hygiene = dropTo(S.hygiene, 1, 45);
      checkMedals();
      return;
    }
    if (S.ageMinutes % MINUTES_PER_LEVEL === 0) {
      sfx('level');
      toast(`⬆️ ¡${petName()} ha subido al nivel ${level()}!`);
    }
    S.fullness = clamp100(S.fullness - 2);
    S.energy = clamp100(S.energy - 1);
    if (S.fullness > 40 && S.poops < 3 && rnd(100) < 15) S.poops++;
    S.hygiene = clamp100(S.hygiene - 1 - 4 * S.poops);
    if (S.weight > 50) S.energy = clamp100(S.energy - 1);
    if (S.weight > 0 && S.ageMinutes % 3 === 0) S.weight--;

    if (lowestStat() >= 40) {
      if (++S.goodTicks >= 720) {
        S.goodTicks = 0;
        if (S.trDef < 100) S.trDef++;
      }
    } else {
      S.goodTicks = 0;
    }

    let dJoy = -1;
    if (S.fullness < 30) dJoy -= 2;
    if (S.hygiene < 30) dJoy -= 2;
    S.joy = clamp100(S.joy + dJoy);

    if (S.mistakeCooldown > 0) S.mistakeCooldown--;
    if (lowestStat() <= 10 && S.mistakeCooldown === 0) {
      if (S.careMistakes < 255) S.careMistakes++;
      S.mistakeCooldown = 60;
      if (S.bond > 1) S.bond--;
    }
    checkMedals();

    if (S.fullness === 0 && S.joy === 0 && S.energy === 0 && S.hygiene === 0) {
      if (S.neglectTicks < RUNAWAY_TICKS) S.neglectTicks++;
    } else {
      S.neglectTicks = 0;
    }
  }

  // tiempo pasado con la app cerrada: con piedad (suelo en 15, sin descuidos ni escapadas)
  function applyOffline(mins) {
    if (mins < 2 || S.ceremony !== CER_NONE || S.starterPick) return;
    if (mins > OFFLINE_CAP_MIN) mins = OFFLINE_CAP_MIN;
    for (let i = 0; i < mins; i++) {
      S.ageMinutes++;
      if (isEgg()) {
        if (S.ageMinutes >= 3) hatch();
        continue;
      }
      if (S.sleeping) {
        S.energy = clamp100(S.energy + 6);
        if (S.ageMinutes % 2 === 0) {
          S.fullness = dropTo(S.fullness, 1, 30);
          S.joy = dropTo(S.joy, 1, 35);
        }
        if (S.ageMinutes % 3 === 0) S.hygiene = dropTo(S.hygiene, 1, 45);
        continue;
      }
      S.fullness = dropTo(S.fullness, 2, 15);
      S.energy = dropTo(S.energy, 1, 15);
      S.hygiene = dropTo(S.hygiene, 1, 15);
      S.joy = dropTo(S.joy, 1, 15);
    }
    if (!isEgg() && !S.sleeping) S.poops = Math.min(3, S.poops + Math.floor(mins / 240));
    checkMedals();
  }

  function catchUp() {
    if (!S) return;
    const t = now();
    const mins = Math.floor((t - S.lastSeen) / TICK_MS);
    if (mins >= 2) {
      applyOffline(mins);
      S.lastSeen = t;
      save();
      refreshUi();
      return;
    }
    let changed = false;
    while (t - S.lastSeen >= TICK_MS) {
      S.lastSeen += TICK_MS;
      tick();
      changed = true;
    }
    if (changed) { save(); refreshUi(); }
  }

  // ---------- acciones ----------
  function guardAwake() {
    if (S.ceremony !== CER_NONE || isEgg()) return false;
    if (S.sleeping) { toast('💤 Está dormido. Despiértalo primero.'); return false; }
    return true;
  }

  function feedBerry(color) {
    if (!guardAwake()) return;
    T.berryColor = color;
    if (lovesBerry(color)) {
      S.fullness = clamp100(S.fullness + 35);
      S.joy = clamp100(S.joy + 10);
      T.heartUntil = now() + HEART_MS;
      if (!S.berryKnown) toast(`😍 ¡A ${petName()} le encanta la ${BERRIES[color].name.toLowerCase()}!`);
      S.berryKnown = true;
      addBond(2);
      spawnHearts(4);
    } else {
      S.fullness = clamp100(S.fullness + 25);
    }
    T.eatUntil = now() + EAT_MS;
    sfx('eat');
    registerCare();
    checkMedals();
    save();
    refreshUi();
  }

  function feedCandy() {
    if (!guardAwake()) return;
    T.berryColor = -1;
    S.fullness = clamp100(S.fullness + 10);
    S.joy = clamp100(S.joy + 12);
    S.weight = clamp100(S.weight + 12);
    T.eatUntil = now() + EAT_MS;
    sfx('eat');
    registerCare();
    save();
    refreshUi();
  }

  function playResult(fullScore) {
    if (S.ceremony !== CER_NONE || isEgg()) return;
    const score = Math.min(255, fullScore);
    S.trSpe = Math.min(100, S.trSpe + Math.floor(score / 5));
    S.joy = clamp100(S.joy + 5 + (score > 15 ? 30 : score * 2));
    S.energy = dropTo(S.energy, 10 + Math.floor(score / 2), 5);
    S.fullness = dropTo(S.fullness, 5, 5);
    S.weight = Math.max(0, S.weight - score * 2);
    if (score >= 5) { T.heartUntil = now() + HEART_MS; spawnHearts(5); }
    if (fullScore > S.gameHi) { S.gameHi = fullScore; toast(`🏆 ¡Nuevo récord: ${fullScore} toques!`); }
    addBond(2);
    registerCare();
    save();
    refreshUi();
  }

  function trainStrength(hits) {
    if (S.ceremony !== CER_NONE || isEgg()) return 0;
    let gain = Math.min(18, Math.floor(hits / 4));
    const before = S.trAtk;
    S.trAtk = Math.min(100, S.trAtk + gain);
    gain = S.trAtk - before;
    S.energy = dropTo(S.energy, 12, 5);
    S.fullness = dropTo(S.fullness, 5, 5);
    S.weight = Math.max(0, S.weight - Math.floor(hits / 3));
    S.joy = clamp100(S.joy + 6);
    if (hits >= 20) { T.heartUntil = now() + HEART_MS; spawnHearts(4); }
    if (hits > S.strHi) S.strHi = hits;
    addBond(2);
    registerCare();
    save();
    refreshUi();
    return gain;
  }

  function toggleLight() {
    if (S.ceremony !== CER_NONE || isEgg()) return;
    S.sleeping = !S.sleeping;
    sfx(S.sleeping ? 'sleep' : 'wake');
    save();
    refreshUi();
  }

  function clean() {
    if (S.ceremony !== CER_NONE || isEgg()) return;
    const had = S.poops;
    S.poops = 0;
    S.hygiene = 100;
    addBond(1);
    registerCare();
    sfx('bath');
    spawnBubbles();
    if (had) toast('🫧 ¡Todo limpito!');
    save();
    refreshUi();
  }

  function caress() {
    if (S.ceremony !== CER_NONE || isEgg() || S.sleeping) return;
    S.joy = clamp100(S.joy + 5);
    T.heartUntil = now() + HEART_MS;
    spawnHearts(2);
    addBond(1);
    registerCare();
    sfx('pet');
    vibrate(15);
    save();
    refreshUi();
  }

  function eggTap() {
    if (!isEgg() || S.starterPick) return;
    S.eggTaps++;
    sfx('crack');
    vibrate(25);
    if (S.eggTaps >= 3) hatch();
    else save();
    refreshUi();
  }

  function chooseStarter(n) {
    S.eggTarget = n;
    S.starterPick = false;
    S.lastSeen = now();
    save();
    preloadSprite(n, S.eggShiny);
    preloadHd(n, S.eggShiny);
    refreshUi();
  }

  // Cada carta guardada en el álbum mima a la mascota (integración con PokéVault)
  function onCardSaved(card) {
    if (!S || isEgg() || S.ceremony !== CER_NONE) return;
    const name = (card?.name || '').toLowerCase();
    const species = D(S.speciesId).name.toLowerCase();
    S.joy = clamp100(S.joy + 8);
    addBond(1);
    if (name && name.includes(species)) {
      addBond(3);
      S.joy = clamp100(S.joy + 10);
      T.heartUntil = now() + HEART_MS * 2;
      setTimeout(() => toast(`💞 ¡A ${petName()} le encanta su nueva carta!`), 1200);
    }
    registerCare();
    save();
  }

  // ---------- sonido y vibración ----------
  let audioCtx = null;
  function soundOn() { return localStorage.getItem('pokevault_sound') !== 'off'; }
  function sfx(kind) {
    if (!soundOn()) return;
    const seqs = {
      eat: [[392, 0.06], [330, 0.06], [392, 0.06]],
      pet: [[880, 0.07], [1175, 0.09]],
      level: [[523, 0.08], [659, 0.08], [784, 0.08], [1046, 0.16]],
      medal: [[784, 0.08], [988, 0.08], [1175, 0.08], [1568, 0.2]],
      hatch: [[523, 0.1], [784, 0.1], [1046, 0.1], [1318, 0.22]],
      evolve: [[392, 0.12], [523, 0.12], [659, 0.12], [784, 0.12], [1046, 0.3]],
      bye: [[784, 0.2], [659, 0.2], [523, 0.35]],
      bath: [[1200, 0.04], [1500, 0.04], [1300, 0.04], [1700, 0.05]],
      crack: [[220, 0.05], [180, 0.05]],
      sleep: [[523, 0.15], [392, 0.25]],
      wake: [[392, 0.12], [659, 0.18]],
      bounce: [[660, 0.04]],
      hit: [[140, 0.05]],
      lose: [[330, 0.12], [262, 0.25]]
    };
    const seq = seqs[kind];
    if (!seq) return;
    try {
      audioCtx = audioCtx || new (window.AudioContext || window.webkitAudioContext)();
      let t = audioCtx.currentTime;
      seq.forEach(([f, d]) => {
        const o = audioCtx.createOscillator();
        const g = audioCtx.createGain();
        o.type = 'square';
        o.frequency.value = f;
        g.gain.setValueAtTime(0.05, t);
        g.gain.exponentialRampToValueAtTime(0.001, t + d);
        o.connect(g); g.connect(audioCtx.destination);
        o.start(t); o.stop(t + d + 0.01);
        t += d;
      });
    } catch (_) {}
  }
  function vibrate(p) { try { navigator.vibrate && navigator.vibrate(p); } catch (_) {} }
  function toast(msg) {
    if (typeof window.showCelebrationToast === 'function') window.showCelebrationToast(msg);
  }

  // ---------- sprites ----------
  const sprites = new Map();
  function spriteKey(n, shiny) { return `${n}${shiny ? 's' : ''}`; }
  function preloadSprite(n, shiny) {
    if (n < 1) return null;
    let key = spriteKey(n, shiny);
    if (!SPRITE_INDEX[key]) key = spriteKey(n, false);
    if (sprites.has(key)) return sprites.get(key);
    const meta = SPRITE_INDEX[key];
    if (!meta) return null;
    const img = new Image();
    const entry = { img, meta, ready: false };
    img.onload = () => { entry.ready = true; };
    img.src = asset(`mons/${String(n).padStart(3, '0')}${key.endsWith('s') ? 's' : ''}.png`);
    sprites.set(key, entry);
    return entry;
  }
  // recuadro útil del primer fotograma de idle (los fotogramas PMD traen mucho margen)
  function idleBox(e) {
    if (e.box) return e.box;
    const a = e.meta.idle;
    let box = { x: 0, y: 0, w: a.w, h: a.h };
    try {
      const c = document.createElement('canvas');
      c.width = a.w; c.height = a.h;
      const x = c.getContext('2d', { willReadFrequently: true });
      x.drawImage(e.img, 0, a.y, a.w, a.h, 0, 0, a.w, a.h);
      const d = x.getImageData(0, 0, a.w, a.h).data;
      let x0 = a.w, y0 = a.h, x1 = -1, y1 = -1;
      for (let yy = 0; yy < a.h; yy++) {
        for (let xx = 0; xx < a.w; xx++) {
          if (d[(yy * a.w + xx) * 4 + 3] > 40) {
            if (xx < x0) x0 = xx; if (xx > x1) x1 = xx;
            if (yy < y0) y0 = yy; if (yy > y1) y1 = yy;
          }
        }
      }
      if (x1 >= 0) box = { x: x0, y: y0, w: x1 - x0 + 1, h: y1 - y0 + 1 };
    } catch (_) {}
    e.box = box;
    return box;
  }
  // miniatura en alta resolución centrada en un lienzo cuadrado
  function paintThumbHd(canvasEl, n, silhouette) {
    const e = preloadHd(n, false);
    const paint = () => {
      const size = canvasEl.width;
      const x = canvasEl.getContext('2d');
      x.clearRect(0, 0, size, size);
      x.imageSmoothingEnabled = true;
      x.imageSmoothingQuality = 'high';
      const img = e.img;
      const s = (size * 0.9) / Math.max(img.width, img.height);
      if (silhouette) x.filter = 'brightness(0) opacity(0.35)';
      x.drawImage(img, (size - img.width * s) / 2, (size - img.height * s) / 2, img.width * s, img.height * s);
    };
    if (e.ready) paint(); else e.img.addEventListener('load', paint, { once: true });
  }

  function spriteScale(entry) {
    const h = entry.meta.idle.h;
    return h <= 48 ? 4 : h <= 72 ? 3 : 2;
  }
  // ---------- imágenes en alta resolución (renders de Pokémon HOME, pet/hd) ----------
  const hdImages = new Map();
  function preloadHd(n, shiny) {
    if (n < 1) return null;
    const key = spriteKey(n, shiny);
    if (hdImages.has(key)) return hdImages.get(key);
    const img = new Image();
    const entry = { img, ready: false, failed: false };
    img.onload = () => { entry.ready = true; };
    img.onerror = () => {
      entry.failed = true;
      if (shiny) { const alt = preloadHd(n, false); if (alt) { entry.img = alt.img; entry.alias = alt; } }
    };
    img.src = asset(`hd/${String(n).padStart(3, '0')}${shiny ? 's' : ''}.webp`);
    hdImages.set(key, entry);
    return entry;
  }
  function hdReady(e) { return e && (e.ready || (e.alias && e.alias.ready)); }

  // tamaño según la etapa: básico, intermedio o forma final
  function stageOf(n) {
    let stage = 0;
    for (let d = 1; d <= 151; d++) {
      if (D(d).evolvesTo === n) { stage = 1 + stageOf(d); break; }
    }
    return stage;
  }
  const stageCache = {};
  function petHeight(n) {
    if (stageCache[n] === undefined) stageCache[n] = stageOf(n);
    const st = stageCache[n];
    const final = D(n).evolvesTo === 0;
    return st === 0 ? (final ? 150 : 118) : st === 1 ? (final ? 158 : 140) : 168;
  }

  // Dibuja la mascota en alta resolución con animaciones hechas por código.
  // El sprite animado PMD (pequeño, se le ven los píxeles) solo se usa si la imagen HD no existe.
  function drawPet(ctx, n, shiny, act, x, groundY, t, opts = {}) {
    const e = preloadHd(n, shiny);
    if (!hdReady(e)) {
      const missing = !e || (e.alias ? e.alias.failed : e.failed);
      return missing ? drawSprite(ctx, n, shiny, act, x, groundY, t, opts) : false;
    }
    const img = e.ready ? e.img : e.alias.img;
    const h0 = petHeight(n) * (opts.zoom || 1);
    const w0 = h0 * img.width / img.height;
    let dx = 0, dy = 0, sx = 1, sy = 1, rot = 0, flip = false, filter = opts.filter || 'none';
    const breathe = Math.sin(t / 450);
    switch (act) {
      case 'walkL':
      case 'walkR': {
        const ph = t / 120;
        dy = -Math.abs(Math.sin(ph)) * 7;
        rot = Math.sin(ph) * 0.05;
        flip = act === 'walkR';
        break;
      }
      case 'sleep':
        sy = 0.9 + breathe * 0.02; sx = 1.04 - breathe * 0.015;
        rot = -0.08;
        if (filter === 'none') filter = 'brightness(0.8)';
        break;
      case 'eat': {
        const c = Math.abs(Math.sin(t / 90));
        sy = 1 - c * 0.07; sx = 1 + c * 0.05;
        break;
      }
      case 'hop': {
        const ph = (t / 380) % 1;
        dy = -Math.sin(ph * Math.PI) * 30;
        const land = ph < 0.12 ? 1 - ph / 0.12 : ph > 0.88 ? (ph - 0.88) / 0.12 : 0;
        sy = 1 - land * 0.1; sx = 1 + land * 0.08;
        break;
      }
      case 'hurt':
        dx = Math.sin(t / 25) * 4;
        if (filter === 'none') filter = 'sepia(0.6) saturate(2) hue-rotate(-25deg)';
        break;
      case 'attack': {
        const k = opts.swing || 0;
        dx = k * 48; dy = -k * 6; rot = k * 0.18; sx = 1 + k * 0.08;
        flip = true;
        break;
      }
      default:
        sy = 1 + breathe * 0.025; sx = 1 - breathe * 0.012;
    }
    if (opts.flip !== undefined) flip = opts.flip;
    // sombra
    ctx.save();
    ctx.globalAlpha = (opts.alpha ?? 1) * 0.22;
    ctx.fillStyle = '#000';
    ctx.beginPath();
    ctx.ellipse(x + dx, groundY - 2, w0 * 0.32 * (1 + dy / 120), 7, 0, 0, Math.PI * 2);
    ctx.fill();
    ctx.restore();

    ctx.save();
    ctx.imageSmoothingEnabled = true;
    ctx.imageSmoothingQuality = 'high';
    if (opts.alpha !== undefined) ctx.globalAlpha = opts.alpha;
    if (filter !== 'none') ctx.filter = filter;
    ctx.translate(x + dx, groundY + dy);
    ctx.rotate(rot);
    ctx.scale(flip ? -sx : sx, sy);
    ctx.drawImage(img, -w0 / 2, -h0, w0, h0);
    ctx.restore();
    return true;
  }

  // dibuja la acción `act` (con respaldo a idle) con el pie en (x, groundY)
  function drawSprite(ctx, n, shiny, act, x, groundY, t, opts = {}) {
    const e = preloadSprite(n, shiny);
    if (!e || !e.ready) return false;
    const a = e.meta[act] || e.meta.idle;
    const total = a.ms.reduce((s, v) => s + v, 0);
    let tt = (opts.frameTime ?? t) % total;
    let f = 0;
    while (f < a.n - 1 && tt >= a.ms[f]) { tt -= a.ms[f]; f++; }
    const s = (opts.scale || spriteScale(e)) * (opts.zoom || 1);
    const w = a.w * s, h = a.h * s;
    const cx = x, cy = groundY - 6 * s;
    ctx.save();
    ctx.imageSmoothingEnabled = false;
    if (opts.alpha !== undefined) ctx.globalAlpha = opts.alpha;
    if (opts.filter) ctx.filter = opts.filter;
    ctx.drawImage(e.img, f * a.w, a.y, a.w, a.h, cx - w / 2, cy - h / 2, w, h);
    ctx.restore();
    return true;
  }

  // ---------- escena ----------
  const W = 360, H = 360, GROUND = 268;
  let canvas = null, ctx = null;
  const POOP_X = [70, 290, 250];

  function sceneHour() { return new Date().getHours(); }
  function isNight() { const h = sceneHour(); return h >= 21 || h < 7; }

  const dot = (x, y, r) => { ctx.beginPath(); ctx.arc(x, y, r, 0, Math.PI * 2); ctx.fill(); };
  const pill = (x, y, w, h) => { ctx.beginPath(); ctx.ellipse(x + w / 2, y + h / 2, w / 2, h / 2, 0, 0, Math.PI * 2); ctx.fill(); };
  function twinkle(x, y, r, color) {
    ctx.fillStyle = color;
    ctx.beginPath(); ctx.moveTo(x, y - r);
    ctx.quadraticCurveTo(x, y, x + r, y); ctx.quadraticCurveTo(x, y, x, y + r);
    ctx.quadraticCurveTo(x, y, x - r, y); ctx.quadraticCurveTo(x, y, x, y - r); ctx.fill();
  }

  function drawScene(t) {
    const night = isNight() || (S && S.sleeping);
    const biome = !S || isEgg() ? 0 : D(S.speciesId).biome;
    const sky = ctx.createLinearGradient(0, 0, 0, GROUND);
    if (night) { sky.addColorStop(0, '#141828'); sky.addColorStop(1, '#2b3560'); }
    else {
      const h = sceneHour();
      const dusk = h >= 19 || h < 8;
      sky.addColorStop(0, dusk ? '#f6a96b' : '#7cc8f5');
      sky.addColorStop(1, dusk ? '#ffe0b0' : '#dff4ff');
    }
    ctx.fillStyle = sky;
    ctx.fillRect(0, 0, W, GROUND);

    if (night) {
      for (let i = 0; i < 26; i++) {
        const sx = (i * 97) % W, sy = (i * 53) % 150 + 10;
        ctx.globalAlpha = 0.4 + 0.6 * Math.abs(Math.sin(t / 900 + i));
        twinkle(sx, sy, 2 + (i % 3) * 1.4, '#fff');
      }
      ctx.globalAlpha = 1;
      ctx.fillStyle = '#f4f1d0';
      ctx.beginPath(); ctx.arc(300, 54, 20, 0, Math.PI * 2); ctx.fill();
      ctx.fillStyle = '#141828';
      ctx.beginPath(); ctx.arc(309, 48, 18, 0, Math.PI * 2); ctx.fill();
    } else {
      const glow = ctx.createRadialGradient(300, 56, 12, 300, 56, 74);
      glow.addColorStop(0, 'rgba(255,244,170,0.95)'); glow.addColorStop(1, 'rgba(255,244,170,0)');
      ctx.fillStyle = glow; ctx.fillRect(220, 0, 140, 134);
      ctx.fillStyle = '#ffd23f';
      ctx.beginPath(); ctx.arc(300, 56, 25, 0, Math.PI * 2); ctx.fill();
      ctx.fillStyle = '#ffee9c';
      ctx.beginPath(); ctx.arc(294, 50, 15, 0, Math.PI * 2); ctx.fill();
      ctx.fillStyle = 'rgba(255,255,255,0.9)';
      for (let k = 0; k < 2; k++) {
        const cx = ((t / 60 + k * 220) % 460) - 50, cy = 60 + k * 38;
        ctx.beginPath();
        ctx.arc(cx, cy, 15, 0, Math.PI * 2);
        ctx.arc(cx + 17, cy + 3, 12, 0, Math.PI * 2);
        ctx.arc(cx - 15, cy + 4, 11, 0, Math.PI * 2);
        ctx.fill();
      }
    }

    // decorado del bioma, al fondo
    const darken = night ? 'rgba(10,14,35,0.45)' : null;
    if (biome === 1) {
      ctx.fillStyle = '#2fa6e0'; ctx.fillRect(0, GROUND - 40, W, 44);
      ctx.fillStyle = 'rgba(255,255,255,0.6)';
      for (let i = 0; i < 6; i++) pill(((t / 40 + i * 70) % (W + 40)) - 20, GROUND - 32 + (i % 3) * 10, 26, 4);
    } else if (biome === 2) {
      ctx.fillStyle = '#2f5d3a';
      for (let i = 0; i < 7; i++) {
        const bx = i * 58 - 10, bh = 70 + (i % 3) * 22;
        ctx.beginPath(); ctx.moveTo(bx, GROUND); ctx.lineTo(bx + 22, GROUND - bh); ctx.lineTo(bx + 44, GROUND); ctx.fill();
      }
    } else if (biome === 3) {
      ctx.fillStyle = '#5c3a33';
      ctx.beginPath(); ctx.moveTo(40, GROUND); ctx.lineTo(150, GROUND - 120); ctx.lineTo(200, GROUND - 120); ctx.lineTo(320, GROUND); ctx.fill();
      ctx.fillStyle = '#ff7a30';
      for (let i = 0; i < 8; i++) {
        const ey = GROUND - 120 - ((t / 20 + i * 37) % 110);
        ctx.globalAlpha = 0.8; dot(162 + ((i * 23) % 40), ey, 2 + (i % 3));
      }
      ctx.globalAlpha = 1;
    } else if (biome === 4) {
      ctx.fillStyle = '#8c8fa8';
      ctx.beginPath(); ctx.moveTo(-20, GROUND); ctx.lineTo(90, GROUND - 130); ctx.lineTo(200, GROUND); ctx.fill();
      ctx.beginPath(); ctx.moveTo(140, GROUND); ctx.lineTo(270, GROUND - 100); ctx.lineTo(390, GROUND); ctx.fill();
      ctx.fillStyle = '#fff';
      ctx.beginPath(); ctx.moveTo(90, GROUND - 130); ctx.lineTo(72, GROUND - 108); ctx.lineTo(108, GROUND - 108); ctx.fill();
    } else if (biome === 5) {
      ctx.fillStyle = '#fff';
      for (let i = 0; i < 30; i++) {
        const fx = (i * 47 + Math.sin(t / 700 + i) * 10) % W;
        const fy = (t / 25 + i * 31) % GROUND;
        dot(fx, fy, 1.6 + (i % 3) * 0.8);
      }
    }
    // suelo: una loma suave con su luz, y detalles según el bioma
    const soil = BIOME_SOIL[biome] || BIOME_SOIL[0];
    if (biome === 0) {
      ctx.fillStyle = '#a5e59a';
      ctx.beginPath(); ctx.moveTo(0, GROUND + 6); ctx.quadraticCurveTo(80, GROUND - 58, 190, GROUND - 16);
      ctx.quadraticCurveTo(280, GROUND - 52, W, GROUND - 22); ctx.lineTo(W, GROUND + 20); ctx.lineTo(0, GROUND + 20); ctx.fill();
    }
    const land = () => { ctx.beginPath(); ctx.moveTo(0, GROUND + 4); ctx.quadraticCurveTo(W / 2, GROUND - 14, W, GROUND + 4); ctx.lineTo(W, H); ctx.lineTo(0, H); ctx.fill(); };
    ctx.fillStyle = soil; land();
    const shade = ctx.createLinearGradient(0, GROUND - 8, 0, H);
    shade.addColorStop(0, 'rgba(255,255,255,0.38)'); shade.addColorStop(0.35, 'rgba(255,255,255,0)'); shade.addColorStop(1, 'rgba(60,20,90,0.2)');
    ctx.fillStyle = shade; land();
    if (biome === 0 || biome === 2) {
      ctx.strokeStyle = biome === 0 ? '#4fae58' : '#3a7544'; ctx.lineWidth = 3; ctx.lineCap = 'round';
      for (let i = 0; i < 12; i++) {
        const gx = (i * 31 + 7) % W, gy = GROUND + 24 + (i * 17) % 66, sway = Math.sin(t / 700 + i) * 1.5;
        ctx.beginPath();
        for (const d of [-5, 0, 5]) { ctx.moveTo(gx + d * 0.4, gy); ctx.quadraticCurveTo(gx + d * 0.6, gy - 5, gx + d + sway, gy - (d ? 8 : 11)); }
        ctx.stroke();
      }
      for (let i = 0; i < 5; i++) {
        const fx = (i * 79 + 34) % W, fy = GROUND + 30 + (i * 23) % 54;
        ctx.fillStyle = ['#ff8fc0', '#fff', '#ffb54a', '#c9a0ff', '#fff'][i];
        for (let k = 0; k < 5; k++) dot(fx + Math.cos(k * 1.257) * 4, fy + Math.sin(k * 1.257) * 4, 3);
        ctx.fillStyle = '#ffd84a'; dot(fx, fy, 2.6);
      }
    }
    if (darken) { ctx.fillStyle = darken; ctx.fillRect(0, 0, W, H); }
  }

  function drawEgg(t) {
    const rar = RARITY_EGG[D(S.eggTarget).rarity] || RARITY_EGG[R_COMUN];
    const wob = S.eggTaps > 0 || (t % 3000) < 500 ? Math.sin(t / 70) * (0.06 + S.eggTaps * 0.03) : 0;
    ctx.save();
    ctx.translate(180, GROUND - 10);
    ctx.rotate(wob);
    ctx.fillStyle = 'rgba(0,0,0,0.18)';
    ctx.beginPath(); ctx.ellipse(0, 6, 46, 10, 0, 0, Math.PI * 2); ctx.fill();
    ctx.fillStyle = rar.base;
    ctx.strokeStyle = '#2a2a36';
    ctx.lineWidth = 4;
    ctx.beginPath(); ctx.ellipse(0, -62, 52, 66, 0, 0, Math.PI * 2); ctx.fill(); ctx.stroke();
    ctx.fillStyle = rar.spot;
    [[-22, -86, 12], [18, -62, 15], [-10, -36, 10], [26, -100, 8]].forEach(([x, y, r]) => {
      ctx.beginPath(); ctx.arc(x, y, r, 0, Math.PI * 2); ctx.fill();
    });
    if (S.eggShiny) {
      ctx.fillStyle = '#ffd84a';
      ctx.font = '20px sans-serif';
      ctx.fillText('✦', 28 + Math.sin(t / 300) * 3, -110);
    }
    ctx.strokeStyle = '#2a2a36';
    ctx.lineWidth = 3;
    for (let c = 0; c < S.eggTaps; c++) {
      ctx.beginPath();
      const y0 = -90 + c * 22;
      ctx.moveTo(-30 + c * 8, y0);
      ctx.lineTo(-14 + c * 8, y0 + 10);
      ctx.lineTo(-2 + c * 8, y0 - 2);
      ctx.lineTo(12 + c * 8, y0 + 12);
      ctx.stroke();
    }
    ctx.restore();
  }

  function spawnHearts(n) {
    for (let i = 0; i < n; i++) {
      T.hearts.push({ x: T.petX + (Math.random() - 0.5) * 70, y: GROUND - 90 - Math.random() * 30, vy: -0.6 - Math.random() * 0.6, life: 1400 + Math.random() * 500, born: now(), ch: '❤' });
    }
  }
  function spawnBubbles() {
    for (let i = 0; i < 14; i++) {
      T.hearts.push({ x: 40 + Math.random() * 280, y: GROUND - Math.random() * 120, vy: -0.4 - Math.random() * 0.8, life: 1600 + Math.random() * 800, born: now(), ch: '🫧' });
    }
  }
  function drawParticles(t) {
    T.hearts = T.hearts.filter((p) => t - p.born < p.life);
    ctx.font = '20px sans-serif';
    ctx.textAlign = 'center';
    T.hearts.forEach((p) => {
      const age = t - p.born;
      ctx.globalAlpha = Math.max(0, 1 - age / p.life);
      ctx.fillStyle = '#ff4d6d';
      ctx.fillText(p.ch, p.x, p.y + p.vy * age / 16);
    });
    ctx.globalAlpha = 1;
  }

  function thinkMovement(t) {
    if (t < T.nextThink) return;
    T.nextThink = t + 2500 + rnd(3500);
    if (S.sleeping || eating() || evolving()) { T.targetX = T.petX; return; }
    if (Math.random() < 0.55) {
      T.targetX = 70 + rnd(220);
    } else {
      T.targetX = T.petX;
    }
  }

  function drawHome(t) {
    drawScene(t);
    // cacas
    ctx.font = '30px sans-serif';
    ctx.textAlign = 'center';
    for (let i = 0; i < S.poops; i++) ctx.fillText('💩', POOP_X[i], GROUND + 34);

    if (S.starterPick) {
      drawEgg(t);
      return;
    }
    if (isEgg()) {
      drawEgg(t);
      ctx.fillStyle = '#2a2a36';
      ctx.font = 'bold 15px sans-serif';
      ctx.fillText('Toca el huevo 3 veces', 180, GROUND + 70);
      return;
    }

    thinkMovement(t);
    const ceremony = S.ceremony;
    let act = 'idle';
    let alpha = 1;
    let zoom = 1;
    const speed = 0.9;
    if (ceremony === CER_FAREWELL || ceremony === CER_RELEASE || ceremony === CER_RUNAWAY) {
      const p = 1 - Math.max(0, T.ceremonyUntil - t) / CEREMONY_MS;
      if (ceremony === CER_FAREWELL) { act = p < 0.5 ? 'hop' : 'idle'; alpha = 1 - Math.max(0, (p - 0.5) * 2); }
      if (ceremony === CER_RUNAWAY) { act = 'walkR'; T.petX += 1.2; alpha = 1 - p; }
      if (ceremony === CER_RELEASE) { act = 'walkL'; T.petX -= 0.9; alpha = 1 - p; }
      if (ceremony !== CER_RUNAWAY && Math.random() < 0.05) spawnHearts(1);
    } else if (evolving()) {
      const p = 1 - (T.evolveUntil - t) / EVOLVE_MS;
      const freq = 120 + (1 - p) * 500;
      const showOld = p < 0.85 && Math.floor(t / freq) % 2 === 0;
      const filt = `brightness(${1 + p * 4})`;
      drawPet(ctx, showOld ? S.prevSpeciesId : S.speciesId, S.shiny, 'idle', T.petX, GROUND + 8, t, { filter: p < 0.9 ? filt : 'none' });
      ctx.fillStyle = `rgba(255,255,255,${Math.max(0, p - 0.8) * 4})`;
      ctx.fillRect(0, 0, W, H);
      drawParticles(t);
      return;
    } else if (S.sleeping) {
      act = 'sleep';
    } else if (eating()) {
      act = 'eat';
    } else if (Math.abs(T.targetX - T.petX) > 2) {
      act = T.targetX > T.petX ? 'walkR' : 'walkL';
      T.petX += Math.sign(T.targetX - T.petX) * speed;
    } else if (lowestStat() < 25) {
      act = (t % 4000) < 700 ? 'hurt' : 'idle';
    } else if (showHeart()) {
      act = 'hop';
    }
    drawPet(ctx, S.speciesId, S.shiny, act, T.petX, GROUND + 8, t, { alpha, zoom });

    if (eating()) {
      ctx.font = '26px sans-serif';
      const berry = T.berryColor >= 0 ? BERRIES[T.berryColor].emoji : '🍬';
      ctx.fillText(berry, T.petX + 36, GROUND - 4);
    }
    if (S.sleeping) {
      ctx.fillStyle = '#e8ecff';
      ctx.font = 'bold 20px sans-serif';
      const z = Math.floor(t / 600) % 3;
      ctx.fillText('Z'.repeat(z + 1), T.petX + 50, GROUND - 90 - z * 6);
    } else if (lowestStat() < 25 && S.ceremony === CER_NONE) {
      ctx.font = '22px sans-serif';
      const need = S.fullness < 25 ? '🍖' : S.hygiene < 25 ? '🫧' : S.energy < 25 ? '💤' : '💔';
      ctx.fillText(need, T.petX + 44, GROUND - 100 + Math.sin(t / 250) * 4);
    }
    drawParticles(t);
  }

  // ---------- minijuego: toques con la pokéball ----------
  const G = { ball: null, score: 0, over: false, endAt: 0, hit: null };
  // aviso grande (no un mensajito) cuando no puede jugar o entrenar
  function canExercise(minEnergy, what) {
    if (S.ceremony !== CER_NONE || isEgg()) return false;
    if (S.sleeping) {
      openDialog(`💤 ${petName()} está dormido. ¿Lo despiertas para ${what}?`, [
        { label: '☀️ Despertar', cls: 'btn-primary', fn: () => toggleLight() },
        { label: 'Dejarlo dormir', cls: 'btn-secondary' }
      ]);
      return false;
    }
    if (S.energy < minEnergy) {
      openDialog(`😴 ${petName()} está muy cansado para ${what}. Ponlo a dormir un rato y recuperará la energía.`, [
        { label: '🌙 Dormir ahora', cls: 'btn-primary', fn: () => toggleLight() },
        { label: 'Vale', cls: 'btn-secondary' }
      ]);
      return false;
    }
    return true;
  }

  function startGame() {
    if (!canExercise(10, 'jugar')) return;
    T.mode = 'game';
    G.ball = { x: 120 + rnd(120), y: 60, vx: (Math.random() < 0.5 ? -1 : 1) * 1.6, vy: 0 };
    G.score = 0; G.over = false; G.endAt = 0; G.hit = null;
    refreshUi();
  }
  function gameTap(x, y) {
    if (G.over || !G.ball) return;
    const dx = G.ball.x - x, dy = G.ball.y - y;
    if (dx * dx + dy * dy < 46 * 46) {
      G.ball.vy = -7.2 - Math.min(3, G.score * 0.05);
      G.ball.vx += dx * 0.12;
      G.ball.vx = Math.max(-6.5, Math.min(6.5, G.ball.vx));
      G.score++;
      G.hit = { x: G.ball.x, y: G.ball.y, at: now() };
      sfx('bounce');
      vibrate(10);
    }
  }
  function drawGame(t) {
    drawScene(t);
    const b = G.ball;
    if (!G.over) {
      const grav = 0.16 + Math.min(0.12, G.score * 0.004);
      b.vy += grav; b.x += b.vx; b.y += b.vy;
      if (b.x < 22) { b.x = 22; b.vx = Math.abs(b.vx) * 0.85; }
      if (b.x > W - 22) { b.x = W - 22; b.vx = -Math.abs(b.vx) * 0.85; }
      if (b.y < 22) { b.y = 22; b.vy = Math.abs(b.vy) * 0.6; }
      if (b.y > GROUND - 4) {
        b.y = GROUND - 4; G.over = true; G.endAt = t;
        sfx('lose');
        setTimeout(() => {
          const score = G.score;
          T.mode = 'home';
          playResult(score);
          toast(`⚽ ${score} toques · +${Math.floor(Math.min(255, score) / 5)} velocidad`);
        }, 1400);
      }
      T.petX += (b.x - T.petX) * 0.05;
    }
    const act = G.over ? 'hurt' : (b.x > T.petX + 4 ? 'walkR' : b.x < T.petX - 4 ? 'walkL' : 'idle');
    drawPet(ctx, S.speciesId, S.shiny, act, T.petX, GROUND + 8, t);
    drawPokeball(b.x, b.y, 18, t / 200 * Math.sign(b.vx || 1));
    if (G.hit && t - G.hit.at < 300) {
      ctx.strokeStyle = 'rgba(255,255,255,0.9)'; ctx.lineWidth = 3;
      ctx.beginPath(); ctx.arc(G.hit.x, G.hit.y, 22 + (t - G.hit.at) / 8, 0, Math.PI * 2); ctx.stroke();
    }
    ctx.fillStyle = '#fff';
    ctx.strokeStyle = '#2a2a36';
    ctx.lineWidth = 5;
    ctx.font = 'bold 34px sans-serif';
    ctx.textAlign = 'center';
    ctx.strokeText(String(G.score), 180, 46);
    ctx.fillText(String(G.score), 180, 46);
    ctx.font = 'bold 13px sans-serif';
    ctx.lineWidth = 3;
    const hint = G.over ? '¡Se cayó!' : '¡Toca la pokéball para que no caiga!';
    ctx.strokeText(hint, 180, 70);
    ctx.fillText(hint, 180, 70);
  }
  function drawPokeball(x, y, r, rot) {
    ctx.save();
    ctx.translate(x, y); ctx.rotate(rot);
    ctx.fillStyle = '#e8503a';
    ctx.beginPath(); ctx.arc(0, 0, r, Math.PI, 0); ctx.fill();
    ctx.fillStyle = '#fff';
    ctx.beginPath(); ctx.arc(0, 0, r, 0, Math.PI); ctx.fill();
    ctx.strokeStyle = '#2a2a36'; ctx.lineWidth = 3;
    ctx.beginPath(); ctx.arc(0, 0, r, 0, Math.PI * 2); ctx.stroke();
    ctx.beginPath(); ctx.moveTo(-r, 0); ctx.lineTo(r, 0); ctx.stroke();
    ctx.fillStyle = '#fff';
    ctx.beginPath(); ctx.arc(0, 0, r * 0.32, 0, Math.PI * 2); ctx.fill(); ctx.stroke();
    ctx.restore();
  }

  // ---------- saco de entrenamiento ----------
  const TR = { hits: 0, endAt: 0, startAt: 0, swingAt: 0, done: false, pows: [] };
  const TRAIN_MS = 10000;
  function startTraining() {
    if (!canExercise(12, 'entrenar')) return;
    T.mode = 'train';
    // el reloj empieza con el primer golpe, para que se entienda qué hay que hacer
    TR.hits = 0; TR.endAt = 0; TR.startAt = now(); TR.swingAt = 0; TR.done = false; TR.pows = [];
    T.petX = 165;
    refreshUi();
    document.querySelector('.pet-stage')?.scrollIntoView({ behavior: 'smooth', block: 'center' });
  }
  function trainTap() {
    if (TR.done) return;
    const t = now();
    if (!TR.endAt) TR.endAt = t + TRAIN_MS;
    TR.hits++;
    TR.swingAt = t;
    TR.pows.push({ at: t, x: 238 + rnd(30), y: 120 + rnd(70), txt: ['¡POW!', '¡PAM!', '¡ZAS!', '¡BUM!'][rnd(4)] });
    if (TR.pows.length > 6) TR.pows.shift();
    sfx('hit');
    vibrate(12);
  }
  function drawTrain(t) {
    drawScene(t);
    const started = TR.endAt > 0;
    const left = started ? Math.max(0, TR.endAt - t) : TRAIN_MS;
    const since = t - TR.swingAt;
    const swing = TR.swingAt ? Math.max(0, 1 - since / 260) : 0;
    // golpe: sale rápido hacia el saco y vuelve
    const punch = TR.swingAt && since < 260 ? Math.sin(Math.min(1, since / 260) * Math.PI) : 0;
    // nadie toca: tras 15 s sin empezar, se cancela
    if (!started && t - TR.startAt > 15000) { T.mode = 'home'; refreshUi(); return; }
    ctx.save();
    ctx.translate(255, 80);
    ctx.rotate(Math.sin(since / 70) * 0.45 * swing);
    ctx.strokeStyle = '#555'; ctx.lineWidth = 3;
    ctx.beginPath(); ctx.moveTo(0, -80); ctx.lineTo(0, 10); ctx.stroke();
    ctx.fillStyle = '#c0392b';
    ctx.strokeStyle = '#2a2a36'; ctx.lineWidth = 4;
    ctx.beginPath(); ctx.roundRect ? ctx.roundRect(-26, 10, 52, 120, 18) : ctx.rect(-26, 10, 52, 120); ctx.fill(); ctx.stroke();
    ctx.fillStyle = '#e8e2d0'; ctx.fillRect(-26, 56, 52, 10);
    ctx.restore();
    drawPet(ctx, S.speciesId, S.shiny, punch > 0 ? 'attack' : 'idle', T.petX, GROUND + 8, t, { swing: punch });

    // onomatopeyas en el saco
    ctx.textAlign = 'center';
    TR.pows = TR.pows.filter((p) => t - p.at < 600);
    TR.pows.forEach((p) => {
      const k = (t - p.at) / 600;
      ctx.save();
      ctx.globalAlpha = 1 - k;
      ctx.translate(p.x, p.y - k * 20);
      ctx.scale(0.8 + k * 0.6, 0.8 + k * 0.6);
      ctx.fillStyle = '#ffd23f'; ctx.strokeStyle = '#b3262f'; ctx.lineWidth = 5;
      ctx.font = 'bold 26px sans-serif';
      ctx.strokeText(p.txt, 0, 0); ctx.fillText(p.txt, 0, 0);
      ctx.restore();
    });

    ctx.fillStyle = '#fff'; ctx.strokeStyle = '#2a2a36'; ctx.lineWidth = 5;
    const pop = swing * 0.25;
    ctx.save();
    ctx.translate(180, 42); ctx.scale(1 + pop, 1 + pop);
    ctx.font = 'bold 34px sans-serif';
    ctx.strokeText(`🥊 ${TR.hits}`, 0, 0); ctx.fillText(`🥊 ${TR.hits}`, 0, 0);
    ctx.restore();
    ctx.font = 'bold 16px sans-serif'; ctx.lineWidth = 4;
    let txt;
    if (TR.done) txt = '¡Tiempo!';
    else if (!started) txt = Math.floor(t / 500) % 2 ? '👆 ¡Toca la pantalla para golpear!' : '👆 ¡Toca muy rápido!';
    else txt = `¡Más rápido! ${(left / 1000).toFixed(1)} s`;
    ctx.strokeText(txt, 180, 72); ctx.fillText(txt, 180, 72);
    // barra de tiempo
    if (started && !TR.done) {
      ctx.fillStyle = 'rgba(0,0,0,0.25)'; ctx.fillRect(60, 82, 240, 8);
      ctx.fillStyle = left < 3000 ? '#ff5a5f' : '#22b573'; ctx.fillRect(60, 82, 240 * left / TRAIN_MS, 8);
    }

    if (started && !TR.done && left <= 0) {
      TR.done = true;
      setTimeout(() => {
        const hits = TR.hits;
        T.mode = 'home';
        const gain = trainStrength(hits);
        toast(`🥊 ${hits} golpes · +${gain} fuerza`);
      }, 1000);
    }
  }

  // ---------- bucle de dibujo ----------
  function frame() {
    if (!T.active) return;
    const t = now();
    ctx.setTransform(canvas.width / W, 0, 0, canvas.height / H, 0, 0);
    ctx.clearRect(0, 0, W, H);
    ctx.lineJoin = 'round';
    try {
      if (T.mode === 'game') drawGame(t);
      else if (T.mode === 'train') drawTrain(t);
      else drawHome(t);
    } catch (err) { console.warn('pet frame', err); }
    if (S.ceremony !== CER_NONE && t > T.ceremonyUntil) {
      const kind = S.ceremony;
      newEgg();
      T.petX = 180; T.targetX = 180;
      toast(kind === CER_FAREWELL ? '🥚 Ha aparecido un huevo bendecido…' : '🥚 Ha aparecido un huevo nuevo');
      refreshUi();
    }
    requestAnimationFrame(frame);
  }

  // ---------- interfaz ----------
  function canvasPoint(ev) {
    const r = canvas.getBoundingClientRect();
    return { x: (ev.clientX - r.left) * W / r.width, y: (ev.clientY - r.top) * H / r.height };
  }

  function onCanvasDown(ev) {
    const p = canvasPoint(ev);
    if (T.mode === 'game') { gameTap(p.x, p.y); return; }
    if (T.mode === 'train') return; // lo cuenta el oyente de toda la pantalla
    if (S.starterPick) return;
    if (isEgg()) { eggTap(); return; }
    if (S.ceremony !== CER_NONE || evolving()) return;
    if (Math.abs(p.x - T.petX) < 70 && p.y > GROUND - 150 && p.y < GROUND + 30) {
      T.pressTimer = setTimeout(() => {
        T.pressTimer = 0;
        openDialog(`¿Quieres liberar a ${petName()}? Se irá para siempre y aparecerá un huevo nuevo.`, [
          { label: 'Sí, liberar', cls: 'btn-danger', fn: () => startCeremony(CER_RELEASE) },
          { label: 'No', cls: 'btn-secondary' }
        ]);
      }, 900);
    }
  }
  function onCanvasUp(ev) {
    if (T.pressTimer) {
      clearTimeout(T.pressTimer);
      T.pressTimer = 0;
      if (wantEvolveButton()) { askEvolve(); return; }
      caress();
    }
  }

  function askEvolve() {
    openDialog(`✨ ¡${petName()} está a punto de evolucionar!`, [
      { label: '¡Evoluciona!', cls: 'btn-primary', fn: () => { evolve(); refreshUi(); } },
      { label: 'Mantener forma', cls: 'btn-secondary', fn: () => { S.evoDeclinedLv = level(); save(); refreshUi(); } }
    ]);
  }

  function openDialog(text, buttons) {
    const dlg = $('petDialog');
    $('petDialogText').textContent = text;
    const box = $('petDialogButtons');
    box.innerHTML = '';
    buttons.forEach((b) => {
      const el = document.createElement('button');
      el.type = 'button';
      el.className = b.cls || 'btn-secondary';
      el.textContent = b.label;
      el.addEventListener('click', () => { dlg.classList.remove('show'); if (b.fn) b.fn(); });
      box.appendChild(el);
    });
    dlg.classList.add('show');
  }

  function setBar(id, v) {
    const el = $(id);
    if (!el) return;
    el.style.width = `${v}%`;
    el.className = `pet-bar-fill ${v < 25 ? 'bad' : v < 50 ? 'warn' : 'ok'}`;
  }

  function refreshUi() {
    if (!S || !$('tab-pet')) return;
    const egg = isEgg();
    $('petName').textContent = S.starterPick ? 'Elige tu compañero' : (egg ? (RARITY_EGG[D(S.eggTarget).rarity] || RARITY_EGG[R_COMUN]).label : `${S.shiny ? '✨ ' : ''}${petName()}`);
    $('petLevel').textContent = egg ? '' : `Nv. ${level()}`;
    $('petStreak').textContent = `🔥 ${S.streak}`;
    $('petStreak').title = `Racha: ${S.streak} días (mejor ${S.bestStreak})`;
    setBar('barFood', S.fullness);
    setBar('barJoy', S.joy);
    setBar('barEnergy', S.energy);
    setBar('barHyg', S.hygiene);
    $('petBond').textContent = egg ? '' : `💞 Vínculo ${S.bond}/100`;
    $('petStats').classList.toggle('hidden', egg);
    document.querySelectorAll('#petActions button').forEach((b) => {
      const a = b.dataset.act;
      b.disabled = egg || S.ceremony !== CER_NONE || evolving() || T.mode !== 'home' ||
        (S.sleeping && a !== 'sleep' && a !== 'bath');
    });
    const sleepBtn = document.querySelector('#petActions [data-act="sleep"]');
    if (sleepBtn) sleepBtn.innerHTML = S.sleeping ? '☀️<span>Despertar</span>' : '🌙<span>Dormir</span>';
    $('petStarter').classList.toggle('show', !!S.starterPick);

    // avisos: evolución, despedida y escapada (los dispara el jugador)
    const banner = $('petBanner');
    const pending = [];
    const addBannerBtn = (txt, cls, fn) => pending.push({ txt, cls, fn });
    if (T.mode === 'home' && !evolving()) {
      if (wantEvolveButton()) addBannerBtn('✨ ¡Va a evolucionar! Toca aquí', 'btn-magic', askEvolve);
      if (wantFarewellButton()) {
        addBannerBtn(`💛 ${petName()} quiere despedirse`, 'btn-primary', () => openDialog(
          `${petName()} ha vivido una vida feliz contigo. ¿Le dejas marchar? Tu próximo huevo saldrá bendecido.`,
          [
            { label: 'Despedirse 💛', cls: 'btn-primary', fn: () => startCeremony(CER_FAREWELL) },
            { label: 'Quedaros juntos', cls: 'btn-secondary', fn: () => { S.farDeclinedAge = S.ageMinutes + 1440; save(); refreshUi(); } }
          ]));
      }
      if (canRunawayNow()) {
        addBannerBtn(`💔 ${petName()} quiere escaparse`, 'btn-danger', () => openDialog(
          `${petName()} lleva mucho tiempo sin cuidados y quiere irse. Si le das de comer o lo cuidas ahora, se quedará.`,
          [
            { label: 'Dejar que se vaya', cls: 'btn-danger', fn: () => startCeremony(CER_RUNAWAY) },
            { label: 'Cuidarlo', cls: 'btn-primary' }
          ]));
      }
    }
    // solo se rehace si cambia (para no cortar la animación ni un toque a medias)
    const sig = pending.map((b) => b.txt).join('|');
    if (banner.dataset.sig !== sig) {
      banner.dataset.sig = sig;
      banner.innerHTML = '';
      pending.forEach((b) => {
        const el = document.createElement('button');
        el.type = 'button'; el.className = b.cls; el.textContent = b.txt;
        el.addEventListener('click', b.fn);
        banner.appendChild(el);
      });
    }
    banner.classList.toggle('show', pending.length > 0);

    if ($('petPanelFicha').classList.contains('active')) renderFicha();
    if ($('petPanelMedals').classList.contains('active')) renderMedals();
  }

  function renderFicha() {
    const box = $('petPanelFicha');
    if (isEgg()) {
      box.innerHTML = '<p class="pet-muted">Cuando nazca verás aquí su ficha.</p>';
      return;
    }
    const d = D(S.speciesId);
    const hours = Math.floor(S.ageMinutes / 60);
    const nextEvo = d.evolvesTo ? `Nivel ${d.evolveLevel + S.careMistakes}${S.careMistakes ? ` (+${S.careMistakes} por descuidos)` : ''}` : 'Forma final';
    box.innerHTML = `
      <div class="pet-ficha-grid">
        <div><b>Especie</b><span>#${String(S.speciesId).padStart(3, '0')} ${d.name}${S.shiny ? ' ✨' : ''}</span></div>
        <div><b>Hábitat</b><span>${BIOME_NAMES[d.biome]}</span></div>
        <div><b>Edad</b><span>${hours} h · Nv. ${level()}</span></div>
        <div><b>Evoluciona</b><span>${nextEvo}</span></div>
        <div><b>⚔️ Ataque</b><span>${atkStat()}</span></div>
        <div><b>🛡️ Defensa</b><span>${defStat()}</span></div>
        <div><b>⚡ Velocidad</b><span>${speStat()}</span></div>
        <div><b>⚖️ Peso</b><span>${S.weight}/100</span></div>
        <div><b>Baya favorita</b><span>${S.berryKnown ? BERRIES[S.speciesId % 3].emoji + ' ' + BERRIES[S.speciesId % 3].name : '❓ Descúbrela'}</span></div>
        <div><b>Descuidos</b><span>${S.careMistakes}</span></div>
        <div><b>Récord pokéball</b><span>${S.gameHi}</span></div>
        <div><b>Récord saco</b><span>${S.strHi}</span></div>
      </div>
      <div class="pet-rename">
        <input type="text" id="petNickInput" maxlength="11" placeholder="Ponle un mote" value="${(S.nick || '').replace(/"/g, '')}" />
        <button type="button" class="btn-primary" id="petNickSave">Guardar</button>
      </div>`;
    $('petNickSave').addEventListener('click', () => {
      S.nick = $('petNickInput').value.trim().slice(0, 11);
      save();
      toast(S.nick ? `📝 Ahora se llama ${S.nick}` : '📝 Mote borrado');
      refreshUi();
    });
  }

  function renderMedals() {
    const box = $('petPanelMedals');
    box.innerHTML = `<p class="pet-muted">Medallas de esta crianza · Total conseguidas: ${S.totalMedals}</p>
      <div class="pet-medals">${MEDALS.map((m) => `<div class="pet-medal ${S.medals & m.bit ? 'got' : ''}"><span>${m.icon}</span><small>${m.name}</small></div>`).join('')}</div>`;
  }

  function renderDex() {
    const box = $('petPanelDex');
    box.innerHTML = `<p class="pet-muted">Criados: ${registeredCount()}/151 · Shiny: ${S.dexShiny.length}</p><div class="pet-dex-grid" id="petDexGrid"></div>`;
    const grid = $('petDexGrid');
    for (let n = 1; n <= 151; n++) {
      const reg = isRegistered(n);
      const cell = document.createElement('div');
      cell.className = `pet-dex-cell ${reg ? 'reg' : ''}`;
      const c = document.createElement('canvas');
      c.width = 288; c.height = 288;
      cell.appendChild(c);
      const lbl = document.createElement('small');
      lbl.textContent = reg ? `${isShinyRegistered(n) ? '✨' : ''}${D(n).name}` : `#${String(n).padStart(3, '0')}`;
      cell.appendChild(lbl);
      grid.appendChild(cell);
      paintThumbHd(c, n, !reg);
    }
  }

  function renderStarter() {
    const box = $('petStarterChoices');
    box.innerHTML = '';
    STARTERS.forEach((n) => {
      const b = document.createElement('button');
      b.type = 'button';
      b.className = 'pet-starter-btn';
      const c = document.createElement('canvas');
      c.width = 288; c.height = 288;
      b.appendChild(c);
      const s = document.createElement('span');
      s.textContent = D(n).name;
      b.appendChild(s);
      b.addEventListener('click', () => chooseStarter(n));
      box.appendChild(b);
      paintThumbHd(c, n, false);
    });
  }

  function bindUi() {
    canvas = $('petCanvas');
    ctx = canvas.getContext('2d');
    canvas.addEventListener('pointerdown', onCanvasDown);
    canvas.addEventListener('pointerup', onCanvasUp);
    canvas.addEventListener('pointerleave', () => { if (T.pressTimer) { clearTimeout(T.pressTimer); T.pressTimer = 0; } });

    document.querySelectorAll('#petActions button').forEach((b) => {
      b.addEventListener('click', () => {
        const a = b.dataset.act;
        if (a === 'berry') $('petBerryPick').classList.toggle('show');
        else $('petBerryPick').classList.remove('show');
        if (a === 'candy') feedCandy();
        if (a === 'play') startGame();
        if (a === 'train') startTraining();
        if (a === 'bath') clean();
        if (a === 'sleep') toggleLight();
      });
    });
    document.querySelectorAll('#petBerryPick button').forEach((b) => {
      b.addEventListener('click', () => {
        $('petBerryPick').classList.remove('show');
        feedBerry(Number(b.dataset.berry));
      });
    });
    document.querySelectorAll('.pet-subtab').forEach((b) => {
      b.addEventListener('click', () => {
        const target = b.dataset.panel;
        const wasActive = b.classList.contains('active');
        document.querySelectorAll('.pet-subtab').forEach((x) => x.classList.remove('active'));
        document.querySelectorAll('.pet-panel').forEach((x) => x.classList.remove('active'));
        if (wasActive) return;
        b.classList.add('active');
        $(target).classList.add('active');
        if (target === 'petPanelDex') renderDex();
        if (target === 'petPanelFicha') renderFicha();
        if (target === 'petPanelMedals') renderMedals();
      });
    });
    renderStarter();
    window.addEventListener('resize', fitCanvas);
    // durante el entrenamiento vale tocar en cualquier parte de la pantalla
    document.addEventListener('pointerdown', (ev) => {
      if (T.mode !== 'train' || !T.active) return;
      if (ev.target.closest && ev.target.closest('#petDialog')) return;
      ev.preventDefault();
      trainTap();
    }, { passive: false });
  }

  // lienzo a la resolución real de la pantalla (nítido en móviles con mucha densidad)
  function fitCanvas() {
    if (!canvas) return;
    const w = canvas.getBoundingClientRect().width;
    if (!w) return;
    const px = Math.round(w * Math.min(3, window.devicePixelRatio || 1));
    if (canvas.width !== px) { canvas.width = px; canvas.height = px; }
  }

  function setActive(on) {
    if (on === T.active) return;
    T.active = on;
    if (on) {
      requestAnimationFrame(fitCanvas);
      catchUp();
      refreshUi();
      requestAnimationFrame(frame);
    }
  }

  // APK nativo: cartas guardadas desde el escáner nativo mientras la mascota no se veía
  function consumeNativeCards() {
    try {
      const bridge = window.PokeVaultNative;
      if (!bridge || typeof bridge.takeSavedCards !== 'function') return;
      const names = JSON.parse(bridge.takeSavedCards() || '[]');
      names.forEach((name) => onCardSaved({ name }));
      if (names.length) refreshUi();
    } catch (_) {}
  }

  async function init() {
    const host = $('tab-pet');
    if (!host) return;
    if (!host.children.length) host.innerHTML = PET_HTML;
    try {
      const [dex, idx] = await Promise.all([
        fetch(asset('dex.json')).then((r) => r.json()),
        fetch(asset('mons/index.json')).then((r) => r.json())
      ]);
      DEX = [null];
      dex.forEach((r) => DEX.push({
        name: r[0], evolvesTo: r[1], evolveLevel: r[2], rarity: r[3], accent: r[4],
        hp: r[5], atk: r[6], def: r[7], spe: r[8], biome: r[9], type: r[10]
      }));
      DEX[0] = { name: '?', evolvesTo: 0, evolveLevel: 0, rarity: 1, atk: 50, def: 50, spe: 50, biome: 0 };
      SPRITE_INDEX = idx;
    } catch (err) {
      console.warn('No se pudieron cargar los datos de la mascota', err);
      return;
    }
    if (!load()) newEgg();
    catchUp();
    consumeNativeCards();
    if (!isEgg()) { preloadSprite(S.speciesId, S.shiny); preloadHd(S.speciesId, S.shiny); }
    bindUi();
    refreshUi();

    setInterval(() => { if (document.visibilityState === 'visible') catchUp(); }, 1000);
    document.addEventListener('visibilitychange', () => {
      if (document.visibilityState === 'visible') { catchUp(); consumeNativeCards(); }
      else save();
    });
    const panel = $('tab-pet');
    new MutationObserver(() => setActive(panel.classList.contains('active'))).observe(panel, { attributes: true, attributeFilter: ['class'] });
    setActive(panel.classList.contains('active'));
  }

  window.PokePet = { onCardSaved, _debug: () => ({ S, T, G, refreshUi }) };
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', init);
  else init();
})();
