# PokéVault Scanner (`v1.0.0`)

Aplicación Web Progresiva (PWA) para escanear cartas Pokémon con la cámara del dispositivo, obtener su tasación en **Euros (€)** y almacenar un álbum digital local blindado contra borrados automáticos.

## Versión Actual
- **Versión:** `v1.0.0`
- **Archivo de control:** `VERSION`

## Características Principales
1. **Escáner con Cámara y Galería:** Captura cartas en tiempo real con marco guía adaptado a la proporción oficial Pokémon (63×88 mm) o sube fotos desde el dispositivo.
2. **Tasación en Euros (€):**
   - Búsqueda directa en la API oficial de **Pokémon TCG** con conversión automática a Euros (€).
   - Identificación opcional mediante **Gemini Vision** configurando tu API Key local en Ajustes.
3. **Álbum Local Inborrable (`IndexedDB` + `navigator.storage.persist`):**
   - Cada dispositivo conserva su propio álbum de forma aislada y persistente.
   - La aplicación nunca elimina ni sobrescribe cartas automáticamente; cualquier borrado exige confirmación expresa escribiendo `ELIMINAR`.
4. **Instalable y Offline:** Incluye `manifest.json` y `sw.js` listos para GitHub Pages.

## Despliegue en GitHub Pages
1. Sube todos los archivos de este repositorio a tu cuenta de GitHub.
2. Ve a **Settings → Pages**.
3. Selecciona la rama principal (`main`) y la carpeta raíz (`/root`).
4. Abre la URL HTTPS generada desde el móvil y pulsa **Añadir a pantalla de inicio / Instalar aplicación**.
