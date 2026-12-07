# PokéVault Scanner (`v1.3.0` — Agrupación por Tipos y Ordenación por PS o Precio)

Aplicación Web Progresiva (PWA) para jóvenes entrenadores: escanea cartas Pokémon con la cámara del dispositivo, consulta su valoración en **Euros (€)**, agrupa tu colección y ordénala por **Puntos de Vida (PS)** o **Precio**.

## Novedades en `v1.3.0`
- **Agrupación en el Álbum:** Permite ver todas las cartas juntas o agruparlas por **Tipo de Pokémon** (`Fuego`, `Agua`, `Planta`, `Rayo`, `Psíquico`, `Lucha`, `Oscuro`, `Metálico`, `Dragón`, `Incoloro`) o por **Tipo de Carta** (`Pokémon`, `Entrenador`, `Energía`).
- **Selección Múltiple de Grupos:** Permite activar uno o varios grupos simultáneamente con totales de cartas y valor en € por cada sección.
- **Ordenación por PS o Precio:** Ordena de mayor a menor o de menor a mayor por **Puntos de Vida (PS)**, **Precio (€)** o fecha.
- **Edición Rápida de Cartas:** Permite actualizar PS, tipo o precio de cartas ya guardadas sin borrarlas.
- **Autoactualización y Limpieza de Caché:** Comprueba `./VERSION` al abrirse y actualiza la app manteniendo intacto el álbum local en `IndexedDB`.
