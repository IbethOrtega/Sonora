<div align="center">

<img src="docs/images/sonora_logo.png" alt="Logo oficial de Sonora (Obsidian)" width="120" />

# Sonora

**Reproductor de música para Android de estética *Liquid Glass*, conectado al catálogo de YouTube Music sin anuncios, con modo Tocadiscos, letras palabra por palabra, AutoMix inteligente y biblioteca local.**

[![Android MinSDK](https://img.shields.io/badge/Android-7.0%2B%20(API%2024)-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://developer.android.com)
[![CompileSDK](https://img.shields.io/badge/Target%20SDK-36%20(Android%2016)-0A84FF?style=for-the-badge&logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.3.21-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Media3](https://img.shields.io/badge/Media3%20ExoPlayer-1.5.1-FF2D55?style=for-the-badge)](https://developer.android.com/media/media3)
[![Build APK](https://img.shields.io/github/actions/workflow/status/IbethOrtega/Sonora/build-apk.yml?style=for-the-badge&label=CI%20Build%20APK&logo=githubactions&logoColor=white)](https://github.com/IbethOrtega/Sonora/actions)

---

**Creada por:** [Ibeth Ortega](https://github.com/IbethOrtega) · **Repositorio oficial:** [github.com/IbethOrtega/Sonora](https://github.com/IbethOrtega/Sonora)

</div>

---

## Visión general

**Sonora** combina un motor de audio de baja latencia sobre **AndroidX Media3** con una interfaz translúcida inspirada en *Apple Music Liquid Glass* (`kyant0/backdrop`). Ofrece reproducción sin anuncios desde YouTube Music, portadas animadas, reproducción de archivos locales con carátulas y letras `.lrc`, transición armónica entre pistas (*AutoMix*), sincronización bidireccional con tu cuenta de Google/YouTube Music, importación de playlists desde Spotify, *scrobbling* multiplataforma y estadísticas detalladas de escucha.

---

## Capturas reales de la aplicación

### Reproductor dual: Modo Tocadiscos y Pantalla Completa

| Modo Tocadiscos (por defecto) | Modo Pantalla Completa |
| :---: | :---: |
| <img src="docs/images/screenshot_turntable.jpg" alt="Reproductor de Sonora en Modo Tocadiscos" width="270" /> | <img src="docs/images/screenshot_fullscreen.jpg" alt="Reproductor de Sonora en Modo Pantalla Completa" width="270" /> |

- **Modo Tocadiscos:** disco circular con la portada ocupando toda su superficie y surcos concéntricos sutiles, brazo metálico animado, anillo circular de progreso alrededor del disco, desenfoque de fondo regulable (`0%` a `100%` / hasta `40 dp` con `RenderEffect` en Android 12+), fondo animado opcional con ahorro de batería y barra inferior *Liquid Glass* con acceso directo a *Letras*, *Playlist*, *Salida de audio* y *Cola*.
- **Modo Pantalla Completa:** diseño *edge-to-edge* detrás de la barra de estado con portadas animadas oficiales de Apple Music (y respaldo opcional de Spotify Canvas), malla cromática dinámica, píldora de vista previa de letra en vivo, control integrado de volumen y ocultación automática de controles tras 5 segundos.
- **Letras en tiempo real:** resaltado progresivo sílaba/palabra por palabra, desenfoque focal de líneas inactivas, desplazamiento automático y calibración fina de desfase por canción (`-2.0 s` a `+2.0 s` en pasos de `100 ms`).

---

### Ajustes tipo Bento, tarjetas flotantes y diseño *Liquid Glass*

<p align="center">
  <img src="docs/images/screenshot_settings.jpg" alt="Pantalla de Ajustes de Sonora con tarjetas Bento" width="280" />
</p>

- **Ajustes con tarjetas Bento y buscador:** cuadrícula Bento de dos columnas (*Reproducción y sonido* y *Apariencia e icono*), tarjetas flotantes con escala elástica al pulsar, transiciones direccionales, buscador instantáneo y accesos rápidos de sonido como *Dolby Atmos*.
- **Inicio animado y moderno:** cabecera con resplandor ambiental dinámico, chips de estado de ánimo, carrusel *Para ti hoy* con escala de enfoque al deslizar, tarjetas *Volver a escuchar* con ecualizador en vivo, paginador multicolor de *Selección rápida* y *Mixes para ti*.
- **Personalización profunda:** tema oscuro Obsidian / claro, Material You (Android 12+), extracción cromática desde la portada (`Palette KTX`), selector libre de tono y brillo, modo rendimiento y **8 variantes dinámicas de ícono de aplicación** (incluyendo el ícono *Obsidian* mostrado arriba).

---

## Tabla de capacidades y ficha técnica

| Categoría | Especificación / Capacidad |
| :--- | :--- |
| **Identificador de paquete** | `com.aistudio.sonora.m7q4kx` (`namespace: com.example`) |
| **Compatibilidad Android** | Android **7.0+** (`minSdk = 24`) hasta Android **16** (`compileSdk / targetSdk = 36`) |
| **Lenguaje y UI** | Kotlin `2.3.21` · Jetpack Compose · Material Design 3 · `WindowSizeClass` adaptativo |
| **Efectos de cristal** | `io.github.kyant0:backdrop:2.0.0` + `RenderEffect` nativo (Android 12+) |
| **Motor multimedia** | AndroidX Media3 `1.5.1` (`ExoPlayer`, `HLS`, `MediaSessionService`, `OkHttpDataSource`) |
| **Fuentes de catálogo y audio** | `InnerTubeX v0.7.0` · `NewPipeExtractor v0.26.0` · `PoTokenWebViewManager` · `CatalogAudioFallback` |
| **Base de datos local** | Room `2.7.0` (`sonora_library.db`, **versión 10**, 16 tablas/entidades) + `DataStore Preferences` |
| **Seguridad de credenciales** | `androidx.security:security-crypto` (`EncryptedSharedPreferences` para cookie `sp_dc`) |
| **Proveedores de letras** | `.lrc` local (SAF) · BetterLyrics (TTML) · PaxSenix · LRCLIB · KuGou · lrc.red · YouTube Music |
| **Portadas animadas** | Apple Music `editorialVideo` HLS (`CanvasRepository`) + Spotify Canvas opcional (`sp_dc`) |
| **Integraciones sociales** | Cuenta de Google / YouTube Music · Importador Spotify · ListenBrainz · Last.fm · Discord RPC |
| **Sistema y extras** | Widget de escritorio (`SonoraMediaWidgetProvider`), reproductor en pantalla bloqueada y autoactualizador GitHub |

---

## Características detalladas

### 1. Motor de audio, DSP y transiciones
- **Resolución paralela sin anuncios:** selección inteligente de flujos `OPUS / AAC` mediante `StreamResolver`, fuentes fragmentadas (`ChunkedDataSource`) y respaldo automático entre proveedores.
- **Perfiles de calidad configurables:** diferenciados para **Wi-Fi / descargas** y **datos móviles**:
  - *Automática* (`192 kbps` objetivo adaptable según red)
  - *Máxima calidad* (`160–256 kbps` OPUS/AAC)
  - *Equilibrada* (`~128 kbps`)
  - *Ahorro de datos* (`64–96 kbps`)
- **AutoMix inteligente (`AutoMixEngine`):** clasifica cada pista por perfil de energía y BPM estimado (`AMBIENT_CHILL`, `MID_GROOVE`, `UPBEAT_POP`, `HIGH_ENERGY_CLUB`) para calcular puntos óptimos de mezcla armónica y curvas de transición personalizadas por playlist.
- **Fundido y DSP completo:** Crossfade configurable (`Off`, `Auto` o `1–12 s`), **Dolby Atmos**, **Audio Espacial 360°**, ecualizador con presets y refuerzo de graves (`0–100%`), normalizador de volumen, salto automático de silencios, velocidad/tono independientes (`0.50×` a `2.00×`), modo *solo música* y temporizador de apagado (`15–60 min` o al terminar pista).

### 2. Biblioteca híbrida, offline y sincronización YouTube Music
- **Sincronización con YouTube Music:** inicio de sesión con cuenta de Google, sincronización de playlists y *Me gusta* (`yt_liked_songs`), registro oficial de reproducciones (`PlaybackTracker`) y cola persistente de reintentos sin conexión para *Me gusta* y *No me gusta* (`pending_like_ops` / `pending_dislike_ops` con exclusión en radios y colas).
- **Descargas y música local:** descarga de temas para escucha *offline* (con opción exclusiva de Wi-Fi), escaneo de carpetas del dispositivo mediante *Storage Access Framework* (SAF) leyendo metadatos y archivos `.lrc` adjuntos.
- **Respaldo portable:** exportación e importación completa de playlists, favoritos y biblioteca en formato **JSON**.

### 3. Descubrimiento, Replay y Estadísticas
- **Navegación completa:** Inicio, Explorar (estados de ánimo, géneros y novedades), Radio inteligente, Búsqueda con filtros (`Todo`, `Canciones`, `Álbumes`, `Artistas`, `Playlists`) y Biblioteca.
- **Menú contextual universal:** accesible mediante pulsación larga o botón de opciones en cualquier pantalla (*Reproducir a continuación*, *Agregar a la cola*, *Iniciar radio*, *Mezclar con otra canción*, *Me gusta / No me gusta*, *Descargar*, *Ver artista / álbum*, *Compartir* y *Estadísticas para nerds*).
- **Sonora Replay y Estadísticas (`StatsScreen`):** métricas locales de minutos escuchados, rachas de actividad semanal, top canciones, artistas y álbumes.

### 4. Diagnóstico técnico y actualizaciones OTA
- **Panel de Diagnóstico integrado:** telemetría en tiempo real de transiciones de audio (`AudioSessionId`, códec de entrada/salida, frecuencia de muestreo y *underruns*), pings de prueba al *tracker* de YouTube Music y probador de candidatos de portadas animadas.
- **Actualizador desde GitHub Releases:** comprobación automática o manual de nuevas versiones (`GitHubUpdateChecker`) con descarga e instalación directa del APK firmada (`UpdateInstallReceiver`).

---

## Arquitectura del proyecto

Sonora sigue una arquitectura modular basada en **MVVM + Clean Data Layer** con estado unidireccional (`StateFlow` / `collectAsStateWithLifecycle`) y navegación *type-safe* (`@Serializable` Navigation Compose).

<p align="center">
  <img src="docs/images/architecture_diagram.png" alt="Diagrama de arquitectura de Sonora" width="92%" />
</p>

```mermaid
flowchart TB
    UI["UI Jetpack Compose + Liquid Glass<br/>Home · Explore · Search · Radio · Library · NowPlaying · Settings · Stats"]
    VM["SonoraViewModel + Coordinators<br/>HomeFeedCoordinator · InAppUpdateCoordinator"]
    REPO["Repositorios y Lógica<br/>LocalMusicRepository · MusicLibraryLocalHelper · QueueBuilder"]
    DB[("Room Database v10<br/>sonora_library.db<br/>16 entidades")]
    NET["Red e Integraciones<br/>YouTubeMusicClient · InnerTubeX · NewPipeExtractor<br/>StreamResolver · LyricsResolver · CanvasRepository · SpotifyImporter"]
    PLAYER["Motor de Reproducción Media3<br/>SonoraPlaybackService · PlayerController · AutoMixEngine<br/>AudioEffectsController · TransitionDiagnostics"]
    SYS["Sistema Android<br/>MediaWidget · LockActivity · FileProvider · UpdateInstaller"]

    UI <--> VM
    VM --> REPO
    VM --> PLAYER
    REPO <--> DB
    REPO <--> NET
    PLAYER --> NET
    PLAYER --> SYS
```

### Estructura de módulos principales (`app/src/main/java/com/example/`)

```text
com/example/
├── MainActivity.kt                  # Punto de entrada edge-to-edge
├── SonoraApplication.kt             # Inicialización global y canales
├── UpdateInstallReceiver.kt         # Receptor de instalación OTA de APK
├── data/
│   ├── local/
│   │   ├── SonoraDatabase.kt        # Room DB v10 (16 entidades + migraciones 2→10)
│   │   ├── LocalMusicRepository.kt  # CRUD local, colas de likes/dislikes y respaldo JSON
│   │   ├── HomeFeedCacheStore.kt    # Caché instantánea del feed de inicio
│   │   ├── SonoraPreferences.kt     # Preferencias en DataStore
│   │   └── SpotifyCanvasCredentialsStore.kt # Cookie sp_dc cifrada con Security Crypto
│   ├── network/
│   │   ├── YouTubeMusicClient.kt    # API InnerTube autenticada/anónima
│   │   ├── StreamResolver.kt        # Resolución paralela + PoToken + respaldo
│   │   ├── LyricsResolver.kt        # Agregador multi-fuente (TTML / LRC / texto)
│   │   ├── CanvasRepository.kt      # Portadas animadas Apple Music & Spotify
│   │   ├── SpotifyImporter.kt       # Importación de playlists por URL
│   │   ├── IntegrationsManager.kt   # ListenBrainz, Last.fm y Discord RPC
│   │   ├── PlaybackTracker.kt       # Registro oficial de reproducciones YTM
│   │   └── GitHubUpdateChecker.kt   # Verificación de releases en GitHub
│   └── repository/                  # QueueBuilder y ayudantes de sincronización
├── model/                           # Modelos de dominio, temas, ecualizador y estados
├── player/                          # MediaSessionService, AutoMix, DSP y telemetría
├── ui/
│   ├── components/                  # GlassComponents, hojas modales y diálogos
│   ├── navigation/                  # Rutas tipadas @Serializable (Routes.kt)
│   ├── player/                      # Modo Tocadiscos, Pantalla Completa, Letras, Cola
│   ├── screens/                     # Home, Explore, Search, Library, Radio, Settings, Stats, Replay
│   ├── shell/                       # Shell adaptativo, barra flotante y mini-reproductor
│   ├── theme/                       # Paletas Obsidian, acentos dinámicos y tipografía
│   └── viewmodel/                   # SonoraViewModel y coordinadores
└── widget/                          # SonoraMediaWidgetProvider (widget de escritorio)
```

---

## Modelo de datos local (`SonoraDatabase` v10)

La base de datos `sonora_library.db` gestiona **16 entidades** con migraciones incrementales desde la versión `2` hasta la `10`:

| Entidad / Tabla | Propósito |
| :--- | :--- |
| `liked_songs` | Canciones marcadas como favoritas localmente |
| `playlists` / `playlist_tracks` | Playlists locales personalizadas y sus pistas |
| `recent_tracks` | Historial rápido reciente para *Volver a escuchar* |
| `saved_collections` | Álbumes y playlists guardadas en biblioteca |
| `search_history` | Consultas recientes del buscador |
| `account_session` | Sesión y metadatos de cuenta Google / YTM |
| `downloaded_tracks` | Registro de pistas descargadas *offline* y códec |
| `local_tracks` | Pistas locales escaneadas vía SAF y rutas `.lrc` |
| `playlist_transitions` | Puntos de mezcla y curvas personalizadas por playlist |
| `queue_seed_history` | Historial de semillas para variedad en radios |
| `listening_history` | Registro detallado de escuchas para *Replay* y *Stats* |
| `yt_liked_songs` | Espejo sincronizado de *Me gusta* en YouTube Music |
| `pending_like_ops` / `disliked_songs` / `pending_dislike_ops` | Colas con reintentos para *likes/dislikes* y exclusión en mezclas |

---

## Stack tecnológico y dependencias clave

| Dependencia | Versión | Uso principal |
| :--- | :---: | :--- |
| **Android Gradle Plugin / Gradle** | `9.1.1` / `9.3.1` | Compilación y empaquetado |
| **Kotlin & KSP** | `2.3.21` / `2.3.6` | Lenguaje y procesamiento de anotaciones Room |
| **Jetpack Compose BOM & Core** | `2024.09.00` / `1.11.1` | UI declarativa y animaciones avanzadas |
| **Material 3 & WindowSizeClass** | `1.3.1` | Componentes M3 y layouts adaptativos |
| **Navigation Compose** | `2.8.9` | Navegación *type-safe* con `kotlinx.serialization` |
| **Kyant0 Backdrop** | `2.0.0` | Refracción y superfícies *Liquid Glass* |
| **AndroidX Media3** | `1.5.1` | ExoPlayer, HLS, MediaSession y OkHttp DataSource |
| **Room & DataStore** | `2.7.0` / `1.1.7` | Persistencia relacional y preferencias asíncronas |
| **Ktor Client & OkHttp** | `3.5.2` / `4.10.0` | Cliente HTTP y WebSockets |
| **Coil Compose & Palette KTX** | `2.7.0` / `1.0.0` | Carga de carátulas HD y extracción de color |
| **InnerTubeX & NewPipeExtractor** | `v0.7.0` / `v0.26.0` | Catálogo, búsqueda y extracción de audio |
| **Robolectric & Compose UI Test** | `4.16.1` | Pruebas unitarias y de interfaz en JVM |

---

## Compilación, ejecución y pruebas

### Requisitos previos
- **JDK 11+** (se recomienda **JDK 21** para compilación y CI).
- **Android SDK** con `compileSdk 36` y herramientas de compilación actualizadas.
- Archivo `.env` opcional en la raíz (basado en `.env.example`) gestionado mediante *Secrets Gradle Plugin*. No es necesaria ninguna clave de API para usar Sonora.

### Comandos útiles

```bash
# Compilar APK Debug
./gradlew :app:assembleDebug

# Ejecutar todas las pruebas unitarias y de interfaz Compose (22+ archivos de prueba)
./gradlew :app:testDebugUnitTest
```

### Integración Continua (GitHub Actions)
El flujo `.github/workflows/build-apk.yml` ejecuta automáticamente en cada `push`:
1. Configuración de **JDK 21**, Android SDK y licencias.
2. Firma determinística con `debug.keystore` fijo para permitir actualizaciones encima sin perder datos.
3. Compilación de APK con `versionCode` y `versionName` (`2.0.<run>`) incrementales y verificación con `aapt2` / `apksigner`.
4. Ejecución completa de la suite `:app:testDebugUnitTest`.
5. Publicación automática del artefacto `Sonora-APK` y creación/actualización del **GitHub Release** (`Sonora v2.0.<run>`).

---

## Reconocimientos y licencias de terceros

Sonora utiliza bibliotecas de código abierto excepcionales:
- [**Kyant0/backdrop**](https://github.com/Kyant0/backdrop) (Apache 2.0) — Efectos de cristal líquido y refracción para Jetpack Compose.
- [**AndroidX Media3**](https://developer.android.com/media/media3) (Apache 2.0) — Motor de reproducción multimedia.
- [**NewPipeExtractor**](https://github.com/TeamNewPipe/NewPipeExtractor) (GPLv3) e [**InnerTubeX**](https://github.com/MetrolistGroup/innertubex) — Extracción y metadatos de música.
- [**Coil**](https://github.com/coil-kt/coil) (Apache 2.0) — Carga asíncrona de imágenes.

---

<div align="center">

Desarrollado con dedicación por **Ibeth Ortega** · [Descargar última versión en Releases](https://github.com/IbethOrtega/Sonora/releases)

</div>
