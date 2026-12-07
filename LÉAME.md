# PokéVault Scanner (`v1.4.1` - Corrección del Bucle de Comprobación de Versión)

Aplicación Web Progresiva (PWA) para jóvenes entrenadores: escanea cartas Pokémon con la cámara del dispositivo, consulta su valoración en **Euros (€)**, agrupa tu colección y ordénala con botones táctiles por **Puntos de Vida (PS)** o **Precio**.

## Novedades en `v1.4.1`
- **Fin del bucle de comprobación de versión:** Si `VERSION` coincide con `APP_VERSION` (`v1.4.1`), la app detiene inmediatamente la comprobación, limpia únicamente cachés obsoletas y evita cualquier recarga o búsqueda adicional.
- **Protección anti-bucle en recargas (`sessionStorage`):** Si se detecta una versión nueva, aplica una única recarga controlada para evitar bucles infinitos incluso ante cachés intermedias del navegador o del Service Worker.
- **Comprobación manual inteligente en Ajustes:** El botón **Buscar Actualización y Limpiar Caché** verifica primero si existe una versión superior; si ya estás en la última versión, muestra confirmación en pantalla sin recargar la página.

## Novedades anteriores (`v1.4.0`)
- **Botones Pulsadores de Ordenación (`pressed`):** 5 botones táctiles tipo consola para ordenar por **Más Vida PS ↑**, **Menos Vida PS ↓**, **Más Caras € ↑**, **Más Baratas € ↓** y **Más recientes**.
- **26 Iconos Personalizados Temática Pokémon en `/icons`:** Incluye Poké Balls, energías elementales, categorías, navegación, estadísticas y medallas.
