/*
 * Saca la pandilla a fotogramas: node render.js <carpeta> [ancho]. Hace un PNG transparente por personaje y fotograma.
 * Con ffmpeg o img2webp se convierten en animaciones para la app.
 */
const { chromium } = require('playwright');
const fs = require('fs');
const path = require('path');
const pandilla = require('./pandilla.js');
const FRAMES = 75; // 3 segundos a 25 por segundo
(async () => {
  const out = process.argv[2], w = +(process.argv[3] || 400), h = Math.round(w * 560 / 520);
  const b = await chromium.launch();
  await Promise.all(Object.entries(pandilla).map(async ([name, draw]) => {
    fs.mkdirSync(path.join(out, name), { recursive: true });
    const p = await b.newPage({ viewport: { width: w, height: h } });
    await p.setContent('<style>*{margin:0}svg{display:block}</style><div id="c"></div>');
    for (let i = 0; i < FRAMES; i++) {
      await p.evaluate(s => { document.getElementById('c').innerHTML = s; }, `<svg width="${w}" height="${h}" viewBox="-20 -20 520 560">${draw(i / FRAMES)}</svg>`);
      await p.screenshot({ path: path.join(out, name, String(i).padStart(3, '0') + '.png'), omitBackground: true });
    }
  }));
  await b.close();
})();
