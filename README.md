# PokéVault Scanner (`v1.4.0` — Botones Pulsadores de Ordenación + Pack Completo de Iconos Pokémon)

Aplicación Web Progresiva (PWA) para jóvenes entrenadores: escanea cartas Pokémon con la cámara del dispositivo, consulta su valoración en **Euros (€)**, agrupa tu colección y ordénala con botones táctiles por **Puntos de Vida (PS)** o **Precio**.

## Novedades en `v1.4.0`
- **Botones Pulsadores de Ordenación (`pressed`):** Sustituye el desplegable de ordenación por 5 botones grandes tipo consola (**Más Vida PS ↑**, **Menos Vida PS ↓**, **Más Caras € ↑**, **Más Baratas € ↓** y **Más recientes**) en los que el botón activo se queda hundido y resaltado en amarillo mientras los demás permanecen elevados.
- **26 Iconos Personalizados Temática Pokémon en `/icons`:** Incluye `pokeball.svg`, `greatball.svg`, `ultraball.svg`, `masterball.svg`, los 10 iconos de energía elemental (`type-fuego.svg`, `type-agua.svg`, `type-planta.svg`, `type-rayo.svg`, `type-psiquico.svg`, `type-lucha.svg`, `type-oscuro.svg`, `type-metalico.svg`, `type-dragon.svg`, `type-incoloro.svg`), categorías (`cat-pokemon.svg`, `cat-entrenador.svg`, `cat-energia.svg`), navegación, estadísticas (`stat-hp.svg`, `stat-euro.svg`, `star-fav.svg`) y medallas (`badge-huevo.svg`, `badge-mochila.svg`, `badge-brillante.svg`, `badge-corona.svg`).
- **Autoactualización y Limpieza de Caché:** Comprueba `./VERSION` al abrirse, precachea todos los iconos nuevos y mantiene intacto el álbum local en `IndexedDB`.
