# PokéVault para Android (Kotlin nativo)

Fase 0 del plan: app nativa con la cámara trasera (CameraX), marco de carta, enfoque al tocar y linterna.

## Cómo instalarla en el móvil
1. Cuando este código llega a `main`, GitHub compila el APK y lo publica en
   **Releases → "PokéVault Android (última versión)"** con el nombre `PokeVault.apk`.
2. Abre ese enlace desde el móvil, descarga `PokeVault.apk` y ábrelo.
3. Android pedirá permitir "instalar apps de origen desconocido" para el navegador; acéptalo solo esa vez.

En cada pull request el APK también queda como artefacto de la ejecución de "APK Android".

## Compilar a mano
```
cd android
./gradlew assembleDebug
```
Requiere JDK 17 y el SDK de Android (Android Studio lo instala).
