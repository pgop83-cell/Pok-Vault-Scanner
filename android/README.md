# PokéVault para Android (Kotlin nativo)

Fase 0 del plan: app nativa con la cámara trasera (CameraX), marco de carta, enfoque al tocar y linterna.

## Cómo instalarla en el móvil
1. Cuando este código llega a `main`, GitHub compila el APK y lo publica en
   **Releases → "PokéVault Android (última versión)"** con el nombre `PokeVault.apk`.
2. Abre ese enlace desde el móvil, descarga `PokeVault.apk` y ábrelo.
3. Android pedirá permitir "instalar apps de origen desconocido" para el navegador; acéptalo solo esa vez.

En cada pull request el APK también queda como artefacto de la ejecución de "APK Android".

## Choque de Baúles (combates entre dos móviles)
Juego propio de acción en directo, desde **Mi baúl**. Cada uno elige hasta 3 Pokémon leídos con la cámara;
uno crea la sala y el otro escribe el código de 6 caracteres. Las cartas fabrican chispas que se lanzan
con el dedo a la pantalla del rival, que puede explotarlas o devolverlas. Cada móvil manda en su propio
campo, así que aguanta conexiones lentas. También se puede practicar contra la app.
- **Misma wifi:** los móviles se conectan directamente (puerto TCP 47823). El código lleva la dirección.
- **Otra casa:** los mensajes pasan cifrados por un servidor MQTT público y gratuito
  (test.mosquitto.org y, si falla, broker.hivemq.com). No hay cuentas, pero tampoco garantía de que
  esos servidores estén siempre disponibles.

Las reglas y la conexión están en `core/.../duel` y se prueban sin móvil: `./gradlew :core:test`.
Para probar también internet: `DUEL_TEST_BROKERS=public ./gradlew :core:test`.

## Compilar a mano
```
cd android
./gradlew assembleRelease
```
Requiere JDK 17 y el SDK de Android (Android Studio lo instala).

## Firma
El APK se firma con la llave propia de PokeVault (`CN=PokeVault`), no con la de depuración de Android,
para que Play Protect no lo marque como app desconocida. Si están los secretos
`POKEVAULT_KEYSTORE_BASE64`, `POKEVAULT_KEYSTORE_PASSWORD`, `POKEVAULT_KEY_ALIAS` y `POKEVAULT_KEY_PASSWORD`
se usan; si no, `android/pokevault-sideload.keystore` (contraseña y alias `pokevault`).
No cambies de llave: el móvil solo acepta actualizaciones firmadas con la misma.
