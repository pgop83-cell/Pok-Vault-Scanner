# PokéVault Scanner (`v1.6.0` - Mascota tamagotchi + selección automática de carta)

## Novedades en `v1.6.0`
- **Nueva pestaña Mascota:** un tamagotchi con los 151 Pokémon de 1.ª generación (y sus shiny), basado en [TamaPoke](https://github.com/socquique/TamaPoke) de Quique Tortosa.
  - Nace de un huevo (la primera vez eliges Bulbasaur, Charmander o Squirtle), tiene comida, alegría, energía y limpieza, sube un nivel por hora y evoluciona si lo cuidas bien.
  - Bayas (cada uno tiene su favorita secreta), chuches, baño, dormir, caricias, minijuego de la pokéball y saco de entrenamiento.
  - Racha diaria, vínculo, 8 medallas, Pokédex de criados, despedida, escapada o liberación, y huevos comunes, raros y legendarios.
  - Cada carta que guardas en el álbum alegra a la mascota (y más si es de su especie).
  - Pokémon en alta resolución (renders 3D de Pokémon HOME, unos 6 MB) con animaciones de andar, comer, dormir, saltar y golpear. Créditos y licencia en [`pet/LICENSE.md`](pet/LICENSE.md).
- **Arreglo:** la barra del escáner ya no aparece encima de las otras pestañas.


## Novedades en `v1.5.4`
- **La app elige sola la carta escaneada:** además del nombre y los PS, lee el número de colección de la parte de abajo (ej. `025/198`) y compara la ilustración con las cartas candidatas.
- **Opciones solo cuando hay dudas:** si la coincidencia es clara, la carta se rellena directamente y la lista queda oculta tras el botón "¿No es esta?". Si hay varias muy parecidas, se muestra la lista con la más probable marcada.
- **Funciona aunque no se lea el nombre:** con el número y el total de la colección se busca la carta igualmente.

## Novedades en `v1.5.3`
- **Eliminado el enlace externo a la app Google Lens:** Todo ocurre dentro de la propia aplicación sin pedirte instalar nada externo.
- **IA Visual de Google Integrada (Opcional, gratuita con clave de Google AI Studio en Ajustes):** Analiza la imagen de la carta directamente (reconociendo ilustración, nombre, PS, tipo, colección y rareza incluso con reflejos) y consulta los precios reales en euros automáticamente.
- **Motor Local Mejorado (Sin clave):** Recorta exactamente el marco de la carta y la franja superior del título en 3 filtros de contraste, y corrige errores de lectura por brillo comparando con un diccionario integrado de Pokémon.
