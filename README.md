# LumaCine

Reproductor de video local modular para Android construido con **Kotlin**, **Jetpack Compose** y **Material Design 3**, diseñado con superficies de cristal translúcido dinámico, animaciones fluidas a 120 FPS, motor **Media3 + FFmpeg**, soporte de subtítulos externos, modo Picture-in-Picture (PiP), estadísticas de visualización y catalogación inteligente de metadatos.

---

## Características principales

- **Catálogo local estilo streaming**: Agrupación automática de películas, series y anime por temporadas y episodios (`CatalogGrouper` y `MediaClassifier`), sección *Seguir viendo*, vista destacada y detalle de títulos.
- **Plugins Kino para videos**: Explora catálogos de películas y anime o instala un plugin mediante `owner/repo` o URL del manifiesto. Al activar un plugin se selecciona y carga su Inicio; si falla o se agota el tiempo, se detiene el indicador y se muestra el error. Los ajustes de texto, contraseña y selección están disponibles; también se pueden buscar películas o series/anime, abrir episodios y reproducirlos. Antes de instalar, revisa y aprueba individualmente los hosts a los que el código de terceros puede conectarse. El runtime cubre parcialmente `apiVersion` hasta 7 (`kino.config.get`, `kino.fetch` binario/Base64 y AES-GCM), requiere Android 10 o superior y mantiene los hosts aprobados como límite incluso cuando el manifiesto pide hosts ilimitados. Plugins que requieren navegador integrado, otras APIs o capacidades no implementadas pueden no funcionar. Esto no representa soporte completo de API 1–20.
- **Barra superior de filtros y búsqueda morfing**: Selector de categorías (*Todo*, *Películas*, *Series*, *Anime*) sobre cristal esmerilado con indicador deslizante animado y búsqueda horizontal expansible que oculta suavemente los filtros al activarse.
- **Reproductor Media3 + FFmpeg**: Decodificación prioritaria por hardware con respaldo por software mediante `nextlib-media3ext`, ajuste de relación de aspecto, velocidad de reproducción, gestos de brillo/volumen/avance y soporte Picture-in-Picture.
- **Subtítulos y miniaturas**: Carga de subtítulos externos (`.srt`, `.vtt`, `.ass`), generación en caché de miniaturas y extracción de color acento dinámico (`androidx.palette`).
- **Motor de metadatos e IA opcional**: Lectura/escritura SAF + archivos `.nfo`, consulta a catálogos abiertos (AniList, TVMaze, iTunes/Open Movie) e identificación opcional mediante **Gemini REST API** usando la API key gratuita configurada por el usuario en Ajustes.
- **Personalización visual y estadísticas**: Modos de fondo (*Obsidiana Dinámico*, *AMOLED Puro*, *Deep Slate*, *Claro Perla*), acentos globales, control de opacidad/desenfoque, perfiles de movimiento (*120 Hz*, *Reducido*, *Instantáneo*) y panel de estadísticas de reproducción.

---

## Qué necesitas instalar en tu PC para compilar

1. **Java Development Kit (JDK) 21** (recomendado: **Eclipse Temurin 21** o **OpenJDK 21**).
   - Gradle `9.3.1` y AGP `9.1.1` requieren JDK 21 para ejecutarse (el bytecode compilado de la app apunta a **Java 11**).
2. **Android Studio** (versión reciente con soporte para AGP 9.x / SDK 36) o **Android Command-line Tools**.
3. **Componentes del Android SDK** (desde *Settings → Languages & Frameworks → Android SDK* en Android Studio):
   - **Android SDK Platform 36** (`compileSdk = 36`, minor API level `1`)
   - **Android SDK Build-Tools 36.0.0**
   - **Android SDK Platform-Tools**
4. **Git** (para clonar el repositorio) y **conexión a Internet** en la primera compilación para descargar artefactos desde Google Maven y Maven Central.

---

## Versiones del stack y dependencias

| Componente | Versión |
|---|---|
| **Application ID** | `com.aistudio.lumacine.vkqrmz` |
| **Gradle Wrapper** | `9.3.1` |
| **Android Gradle Plugin (AGP)** | `9.1.1` |
| **Kotlin** | `2.4.21` |
| **KSP (Kotlin Symbol Processing)** | `2.3.14` |
| **JDK (Entorno de compilación)** | `21` (Source/Target `Java 11`) |
| **Compile SDK / Target SDK** | `36` (`minorApiLevel = 1`) |
| **Min SDK** | `24` (Android 7.0) |
| **Jetpack Compose BOM** | `2024.09.00` |
| **AndroidX Core KTX** | `1.18.0` |
| **Activity Compose** | `1.10.1` |
| **Lifecycle (Runtime / ViewModel Compose)** | `2.8.7` |
| **Navigation Compose** | `2.8.9` |
| **Room (Runtime / KTX / Compiler)** | `2.7.0` |
| **DataStore Preferences** | `1.1.7` |
| **DocumentFile (SAF)** | `1.1.0` |
| **Palette KTX** | `1.0.0` |
| **Media3 (ExoPlayer / UI Compose / Common / Extractor)** | `1.11.1` |
| **NextLib Media3 FFmpeg (`nextlib-media3ext`)** | `1.11.1-0.19.0` |
| **Coil Compose** | `2.7.0` |
| **OkHttp** | `4.10.0` |
| **Kotlinx Coroutines (Core / Android)** | `1.10.2` |
| **Kotlinx Serialization JSON** | `1.8.0` |
| **Secrets Gradle Plugin** | `2.0.1` |
| **Google Services Plugin** | `4.5.0` (`missingGoogleServicesStrategy = WARN`) |
| **JUnit / Robolectric / Coroutines Test** | `4.13.2` / `4.16.1` / `1.10.2` |
| **AndroidX Test (Core / JUnit / Runner / Espresso)** | `1.6.1` / `1.3.0` / `1.6.2` / `3.7.0` |

---

## Configuración inicial en tu PC

### 1. Archivo de secretos (`.env` / `.env.example`)
El módulo `:app` utiliza `com.google.android.libraries.mapsplatform.secrets-gradle-plugin` configurado para leer `.env` y usar `.env.example` como respaldo:

- `.env.example` ya está incluido en la raíz del proyecto.
- Si deseas definir variables locales, crea un archivo `.env` en la raíz (ignorado por Git):
  ```properties
  GEMINI_API_KEY=tu_api_key_opcional
  ```
- Nota: La API key de Gemini también puede ingresarse y guardarse directamente dentro de la app desde **Ajustes → Motor IA y Metadatos**.

### 2. SDK local (`local.properties`)
Al abrir el proyecto en Android Studio, el IDE creará `local.properties` automáticamente. Si compilas desde terminal sin Android Studio, define `ANDROID_SDK_ROOT` o crea `local.properties` en la raíz:
```properties
sdk.dir=/ruta/a/tu/Android/Sdk
```

### 3. Firma de compilación (`debug.keystore` y `release`)
- **Debug (`debugConfig`)**: `app/build.gradle.kts` apunta a `${rootDir}/debug.keystore` con alias `androiddebugkey` y contraseña `android`.
  - Si el archivo `debug.keystore` no existe en la raíz al clonar el repositorio, puedes copiar el de tu PC (`~/.android/debug.keystore` en Linux/macOS o `%USERPROFILE%\.android\debug.keystore` en Windows) hacia la raíz del proyecto, o generar uno nuevo con:
    ```bash
    keytool -genkey -v -keystore debug.keystore -storepass android -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
    ```
- **Release**: Toma la firma desde variables de entorno (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`) con alias `upload`.

---

## Comandos para compilar y probar

Ejecuta los comandos desde la raíz del proyecto:

### Compilar APK Debug
- **Linux / macOS**:
  ```bash
  ./gradlew assembleDebug
  ```
- **Windows (PowerShell / CMD)**:
  ```bat
  gradlew.bat assembleDebug
  ```
El APK generado quedará en:
`app/build/outputs/apk/debug/app-debug.apk`

### Ejecutar pruebas unitarias y Robolectric (JVM local)
```bash
./gradlew :app:testDebugUnitTest
```

### Verificar Android Lint
```bash
./gradlew lintDebug
```

### Compilar APK Release
```bash
./gradlew assembleRelease
```

---

## Estructura del proyecto

```text
app/src/main/java/com/example/
├── LumaCineApp.kt                  # Inicialización de Application y AppContainer
├── MainActivity.kt                 # Punto de entrada edge-to-edge, PiP e intents de video
├── core/
│   ├── model/                      # Modelos de catálogo, filtros, reproductor y ajustes
│   ├── sandbox/                    # Aislamiento y diagnóstico de subsistemas (SandboxSupervisor)
│   └── util/                       # Agrupación de series/títulos, clasificación y formatos
├── data/
│   ├── local/                      # Room Database, DAO, Entidades y PreferencesDataStore
│   └── repository/                 # MediaLibraryRepository
├── di/
│   └── AppContainer.kt             # Contenedor manual de dependencias
├── sandbox/
│   ├── metadata/                   # GeminiRestClient, OpenCatalogClient y orquestador
│   ├── pip/                        # Coordinador de Picture-in-Picture
│   ├── player/                     # PlayerSandbox (Media3 + NextLib FFmpeg)
│   ├── plugins/                    # Runtime aislado, red restringida y contratos Kino
│   ├── storage/                    # Escáner SAF, NfoMetadataCodec y gestión de archivos
│   ├── subtitles/                  # Resolución y carga de subtítulos
│   └── thumbnail/                  # Extracción y caché de miniaturas
└── ui/
    ├── components/                 # Superficies FrostedGlass y fondos dinámicos
    ├── library/                    # Inicio, barra de búsqueda morfing, series, estadísticas y ajustes
    ├── navigation/                 # LumaCineNavHost (Navigation Compose type-safe)
    ├── plugins/                    # Catálogo, instalación y biblioteca de plugins Kino
    ├── player/                     # Pantalla de reproductor y hojas de pistas/ajustes
    └── theme/                      # Paleta, tipografía local (res/font) y LumaVisualConfig
```
