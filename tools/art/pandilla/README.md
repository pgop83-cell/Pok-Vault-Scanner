# La pandilla
Personajes propios de PokéVault. `pandilla.js` dibuja cada fotograma como SVG a partir de la fase del ciclo (0 a 1, 3 segundos);
las partes (piernas, cuerpo, brazos, ojos, boca y efectos) se dibujan por separado dentro de cada función.
`node render.js <carpeta> [ancho]` saca los fotogramas en PNG transparente.

| Personaje | Quién es | Gesto (fase) |
|---|---|---|
| Tizo | Farolillo de fuego | Coge aire (.20-.33) y se ríe sujetándose la barriga mientras la llama se dispara (.30-.88) |
| Chof | Nube con botas de agua y su charco | Se agacha (.20-.36), salta (.33-.60) y salpica al caer (.60-.90) |
| Maceto | Maceta con melena de hojas | Coge impulso (.14-.30), gira soltando hojas (.26-.70) y acaba mareado (.67-.97) |

Fuera de esas fases respiran y parpadean, y el final empalma con el principio.
