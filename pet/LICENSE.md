# Licencia del modo Mascota

El modo Mascota (carpeta `pet/` y `tools/build_pet_sprites.py`) es una adaptación a
JavaScript de **TamaPoke**, de Quique Tortosa y los colaboradores de TamaPoke:
https://github.com/socquique/TamaPoke

- **Código:** TamaPoke se publica bajo
  [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/). Esta
  adaptación se distribuye con la misma licencia: se puede copiar y modificar dando
  crédito a TamaPoke, **sin uso comercial**, y las versiones modificadas deben usar
  la misma licencia.
- **Sprites** (`pet/mons/*.png`): generados a partir de
  [PMD SpriteCollab](https://github.com/PMDCollab/SpriteCollab) (CC BY-NC 4.0). El
  crédito por especie y autor está en su
  [tracker.json](https://github.com/PMDCollab/SpriteCollab/blob/master/tracker.json).
- **Imágenes en alta resolución** (`pet/hd/*.webp`): renders 3D de Pokémon HOME
  tomados del repositorio [PokeAPI/sprites](https://github.com/PokeAPI/sprites)
  (`tools/build_pet_hd.py`). Son la imagen principal de la mascota; los sprites PMD se
  usan solo mientras cargan.
- **Datos de especies** (`pet/dex.json`): tomados de `dex.h` de TamaPoke (estadísticas
  base de la 1.ª generación de [PokéAPI](https://pokeapi.co)).

Pokémon y todos sus nombres, diseños y personajes son marcas y © de Nintendo,
Game Freak y The Pokémon Company. Este proyecto es personal y no comercial, y no
está afiliado ni respaldado por ninguna de ellas.

Para regenerar los sprites: `python3 tools/build_pet_sprites.py`.
