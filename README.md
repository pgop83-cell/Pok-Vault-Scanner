# PokéVault Scanner (`v1.5.4` - Selección automática de la carta escaneada)

## Novedades en `v1.5.4`
- **La app elige sola la carta escaneada:** además del nombre y los PS, lee el número de colección de la parte de abajo (ej. `025/198`) y compara la ilustración con las cartas candidatas.
- **Opciones solo cuando hay dudas:** si la coincidencia es clara, la carta se rellena directamente y la lista queda oculta tras el botón "¿No es esta?". Si hay varias muy parecidas, se muestra la lista con la más probable marcada.
- **Funciona aunque no se lea el nombre:** con el número y el total de la colección se busca la carta igualmente.

## Novedades en `v1.5.3`
- **Eliminado el enlace externo a la app Google Lens:** Todo ocurre dentro de la propia aplicación sin pedirte instalar nada externo.
- **IA Visual de Google Integrada (Opcional, gratuita con clave de Google AI Studio en Ajustes):** Analiza la imagen de la carta directamente (reconociendo ilustración, nombre, PS, tipo, colección y rareza incluso con reflejos) y consulta los precios reales en euros automáticamente.
- **Motor Local Mejorado (Sin clave):** Recorta exactamente el marco de la carta y la franja superior del título en 3 filtros de contraste, y corrige errores de lectura por brillo comparando con un diccionario integrado de Pokémon.
