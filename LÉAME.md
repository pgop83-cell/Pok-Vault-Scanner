# PokéVault Scanner (`v1.4.2` - Escáner Automático en Vivo 100% Gratuito)

Aplicación Web Progresiva (PWA) para jóvenes entrenadores: apunta con la cámara a una carta Pokémon y la app la detectará, fotografiará e identificará automáticamente (nombre, tipo, PS y precio en euros) sin API keys ni costes.

## Novedades en `v1.4.2`
- **Detección Automática en Vivo (Manos Libres):** Al encuadrar una carta dentro del marco guía y mantenerla estable ~1 segundo, la cámara dispara la captura automáticamente sin pulsar ningún botón. Incluye interruptor rápido **⚡ Auto-Escáner: ON/OFF**.
- **Identificación 100% Gratuita y Sin Claves (`Tesseract.js` + Pokédex TCG):** Elimina por completo la necesidad de API Key de Gemini. Lee el encabezado de la carta directamente en el dispositivo (nombre y PS) y consulta al instante la base pública de Pokémon TCG para rellenar tipo, colección, número y precio en euros (€).
- **Lectura Automática también desde Galería o Foto Manual:** Tanto al subir una imagen de la galería como al usar **Foto Manual**, lanza el reconocimiento gratuito automáticamente.

## Novedades anteriores (`v1.4.1`)
- **Fin del bucle de comprobación de versión:** Detiene la búsqueda de actualizaciones en cuanto detecta que ya se está ejecutando la última versión.
