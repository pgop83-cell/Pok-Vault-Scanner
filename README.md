# PokéVault Scanner (`v1.4.3` - Corrección de Arranque de Cámara en Vivo)

Aplicación Web Progresiva (PWA) para jóvenes entrenadores: apunta con la cámara a una carta Pokémon y la app la detectará, fotografiará e identificará automáticamente (nombre, tipo, PS y precio en euros) 100 % gratis y sin claves.

## Novedades en `v1.4.3`
- **Reparación inmediata de la cámara:** Corrige un error de sintaxis en `app.js` que impedía que la cámara arrancara y dejaba la pantalla en negro con el mensaje *"Iniciando visión automática..."*.
- **Inicialización de vídeo blindada en Android/Chrome:** Fuerza la reproducción explícita (`video.play()`), incluye respaldo automático si la cámara trasera (`environment`) tarda en responder y carga el motor OCR bajo demanda para no retrasar el encendido de la cámara.

## Novedades anteriores (`v1.4.2`)
- **Detección Automática en Vivo (Manos Libres):** Dispara la captura sola al encuadrar y estabilizar la carta dentro del marco guía (`⚡ Auto-Escáner: ON/OFF`).
- **Identificación 100 % Gratuita (`Tesseract.js` + Pokédex TCG):** Sin API Key de Gemini ni suscripciones.
