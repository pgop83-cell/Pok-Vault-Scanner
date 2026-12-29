/*
 * La pandilla: personajes propios de PokéVault, dibujados y animados con fórmulas.
 * Cada función recibe la fase del ciclo (0 a 1) y devuelve el SVG de ese fotograma, en una caja de 480 x 560 con el suelo en y=500.
 */
const INK = '#3B1F52', TAU = Math.PI * 2;
const clamp = (v, a = 0, b = 1) => Math.min(b, Math.max(a, v));
const ease = (a, b, t) => { const k = clamp((t - a) / (b - a)); return k * k * (3 - 2 * k); };
/** Sube entre a y b, se mantiene y baja entre c y d. */
const hold = (a, b, c, d, t) => ease(a, b, t) * (1 - ease(c, d, t));
const lerp = (a, b, k) => a + (b - a) * k;
const f = n => n.toFixed(1);
const path = (d, fill, sw = 9, extra = '') => `<path d="${d}" fill="${fill}" stroke="${INK}" stroke-width="${sw}" stroke-linejoin="round" stroke-linecap="round" ${extra}/>`;
const plain = (d, fill, op = 1) => `<path d="${d}" fill="${fill}" opacity="${op}"/>`;
const oval = (x, y, rx, ry, fill, sw = 0) => `<ellipse cx="${f(x)}" cy="${f(y)}" rx="${f(rx)}" ry="${f(ry)}" fill="${fill}" ${sw ? `stroke="${INK}" stroke-width="${sw}"` : ''}/>`;
const group = (s, tr) => `<g transform="${tr}">${s}</g>`;
/** Aplasta o estira desde el suelo sin perder volumen. */
const squash = (s, k, y = 500, x = 240) => group(s, `translate(${x} ${y}) scale(${f(100 + k * 60) / 100} ${f(100 - k * 70) / 100}) translate(${-x} ${-y})`);
const shadow = (w, op = .22) => oval(240, 503, w, w * .13, `rgba(43,15,85,${op})`);

/** Brazo o pierna: una curva gorda con borde. */
function limb(x1, y1, cx, cy, x2, y2, color, w = 20) {
  const d = `M${f(x1)},${f(y1)} Q${f(cx)},${f(cy)} ${f(x2)},${f(y2)}`;
  return `<path d="${d}" fill="none" stroke="${INK}" stroke-width="${w + 15}" stroke-linecap="round"/><path d="${d}" fill="none" stroke="${color}" stroke-width="${w}" stroke-linecap="round"/>`;
}

/** Ojos: abiertos (con parpadeo), contentos (^ ^) o mareados. */
function eyes(x, y, gap, r, mood, blink = 1, look = 0) {
  return [-1, 1].map(s => {
    const cx = x + s * gap;
    if (mood === 'feliz') return `<path d="M${f(cx - r * .8)},${f(y + r * .35)} Q${f(cx)},${f(y - r * .95)} ${f(cx + r * .8)},${f(y + r * .35)}" fill="none" stroke="${INK}" stroke-width="10" stroke-linecap="round"/>`;
    if (mood.startsWith('mareo')) {
      const turn = +mood.slice(5) * s;
      let d = '';
      for (let i = 0; i <= 26; i++) { const a = i * .55 + turn, q = r * .95 * i / 26; d += `${i ? 'L' : 'M'}${f(cx + q * Math.cos(a))},${f(y + q * Math.sin(a))} `; }
      return oval(cx, y, r * 1.05, r * 1.15, '#fff', 7) + `<path d="${d}" fill="none" stroke="${INK}" stroke-width="5" stroke-linecap="round"/>`;
    }
    const h = r * 1.25 * Math.max(blink, .08);
    if (blink < .25) return `<path d="M${f(cx - r * .8)},${f(y)} H${f(cx + r * .8)}" stroke="${INK}" stroke-width="9" stroke-linecap="round"/>`;
    return oval(cx, y, r, h, '#fff', 7) + oval(cx + look * r * .3 - s * r * .16, y + r * .12, r * .56, h * .6, INK) + oval(cx + look * r * .3 - s * r * .16 + r * .2, y - h * .2, r * .2, r * .24, '#fff');
  }).join('');
}

function mouth(x, y, w, open, tongue = '#FF7D9C') {
  if (open < .12) return `<path d="M${f(x - w * .6)},${f(y)} Q${f(x)},${f(y + w * .55)} ${f(x + w * .6)},${f(y)}" fill="none" stroke="${INK}" stroke-width="8" stroke-linecap="round"/>`;
  const h = w * 1.5 * open, id = `m${Math.round(x * 7 + y * 13 + w * 100 + open * 1e4)}`;
  const d = `M${f(x - w)},${f(y)} Q${f(x)},${f(y + w * .22)} ${f(x + w)},${f(y)} Q${f(x + w * .8)},${f(y + h)} ${f(x)},${f(y + h)} Q${f(x - w * .8)},${f(y + h)} ${f(x - w)},${f(y)}Z`;
  return `<clipPath id="${id}"><path d="${d}"/></clipPath>` + path(d, '#7A1F45', 8) + `<g clip-path="url(#${id})">${oval(x, y + h * 1.02, w * .62, h * .42, tongue)}</g>` + `<path d="${d}" fill="none" stroke="${INK}" stroke-width="8" stroke-linejoin="round"/>`;
}
const cheeks = (x, y, gap, c) => oval(x - gap, y, 17, 11, c) + oval(x + gap, y, 17, 11, c);

/** Llama con puntas que bailan; h es la altura. */
function flame(x, y, w, h, t, fill, sw) {
  const tip = i => Math.sin(t * TAU * 6 + i * 2.1) * w * .08;
  return path(`M${f(x - w)},${f(y)} C${f(x - w * 1.25)},${f(y - h * .35)} ${f(x - w * .8 + tip(0))},${f(y - h * .45)} ${f(x - w * .82 + tip(1))},${f(y - h * .74)}
    C${f(x - w * .5)},${f(y - h * .62)} ${f(x - w * .42)},${f(y - h * .5)} ${f(x - w * .36)},${f(y - h * .46)} C${f(x - w * .3)},${f(y - h * .75)} ${f(x + tip(2))},${f(y - h * .8)} ${f(x + w * .12 + tip(3) * 2)},${f(y - h)}
    C${f(x + w * .42)},${f(y - h * .78)} ${f(x + w * .3)},${f(y - h * .58)} ${f(x + w * .44)},${f(y - h * .44)} C${f(x + w * .56)},${f(y - h * .5)} ${f(x + w * .7)},${f(y - h * .58)} ${f(x + w * .84 + tip(4))},${f(y - h * .68)}
    C${f(x + w * .86)},${f(y - h * .42)} ${f(x + w * 1.22)},${f(y - h * .3)} ${f(x + w)},${f(y)}Z`, fill, sw, sw ? '' : 'stroke="none"');
}

/** TIZO: un farolillo travieso. Cuando se ríe, la llama de la cabeza se le dispara. */
function tizo(t) {
  const laugh = hold(.3, .37, .78, .88, t), gulp = hold(.2, .27, .29, .33, t);
  const ha = Math.sin(t * TAU * 9) * laugh, breathe = Math.sin(t * TAU * 2) * (1 - laugh);
  const lift = -Math.abs(ha) * 14, h = 120 + breathe * 6 - gulp * 45 + laugh * (72 + Math.sin(t * TAU * 11) * 18);
  let s = '';
  // Piernas y zapatillas
  for (const k of [-1, 1]) s += limb(240 + k * 40, 430, 240 + k * 44, 458, 240 + k * 48, 478, '#5B4B8A', 18) + path(`M${240 + k * 48 - 32},500 Q${240 + k * 48 - 34},470 ${240 + k * 48},470 Q${240 + k * 48 + 34},470 ${240 + k * 48 + 32},500Z`, '#38C6B4', 8);
  let b = flame(240, 226, 76, h, t, '#FF7A1F', 9) + flame(240, 224, 48, h * .66, t + .13, '#FFD23B', 0) + flame(240, 222, 24, h * .36, t + .3, '#FFF6C9', 0);
  // Tapa, cristal y base del farol
  b += path('M150,246 Q136,346 160,418 H320 Q344,346 330,246Z', '#FFB03A') + plain('M304,250 Q330,346 306,414 H316 Q340,346 326,250Z', '#E9741A') + plain('M166,262 Q156,330 166,392 L178,392 Q170,330 180,262Z', '#fff', .55);
  b += path('M134,250 Q134,214 172,212 H308 Q346,214 346,250Z', '#6C5AA8') + plain('M152,238 Q156,224 178,223 H226 V231 H180 Q164,232 162,240Z', '#fff', .45);
  b += path('M146,414 H334 Q342,414 340,426 L334,444 Q332,452 322,452 H158 Q148,452 146,444 L140,426 Q138,414 146,414Z', '#6C5AA8');
  b += cheeks(240, 348, 62, '#FF6B4A') + eyes(240, 312, 38, 24, laugh > .5 ? 'feliz' : 'normal', t > .1 && t < .135 ? .1 : 1 - gulp * .5) + mouth(240, 346, 26, laugh * (.8 + ha * .2) + gulp * .2);
  // Brazos: colgando, o sujetándose la barriga de la risa
  for (const k of [-1, 1]) {
    const hx = lerp(240 + k * 134, 240 + k * 62, laugh), hy = lerp(392 + breathe * 5, 394 + ha * 6, laugh);
    b += limb(240 + k * 98, 334, 240 + k * 148, 350, hx, hy, '#6C5AA8') + oval(hx, hy, 20, 19, '#fff', 8);
  }
  s += group(squash(b, gulp * .22 + ha * .06 + breathe * .02, 452), `translate(0 ${f(lift)}) rotate(${f(ha * 3)} 240 452)`);
  // Chispas que saltan
  for (let i = 0; i < 12; i++) {
    const k = ((t - .34 - i * .035) / .3), a = i * 2.4;
    if (k > 0 && k < 1) s += star(240 + Math.sin(a) * (40 + 150 * k), 150 - 120 * k + 90 * k * k, 13 * (1 - k) + 3, i % 2 ? '#FFD23B' : '#FF7A1F', k * 200);
  }
  return shadow(112) + s;
}

function star(x, y, r, c, rot) {
  let d = '';
  for (let i = 0; i < 8; i++) { const a = i * Math.PI / 4, q = i % 2 ? r * .42 : r; d += `${i ? 'L' : 'M'}${f(q * Math.cos(a))},${f(q * Math.sin(a))} `; }
  return `<path d="${d}Z" transform="translate(${f(x)} ${f(y)}) rotate(${f(rot)})" fill="${c}" stroke="${INK}" stroke-width="3.5" stroke-linejoin="round"/>`;
}

/** CHOF: una nube pequeña con botas de agua. Salta y al caer se monta el charco. */
function chof(t) {
  const crouch = hold(.2, .3, .31, .36, t), air = clamp((t - .33) / .27), up = t > .33 && t < .6 ? Math.sin(air * Math.PI) : 0;
  const land = hold(.595, .62, .64, .78, t), joy = hold(.36, .42, .84, .92, t), breathe = Math.sin(t * TAU * 2) * (1 - joy);
  const y = -up * 135;
  let s = oval(240, 502, 150 + land * 24, 21 + land * 5, '#59C8F2', 7) + oval(222, 497, 70, 6, '#BDEEFF');
  // Ondas
  const w = (t - .6) / .3;
  if (w > 0 && w < 1) s += `<ellipse cx="240" cy="502" rx="${f(110 + 100 * w)}" ry="${f(15 + 14 * w)}" fill="none" stroke="#BDEEFF" stroke-width="${f(9 * (1 - w))}"/>`;
  let b = '';
  for (const k of [-1, 1]) {
    const kick = up * k * 16;
    b += limb(240 + k * 40, 412, 240 + k * 44, 436, 240 + k * 46 + kick, 452, '#8FA6E8', 18);
    b += path(`M${f(240 + k * 46 + kick - 24)},448 H${f(240 + k * 46 + kick + 24)} L${f(240 + k * 46 + kick + 26 + (k > 0 ? 14 : 0))},500 H${f(240 + k * 46 + kick - 26 - (k < 0 ? 14 : 0))}Z`, '#FFD23B', 8) + plain(`M${f(240 + k * 46 + kick - 16)},458 h9 v30 h-9Z`, '#fff', .6);
  }
  // Brazos por detrás del cuerpo
  for (const k of [-1, 1]) {
    const hx = 240 + k * lerp(150, 158, joy), hy = lerp(372 + breathe * 6, 226 + Math.sin(t * TAU * 8) * 10, joy);
    b += limb(240 + k * 96, 340, 240 + k * 148, lerp(350, 316, joy), hx, hy, '#C9D8FF') + oval(hx, hy, 19, 19, '#EAF1FF', 8);
  }
  // Cuerpo de nube
  b += path('M158,418 C104,424 86,366 122,338 C100,286 146,246 188,262 C206,208 288,204 306,258 C356,248 388,296 360,340 C392,372 368,424 322,418 Q240,434 158,418Z', '#EAF1FF');
  b += plain('M160,413 C124,414 108,388 116,362 C140,398 200,392 240,398 C290,404 340,396 366,362 C370,392 350,416 322,413 Q240,428 160,413Z', '#B9CBF7');
  b += plain('M142,292 C150,272 172,266 186,274 C170,278 156,290 152,306Z', '#fff') + plain('M208,246 C224,226 250,224 264,230 C242,234 226,242 218,256Z', '#fff');
  // Capucha de chubasquero
  b += path('M176,268 C176,196 304,190 312,262 Q330,268 330,282 Q246,248 156,286 Q154,272 176,268Z', '#FF6B8B') + oval(246, 206, 15, 14, '#FFD23B', 8) + plain('M194,254 C200,222 226,214 244,214 C222,224 210,238 208,254Z', '#fff', .5);
  b += cheeks(240, 356, 66, '#FF9DB8') + eyes(240, 322, 38, 23, joy > .5 && t > .6 ? 'feliz' : 'normal', t > .1 && t < .135 ? .1 : 1, 0) + mouth(240, 354, 24, Math.max(joy * .85, crouch * .15));
  s += `<g transform="translate(0 ${f(y)})">${squash(b, crouch * .3 + land * .26 - up * .1 + breathe * .02)}</g>`;
  // Salpicaduras
  for (let i = 0; i < 16; i++) {
    const k = (t - .6) / (.24 + (i % 4) * .03), a = Math.PI * (.08 + .84 * i / 15), v = 95 + (i * 37 % 60);
    if (k > 0 && k < 1) {
      const x = 240 + Math.cos(a) * (120 + v * k), yy = 490 - (40 + Math.sin(a) * v * 2.6) * 4 * k * (1 - k) * .8, r = 17 - 6 * k;
      s += path(`M${f(x)},${f(yy - r * 1.7)} Q${f(x + r * 1.3)},${f(yy)} ${f(x)},${f(yy + r)} Q${f(x - r * 1.3)},${f(yy)} ${f(x)},${f(yy - r * 1.7)}Z`, '#59C8F2', 5);
    }
  }
  return s;
}

const LEAF = 'M0,0 C-26,-18 -24,-58 0,-78 C24,-58 26,-18 0,0Z';
function leaf(x, y, rot, k, c) {
  return `<g transform="translate(${f(x)} ${f(y)}) rotate(${f(rot)}) scale(${k.toFixed(2)})">${path(LEAF, c, 9 / Math.max(k, .5))}<path d="M0,-8 V-56" stroke="${INK}" stroke-width="4" opacity=".45" stroke-linecap="round"/></g>`;
}

/** MACETO: una maceta con mucha melena. Gira como una peonza, suelta hojas y acaba mareado. */
function maceto(t) {
  const wind = hold(.14, .24, .25, .3, t), k = ease(.26, .7, t), angle = k * TAU * 4, spin = hold(.26, .33, .62, .7, t);
  const dizzy = hold(.67, .71, .92, .97, t), breathe = Math.sin(t * TAU * 2) * (1 - spin);
  const cos = Math.cos(angle), front = cos > -.05, side = Math.sin(angle);
  const lean = wind * -9 + dizzy * Math.sin(t * TAU * 5) * 8 + spin * Math.sin(t * TAU * 6) * 4;
  let s = '';
  let b = '';
  for (const q of [-1, 1]) {
    const x = 240 + q * lerp(40, 26, spin);
    b += limb(x, 446, x, 460, x, 474, '#7FBF4D', 17) + path(`M${f(x - 28)},500 Q${f(x - 30)},472 ${f(x)},472 Q${f(x + 30)},472 ${f(x + 28)},500Z`, '#8E6CEF', 8);
  }
  // Melena de hojas: se abre con el giro
  const mane = [[-92, .9, '#3FA84B'], [92, .9, '#3FA84B'], [-64, 1.12, '#56C25A'], [64, 1.12, '#56C25A'], [-36, 1.3, '#3FA84B'], [36, 1.3, '#3FA84B'], [-12, 1.42, '#7ED957'], [14, 1.36, '#56C25A']];
  for (const [r, z, c] of mane) b += leaf(240 + r * .55, 276, r * (1 + spin * .22) + Math.sin(t * TAU * 3 + r) * (3 + dizzy * 8) - side * spin * 10, z, c);
  // Brazos
  for (const q of [-1, 1]) {
    const hx = 240 + q * lerp(130, 172, spin) * (spin > .5 ? Math.max(.45, Math.abs(cos)) : 1), hy = lerp(400 + breathe * 5, 322, spin) - dizzy * 20;
    b += limb(240 + q * 84, 350, 240 + q * 132, lerp(366, 334, spin), hx, hy, '#7FBF4D') + oval(hx, hy, 19, 19, '#A6E37A', 8);
  }
  // Maceta
  b += path('M150,296 H330 L310,440 Q308,452 296,452 H184 Q172,452 170,440Z', '#E8774F') + plain('M292,300 H325 L306,438 Q304,447 294,447 H268 Q288,380 292,300Z', '#C4553A');
  b += path('M138,266 H342 Q350,266 350,276 V296 Q350,308 340,308 H140 Q130,308 130,296 V276 Q130,266 138,266Z', '#F6916A') + plain('M146,276 H250 V285 H146Z', '#fff', .5);
  if (front) {
    const dx = side * 62, sx = Math.max(.3, Math.abs(cos));
    b += group(cheeks(240, 392, 58, '#FF9C7D') + eyes(240, 356, 34, 22, dizzy > .4 ? 'mareo' + f(t * 40) : spin > .5 ? 'feliz' : 'normal', t > .05 && t < .085 ? .1 : 1) + mouth(240, 390, 22, Math.max(spin * .8, dizzy * .35)), `translate(${f(240 + dx)} 0) scale(${sx.toFixed(2)} 1) translate(-240 0)`);
  } else b += path(`M240,350 l9,18 20,3 -15,14 4,20 -18,-10 -18,10 4,-20 -15,-14 20,-3Z`, '#FFD23B', 6);
  // Rayas de velocidad
  if (spin > .3) for (const [yy, w, o] of [[330, 178, 0], [410, 150, 2], [470, 120, 4]]) {
    const p = angle * 1.0 + o;
    s += `<path d="M${f(240 - w)},${yy} Q240,${yy + 46} ${f(240 + w)},${yy}" fill="none" stroke="#fff" stroke-width="7" stroke-linecap="round" stroke-dasharray="70 90" stroke-dashoffset="${f(-p * 60)}" opacity="${f(spin * .8)}"/>`;
  }
  s = squash(group(b, `rotate(${f(lean)} 240 500)`), wind * .16 + breathe * .02 - spin * .05) + s;
  // Hojas que salen volando y caen planeando
  for (let i = 0; i < 12; i++) {
    const q = (t - .32 - i * .022) / .42, dir = i % 2 ? 1 : -1;
    if (q > 0 && q < 1) s += leaf(240 + dir * (70 + (60 + i * 11) * Math.sqrt(q)) + Math.sin(q * 9 + i) * 14, 220 - Math.sin(Math.min(1, q * 1.6) * Math.PI / 2) * (60 + i * 7) + q * q * 330, q * 360 * dir + i * 40, .46 * (q > .85 ? (1 - q) / .15 : 1) + .01, ['#7ED957', '#56C25A', '#3FA84B'][i % 3]);
  }
  // Estrellitas de mareo
  if (dizzy > .1) for (let i = 0; i < 3; i++) { const a = t * TAU * 3 + i * TAU / 3; s += star(240 + Math.cos(a) * 92, 150 + Math.sin(a) * 20, 14 * dizzy, '#FFD23B', a * 60); }
  return shadow(104) + s;
}

const PANDILLA = { tizo, chof, maceto };
if (typeof module !== 'undefined') module.exports = PANDILLA;
