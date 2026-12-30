# PixelPlayer UI → Ponify Linux (Rustify/Compose Multiplatform): спецификация переноса

> **Дата:** 2026-12-30. **Статус:** аналитический документ; код/тесты не менялись.
> **Источники:**
> - Android PixelPlayer (форк, каталог `app/`): `app/app/src/main/java/com/pixel/player/ui/theme/*`, `presentation/components/expressive/*`, `presentation/components/player/*`, `presentation/components/PlayerInternalNavigationBar.kt`, `presentation/screens/*`, `presentation/spotik/*`, `data/preferences/*`, `res/values-ru/strings_spotik.xml`, `res/font/*`.
> - Скриншоты Android: `artifacts/android-p56-20261230-014326/smoke/` (`spotik-screen.png`, `spotik-screen2.png`, `spotik-liked.png`, `spotik-albums.png`) и `artifacts/android-p7-20261230-022522/smoke/` (`p7-liked.png`, `p7-albums.png`, `p7-sync.png`).
> - Linux Ponify/Rustify (каталог `app-linux/`): `sharedUi/.../ui/theme/*`, `design-tokens.json`, `shared/.../SpotikDesignTokens.kt`, `sharedUi/.../ui/*`, `sharedUi/.../ui/screens/*`, `sharedUi/src/desktopMain/...`, `spotik-core/*`, `artifacts/linux-l2-theme-20261230-011405/*`, `docs/screenshots/*`.
> - Требования/план: `docs/spec/06-LINUX-APP.md` §9, `app-linux/PLAN.md`.
>
> **Имена:** продукт — **Ponify**; в коде пока внутренние имена `Spotik*`/`spotik-core` (идёт ребрендинг Spotik → Ponify). Android-приложение в тексте — PixelPlayer, Linux-приложение — Ponify Linux.

---

## 0. Коротко: чем PixelPlayer отличается от Ponify Linux сейчас

| Область | PixelPlayer (Android) | Ponify Linux сейчас |
|---|---|---|
| Seed/палитра | Tonal Spot от **`#6C4FF5`**, при API 31+ — wallpaper `dynamicLight/DarkColorScheme`; тёмная схема скриншотов: `primary #C8BFFF`, `background #141318` | OKLCH от **`#1DB954`** (зелёный Spotify), тёмный по умолчанию; светлая/тёмная/AMOLED есть |
| Режим темы | `AppThemeMode.FOLLOW_SYSTEM` по умолчанию, `Light/Dark/System` | `look_dark` по умолчанию `true` (только light/dark) |
| Shapes | `small 8 / medium 16 / large 24 / largeIncreased 28`; expressive-формы (`Cookie9Sided`, `Clover8Leaf`, `SoftBurst`, `Morph Cookie4↔Square`); карточки/строки 20–26 dp | `Shapes`: `xs 4, sm 8, md 12, lg 16, xl 28`; `SpotikShapeCache` — это просто скруглённые прямоугольники, не MaterialShapes; карточки 16 dp |
| Типографика | 15 стилей + Emphasized-начертания (Bold/ExtraBold); крупные жирные заголовки экранов, Google Sans Flex (без кириллицы; кириллица падает в системный Roboto) | Roboto Flex для всего; в `spotikTypography` переопределены лишь 6 стилей, остальные — дефолт M3; крупных display-заголовков экранов нет |
| Навигация | 3 вкладки: **Главная / Поиск / Медиатека**; внизу пилюля 64×32 (`secondaryContainer`) или expressive-бар 76 dp с плавающей пилюлей 52 dp | В Ponify mode виден **только один** пункт «Медиатека» (узкий rail ~66 dp с иконкой и подписью 10 sp); Home/Search скрыты политикой |
| Списки/карточки | Строки-карточки `surfaceContainerLow`, corner 20–24, обложка 52 dp corner 12, без номеров; пустые состояния на cookie-форме 112 dp | Плоские строки `TrackRowItem` с номером, обложка 44 dp corner 4, без карточек; пустые состояния — простой текст/иконка |
| Настройки | Крупный collapsing-заголовок, поиск-пилюля 28/56 dp, группы 24 dp, строки с цветными кружками 46 dp (фиксированные тона по категориям) | `TopAppBar` 20 sp, поиск 50/56 dp, карточки 16 dp, иконки в квадратах 38 dp с `primary` 14% у всех |
| Now Playing | Expressive: обложка full-bleed (или inset 24 dp), крупные метаданные, транспорт 96 dp с morph-кнопкой Play/Pause (pill ↔ rounded square/cookie, 2.2 weight), connected toolbar | Двухколоночный десктоп: обложка 460 dp corner 12 слева, текст 20 sp, круглая кнопка Play 72 dp, ряд icon-button 48 dp |
| Mini-player | 64 dp, `primaryContainer`, круглая обложка 44 dp, title 15 sp SemiBold, кнопки 36 dp с morph-скруглением | 64-ish с `MiniSeekBar` сверху, фон `surfaceContainerHigh`, corner 14 dp, обложка 40 dp corner 4, иконки Material |
| Ponify-экраны | Любимые песни, Альбомы (+ альбом), Синхронизация, onboarding-sheet, настройки синка — есть | Только CLI `--ponify-sync` и `spotik-core`; GUI-экранов синка/любимых/альбомов нет (L4 не начат) |

---

## 1. Дизайн-токены PixelPlayer

### 1.1 Цвет и тема

#### 1.1.1 Поток выбора схемы (`ui/theme/Theme.kt`)

`PixelPlayerTheme(darkTheme = isSystemInDarkTheme(), colorSchemePairOverride, themePreset, useSystemFont, titleFont, variedAlbumTitles, content)`:

1. `isAmoled = themePreset == "amoled"`.
2. `schemePair = colorSchemePairOverride ?: themePresetSchemePair(themePreset)`.
3. `finalColorScheme`:
   - `isAmoled` → `getAmoledColorScheme(context, colorSchemePairOverride)`: всегда **тёмная** база (`colorSchemePairOverride.dark` → иначе `getDefaultColorScheme(darkTheme=true)`), затем `withAmoledSurfaces()`; даже если системная тема светлая.
   - `schemePair != null` (пресет с seed `ocean/mint/...` или `custom:RRGGBB`) → `dark ? schemePair.dark : schemePair.light`.
   - иначе `getDefaultColorScheme(context, darkTheme)`: Android API 31+ — `dynamicLightColorScheme/dynamicDarkColorScheme(context)` (обои Material You), при ошибке/старом API — статические `LightColorScheme`/`DarkColorScheme` (Tonal Spot `#6C4FF5`).
4. `colorSchemePairOverride` (цвета текущей играющей обложки/now playing) **сильнее** пресета; AMOLED меняет только поверхности, акценты берёт из override/dark-схемы.
5. В `MaterialTheme`: `motionScheme = MotionScheme.expressive()`, `typography = if (useSystemFont) SystemTypography else Typography`, `shapes = Shapes`.
6. CompositionLocal’ы: `LocalPixelPlayerDarkTheme = darkTheme || isAmoled`, `LocalPixelPlayerAmoledTheme = isAmoled`, `LocalTitleFont`, `LocalUseSystemFont`, `LocalVariedAlbumTitles`.
7. `PixelPlayerStatusBarStyle`: прозрачные статус/навбары, тёмные/светлые иконки по luminance > 0.55 (на Linux не нужен — системных баров нет).
8. `LocalUseSmoothCorners` (по умолчанию `false`): при включении `appCornerShape` использует `AbsoluteSmoothCornerShape`, smoothness = **60%**; в остальном — обычный `RoundedCornerShape`.

#### 1.1.2 Полная fallback-схема `#6C4FF5` (Tonal Spot)

Используется по умолчанию без динамических обоев и как fallback при ошибке генерации. Это точные значения из `ui/theme/Color.kt` — их надо перенести в Linux 1:1 для дефолтной темы.

**Акценты и контейнеры**

| Роль | Light | Dark |
|---|---|---|
| primary | `#5F5791` | `#C8BFFF` |
| onPrimary | `#FFFFFF` | `#30285F` |
| primaryContainer | `#E5DEFF` | `#473F77` |
| onPrimaryContainer | `#473F77` | `#E5DEFF` |
| inversePrimary | `#C8BFFF` | `#5F5791` |
| secondary | `#5F5C71` | `#C9C3DC` |
| onSecondary | `#FFFFFF` | `#312E41` |
| secondaryContainer | `#E5DFF9` | `#484459` |
| onSecondaryContainer | `#484459` | `#E5DFF9` |
| tertiary | `#7C5264` | `#ECB8CD` |
| onTertiary | `#FFFFFF` | `#482536` |
| tertiaryContainer | `#FFD8E7` | `#613B4C` |
| onTertiaryContainer | `#613B4C` | `#FFD8E7` |

**Поверхности и контент**

| Роль | Light | Dark |
|---|---|---|
| background | `#FDF8FF` | `#141318` |
| onBackground | `#1C1B20` | `#E5E1E9` |
| surface | `#FDF8FF` | `#141318` |
| onSurface | `#1C1B20` | `#E5E1E9` |
| surfaceVariant | `#E5E0EC` | `#48454E` |
| onSurfaceVariant | `#48454E` | `#C9C5D0` |
| surfaceTint | `#5F5791` | `#C8BFFF` |
| inverseSurface | `#312F36` | `#E5E1E9` |
| inverseOnSurface | `#F4EFF7` | `#312F36` |
| surfaceDim | `#DDD8E0` | `#141318` |
| surfaceBright | `#FDF8FF` | `#3A383E` |
| surfaceContainerLowest | `#FFFFFF` | `#0E0D13` |
| surfaceContainerLow | `#F7F2FA` | `#1C1B20` |
| surfaceContainer | `#F1ECF4` | `#201F25` |
| surfaceContainerHigh | `#EBE6EE` | `#2B292F` |
| surfaceContainerHighest | `#E5E1E9` | `#35343A` |

**Остальные роли (error/outline/scrim)**

| Роль | Light | Dark |
|---|---|---|
| error | `#BA1A1A` | `#FFB4AB` |
| onError | `#FFFFFF` | `#690005` |
| errorContainer | `#FFDAD6` | `#93000A` |
| onErrorContainer | `#93000A` | `#FFDAD6` |
| outline | `#79767F` | `#938F99` |
| outlineVariant | `#C9C5D0` | `#48454E` |
| scrim | `#000000` | `#000000` |

**Fixed-роли (одинаковые в light/dark у fallback)**

| Роль | Значение | Роль | Значение |
|---|---|---|---|
| primaryFixed | `#E5DEFF` | onPrimaryFixed | `#1B1149` |
| primaryFixedDim | `#C8BFFF` | onPrimaryFixedVariant | `#473F77` |
| secondaryFixed | `#E5DFF9` | onSecondaryFixed | `#1C192B` |
| secondaryFixedDim | `#C9C3DC` | onSecondaryFixedVariant | `#484459` |
| tertiaryFixed | `#FFD8E7` | onTertiaryFixed | `#301121` |
| tertiaryFixedDim | `#ECB8CD` | onTertiaryFixedVariant | `#613B4C` |

Всего приложение использует **48 ролей** `ColorScheme` (включая `primaryFixed…tertiaryFixedDim`); в Linux-`spotikColorScheme` сейчас не задаются 12 fixed-ролей (остаются дефолтами M3) и нет `largeIncreased`-стилей. При миграции `design-tokens.json` расширить список `colorRoles` до 48.

#### 1.1.3 AMOLED (`withAmoledSurfaces`, `Theme.kt`)

Акценты и контент остаются от тёмной схемы (или от override), заменяются только поверхности:

| Роль | AMOLED |
|---|---|
| background, surface, surfaceDim, surfaceContainerLowest | `#000000` |
| surfaceContainerLow | `#080808` |
| surfaceContainer | `#101010` |
| surfaceContainerHigh | `#181818` |
| surfaceContainerHighest, surfaceVariant, surfaceBright | `#242424` |

Дополнительно: `songGroupContainer = if (amoled) surfaceContainer else surfaceContainerLow.copy(alpha = 0.5f)` — фон группы строк песен (обычный `surfaceContainerLow` с alpha 0.5 на AMOLED был бы не виден). `withPresetSurfaces()` применяет AMOLED-поверхности к экранам, приносящим свою схему.

#### 1.1.4 Пресеты (`data/preferences/ThemePreferencesRepository.kt`, `ThemePresetColors.kt`)

`ThemePreset.DEFAULT = "default"`, `AMOLED = "amoled"`, именованные seed-пресеты (порядок в UI):

| Пресет | Название RU | Seed |
|---|---|---|
| ocean | Океан | `#1565C0` |
| mint | Мята | `#00A88A` |
| forest | Лес | `#2E7D32` |
| amber | Янтарный | `#F2A900` |
| sunset | Закат | `#E8590C` |
| rose | Роза | `#D81B60` |
| lavender | Лаванда | `#7E57C2` |
| graphite | Графит | `#6B6E73` |

- Пресет генерируется `generateColorSchemeFromSeed(Color(seed))` со стилем по умолчанию **`AlbumArtPaletteStyle.TONAL_SPOT`** (`SchemeTonalSpot(sourceHct, isDark, 0.0)`), затем error-роли принудительно заменяются на ошибки fallback-схемы (`withErrorColorsOf(LightColorScheme/DarkColorScheme)`), чтобы серый seed не делал предупреждения серыми.
- Кэш схем: `ConcurrentHashMap<Int, ColorSchemePair>` по seed; `withPresetSchemeReady()` греет схему в `Dispatchers.Default` до показа, чтобы не было кадра ожидания.
- `custom:RRGGBB` — пользовательский цвет (`ThemePreset.custom(argb)`), хранится в `theme_preset` строкой, цвет дублируется в `theme_custom_color`.
- `ThemePresetSettingsScreen`: сетка **3 колонки**, gap **8 dp**, тайл corner **20 dp**, `surfaceContainerLow`, рамка выбранного **3 dp primary**, невыбранного **1 dp outlineVariant**; цветовой диск **48 dp** (половина primary, четверти tertiary и primaryContainer), галочка 24 dp; сверху превью-карточка: внешняя 28 dp `background` + border 1 dp `outlineVariant`, внутренняя 20 dp `surfaceContainer`, иконка-обложка 64 dp corner 16, мини-плеер 48/56 dp кнопки; заголовок/описание `bodyMedium onSurfaceVariant`; переключатель стиля палитры (`PaletteStyleSettingsScreen`) показывает превью-схему для каждой из 4 стилей + `AlbumArtColorAccuracy` слайдер 0..10 (шаги 9).

#### 1.1.5 Палитра обложки / Now Playing (`ColorRoles.kt`, `ColorSchemeProcessor.kt`, `GenreColors.kt`)

- **Извлечение seed из обложки** (`extractSeedColor`, `ColorExtractionConfig`):
  - downscale до max стороны **128 px**, `QuantizerCelebi.quantize(pixels, 128)`;
  - скоринг (`ColorScoringConfig`): `targetChroma = 48`, `weightProportion = 0.7`, `weightChromaAbove = 0.3`, `weightChromaBelow = 0.1`, `cutoffChroma = 5`, `cutoffExcitedProportion = 0.01`, `maxColorCount = 4`, `maxHueDifference = 90`, `minHueDifference = 15`;
  - representative color (взвешенный по chroma/tone), fidelity score (hue/chroma/tone окна 90/32/28, веса 18/7/3) и excess-chroma penalty; локальное уточнение seed (hue window 32°, blend 0.42) + блендинг с representative (0.21);
  - точность `AlbumArtColorAccuracy`: `0..10`, default `0`; при `accuracy=10` параметры сдвигаются к `cutoffChroma 3.5`, hue diff 10..64, fidelity windows 18/18/18, веса 28/14/6, blend 0.72/0.42, representative blend 0.42;
  - почти серые/нейтральные обложки (`chroma ≤ 12`/`neutral ≥ 0.92`/`high-chroma ≤ 0.03`) → схема обесцвечивается в grayscale-роли с теми же тонами (`toGrayscaleColorScheme`).
- **Генерация схемы** (`generateColorSchemeFromSeed(seed, paletteStyle)`): Material Color Utilities HCT:
  - `TONAL_SPOT` (default) → `SchemeTonalSpot`;
  - `VIBRANT` → `SchemeVibrant`;
  - `EXPRESSIVE` → `SchemeExpressive`;
  - `FRUIT_SALAD` → `SchemeFruitSalad`;
  - `SchemeMonochrome` — для неизвестного жанра/`forceMonochrome`.
  - Возвращается пара `ColorSchemePair(light, dark)`; при любой ошибке — fallback `LightColorScheme/DarkColorScheme`.
- **Жанры** (`GenreColors.kt`): 20 фиксированных пар container/onContainer для light/dark + unknown `#E5E5EA/#1B1B20` (light), `#3A3B42/#F2F1F6` (dark); hash `genreId` % 20; схема жанра по умолчанию — **EXPRESSIVE**; `GenreThemeUtils` кэш `LruCache(96)`.
- **Now Playing/обложка**: `ColorSchemeProcessor` кэширует `ColorSchemePair` по `(artworkUri, style, accuracy)` в `LruCache(20)` и Room (`album_art_themes`), поддерживает `forceRefresh` при смене обложки; `ThemeStateHolder` публикует схему только для текущей обложки, не сбрасывая предыдущую, пока новая не готова.
- **Фон плеера**: `playerBackground = primaryContainer`; `playerOnBaseColor = onPrimaryContainer`; вторичный текст — `onPrimaryContainer.copy(alpha = 0.85f)` (`SecondaryOnPrimaryContainerAlpha = 0.85f`, меньше — ломает 4.5:1 на светлой теме); при backdrop обложки — тонирование blur-подложки (`BACKDROP_SIZE_PX = 96`, `BLUR_RADIUS_PX = 9`, `BLUR_PASSES = 3`, `CROSSFADE_MS = 600`, `COLOR_BOOST = 1.5`, ограничение сдвига тона L*: к тексту ≤ 10, к тулбару ≤ 3).

### 1.2 Формы и радиусы

`ui/theme/Shape.kt`:

```kotlin
val Shapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    largeIncreased = RoundedCornerShape(28.dp),
)
val SegmentedGroupCorner = 24.dp
val SegmentedRowCorner = 10.dp
val SegmentedRowGap = 2.dp
```

Остальные поля `Material3.Shapes` остаются дефолтными M3 (`extraSmall 4`, `extraLarge 28`; в CMP 1.13 доступны также `largeIncreased`, `extraLargeIncreased`, `extraExtraLarge`).

| Назначение | Радиус/форма | Где |
|---|---|---|
| Карточки Spotik/Ponify (альбом, синк, настройки) | **24 dp** | `SpotikAlbumsScreen.AlbumCard`, `SpotikSyncScreen` карточки |
| Строка песни/альбома | **20 dp** / **18 dp** | `LikedSongRow` 20, `AlbumTrackRow` 18 |
| Обложка строки / альбома / детали альбома | **12 / 18 / 22 dp** | `LikedSongRow` 52dp/12, `AlbumCard` 76dp/18, `AlbumDetail` 104dp/22 |
| Карточки поиска (album/artist/playlist) | **26 dp** | `SearchResultAlbumItem/ArtistItem/PlaylistItem` (`appCornerShape(26.dp)`) |
| Превью-карточка темы | внешняя **28**, внутренняя **20** | `ThemePresetSettingsScreen.PresetPreview` |
| Тайл выбора темы | **20 dp**, gap 8, 3 колонки | `ThemePresetSettingsScreen` |
| Превью-карточка палитры | **34 dp** | `PaletteStyleSettingsScreen` |
| Группа настроек | **24 dp**, gap **2 dp** | `ExpressiveSettingsGroup` (`SegmentedGroupCorner/Gap`) |
| Строка настроек в группе | single **24**, first top 24 / bottom 4, middle 4, last top 4 / bottom 24 | `MainSettingsList.kt: settingsGroupItemShape` |
| Строка внутри `SegmentedActionGroup` | rest **10 dp**, pressed **24 dp** (morph `fastSpatialSpec`) | `ExpressiveControls.kt: pressMorphClip` |
| Круглая иконка категории настроек | **46 dp** круг, иконка **21 dp**, строка min **78 dp** | `SettingsScreen.kt: ExpressiveNavigationItem` |
| Кнопки Play all / Shuffle | Play: `topStart/bottomStart 60`, `topEnd/bottomEnd 14`; Shuffle зеркально; `pressedShape = 14`; min height **56 dp** | `PlayShuffleButtons.kt` |
| Кнопки/иконки M3 Expressive | `ButtonDefaults.shapes()`, `IconButtonDefaults.shapes()` (морфят форму при нажатии), `MenuDefaults` группы | `ButtonDefaults`, `IconButtonDefaults` |
| Bottom nav (default) | верхние углы **32 dp** (10 dp при развороте плеера), indicator **64×32** corner **16**; content height **90 dp** (compact **64**) | `MainActivity`, `CustomNavigationBarItem.kt` |
| Expressive nav bar (опция) | высота **76 dp**, side gap **14 dp**, min bottom gap **12 dp**, docked **64×72 dp**, selection pill высота **52 dp**, inset **6 dp**, inner padding **20 dp**, icon **24 dp**, gap icon-label **8 dp**, min item **56 dp** | `NavBarLayout.kt`, `ExpressiveNavigationBar.kt` |
| Mini-player | высота **64 dp**, corner внешней пилюли/карточки (в превью — pill / `MiniPlayerHeight/2`), обложка круглая **44 dp**, кнопки **36 dp** (morph 18→10 dp) | `UnifiedPlayerSheetShared.kt`, `NavBarStyleSettingsScreen.kt` |
| Now Playing | side margin **24 dp**, square cover spacing **8 dp**, corner **24 dp**, transport height **96 dp**, gap **8 dp**; full-bleed cover до `min(width * 1.15, infoLimit)` | `ExpressivePlayerLayout.kt` |
| Expressive empty state | hero-контейнер **112 dp**, иконка **0.42× = 47 dp**, morph `Cookie4Sided ↔ Square`, press scale 0.94 | `ExpressiveEmptyState.kt` |

**Expressive shapes (`ShapeCache.kt`, `SetupHero.kt`):**

| Константа | MaterialShapes | Применение |
|---|---|---|
| `ShapeCache.expressiveAvatar` | `Cookie9Sided` | аватары артистов/людей, placeholder обложек |
| `ShapeCache.expressiveClover` | `Clover8Leaf` | контейнеры иконок папок/коллекций (напр. `SpotikSyncScreen` папка M3U) |
| `ShapeCache.expressiveHero` | `SoftBurst` | hero-иконки пустых состояний |
| `ExpressiveEmptyState` | `Morph(Cookie4Sided → Square)` | пустые состояния (в покое cookie, при нажатии квадрат) |
| `SetupHero` | `SoftBurst`, `Cookie4Sided`, `Cookie9Sided`, `Clover4Leaf`, `Clover8Leaf`, `Flower`, `Sunny`, `Arch`, `Gem`, `Puffy`, `Cookie6/7/12Sided`, `Pentagon`, `VerySunny`, `SoftBoom` | фон онбординга: две формы (`0.9×` в точке `(0.86w, 0.07h)` и `0.6×` в `(0, 0.86h)`), цвета `primaryContainer α .55` / `tertiaryContainer α .45`, morph с поворотом **45°**, scale **0.86→1**; `slowSpatialSpec`, смена лепестков — `fastSpatialSpec` |

`RoundedPolygonShape` в `ShapeCache` кэширует path в нормализованных координатах (0..1) и `Outline.Generic` по размеру (LRU 4), чтобы не пересоздавать `Matrix/Path` на скролле.

### 1.3 Типографика

#### 1.3.1 Семейства

| Файл | Реальное имя | Кириллица | Использование в PixelPlayer |
|---|---|---|---|
| `res/font/gflex_variable.ttf` | **Google Sans Flex** (variable: weight, width, GRAD, ROND, slant) | **нет** (charset `20-7e … 3bc`, без `0400–045F`) | `RoundedSans` (ROND = 100), `MontserratFamily` (тот же файл, веса Black..Light), все стили `Typography`, крупные заголовки/`TitleFont` (кроме LIGHT), `ExpTitleTypography` |
| `res/font/genre_variable.ttf` | **Roboto Flex** (variable: weight, width, grade) | **есть** (`401–44f`, `451–45f`) | `TitleFont.LIGHT` (weight 250), подписи в Stats/AudioBookmarks/Recap, `genreFamily` в LyricsLooks |

- На Android русские буквы в UI автоматически падают в системный fallback-шрифт (Roboto) из-за отсутствия кириллицы в Google Sans Flex; латиница/цифры остаются Google Sans Flex.
- В **Linux забандлен Roboto Flex** (`roboto_flex.ttf`, OFL, кириллица) — это правильный выбор; Google Sans Flex переносить нельзя (нет кириллицы, нет лицензии в проекте). Визуальную «округлость/ширину» заголовков на Linux эмулировать осями Roboto Flex: `wdth` (75..151), `wght` (300..900), `GRAD`, `opsz` (см. §4).

#### 1.3.2 `Typography` (`Type.kt: appTypography` + `withEmphasizedStyles`)

| Стиль | Размер/lineHeight | Вес | Tracking | Emphasized вес |
|---|---|---|---|---|
| displayLarge | 48 / 56 | Bold (700) | 0 | ExtraBold (800) |
| displayMedium | 36 / 44 | Bold (700) | 0 | ExtraBold (800) |
| displaySmall | 30 / 38 | Normal (400) | 0 | SemiBold (600) |
| headlineLarge | 32 / 40 | SemiBold (600) | 0 | Bold (700) |
| headlineMedium | 28 / 36 | SemiBold (600) | 0 | Bold (700) |
| headlineSmall | 24 / 32 | SemiBold (600) | 0 | Bold (700) |
| titleLarge | 22 / 28 | Normal (400) | 0 | SemiBold (600) |
| titleMedium | 18 / 24 | Medium (500) | 0.15 sp | Bold (700) |
| titleSmall | 14 / 20 | Medium (500) | 0.1 sp | Bold (700) |
| bodyLarge | 16 / 24 | Normal (400) | 0.5 sp | Medium (500) |
| bodyMedium | 14 / 20 | Normal (400) | 0.25 sp | Medium (500) |
| bodySmall | 12 / 16 | Normal (400) | 0.4 sp | Medium (500) |
| labelLarge | 16 / 20 | Medium (500) | 0.1 sp | Bold (700) |
| labelMedium | 14 / 16 | Medium (500) | 0.5 sp | Bold (700) |
| labelSmall | 11 / 16 | Medium (500) | 0.5 sp | Bold (700) |

`withEmphasizedStyles()` обязателен: M3 копирует baseline в `*Emphasized`, если их не задать, и они не отличаются от обычных. `SystemTypography` — то же на `FontFamily.Default` (при `useSystemFont = true`).

#### 1.3.3 Специальные стили и заголовки

- **`ExpTitleTypography`** (онбординг/Spotlight, `Type.kt`): `displayLarge = 60 sp SemiBold, scaleX = 1.5, letterSpacing -0.02 em, lineHeight 0.95 em`; `displayMedium = 50 sp Normal`; `titleMedium = 32 sp Bold, scaleX = 1.3` — на `gflex_variable`, `includeFontPadding = false`.
- **Заголовок Home «Ваш микс»** (`HomeScreen.kt: rememberYourMixTitleStyle`): тот же `gflex_variable`, `weight = 636` (fontWeight 760), `width = 152`, `ROND = 50`, `XTRA = 520`, `YOPQ = 90`, `YTLC = 505`, `fontSize = 64 sp`, `lineHeight = 0.97 em`; авто-размер `64 → 16 sp` (max 3 строки, шаг 2 sp), блок `height 256 dp`, padding 16, внутренний `top 48 / start 12`; под ним `bodyMedium onSurface α .7`; справа снизу `LargeExtendedFloatingActionButton` с круглой формой и иконкой Shuffle **36 dp** (цвет `primary` при включённом shuffle, иначе `tertiaryContainer`), резерв под кнопку **116 dp**.
- **Интерфейс настроек** (`SettingsComponents.kt`): заголовок строки — `bodyLarge` **16 sp / lineHeight 22 / tracking 0**; подпись — `bodyMedium` **13 sp / 17 / tracking 0**; зазор между ними **2 dp** (`SettingsTextSpacing`).
- **Мини-плеер**: title `titleSmall` → **15 sp SemiBold, letterSpacing -0.2 sp**; artist **13 sp, 0 tracking**, `onPrimaryContainer α 0.85`.
- **Заголовки секций** (`SpotikSectionTitle`): `titleMedium` + `FontWeight.SemiBold`; **`SheetTitle`**: `headlineSmallEmphasized`, padding start/end 24 / bottom 16, `semantics heading()`.
- **TitleFont** (выбор в настройках): `DEFAULT`, `ROUNDED` (weight 750, width 108, ROND 100), `WIDE` (900, width 151), `CONDENSED` (750, width 30), `SLANTED` (700, width 112, slant -10, ROND 100), `LIGHT` (Roboto Flex weight 250), `GEOMETRIC` (500, width 100), `SERIF` (FontFamily.Serif Bold). `LocalVariedAlbumTitles` — разные ширина/вес/наклон у альбомных заголовков, пока выбран DEFAULT; на Linux это P2-полировка.

#### 1.3.4 Локализация

- `AppLanguage`: system + English, Arabic, Czech, German, Spanish, French, Indonesian, Italian, Korean, Norwegian Bokmål, Russian, Slovak, Turkish, Chinese (zh-CN), Vietnamese, Portuguese (BR). Русский — полный `values-ru/` (включая `strings_spotik.xml` с ~150 строками для синка/любимых/альбомов).
- Все строки Spotik/Ponify-экранов уже есть по-русски (см. `values-ru/strings_spotik.xml`); при переносе в `sharedUi/src/commonMain/composeResources/values-ru/strings*.xml` сохранить точные формулировки: «Любимые песни», «Альбомы», «Синхронизация Spotik» (на Linux — «Синхронизация Ponify» после ребрендинга), «Сервер Spotik/Сервер», «Токен сервера», «Проверить соединение», «Очередь загрузок», «Докачать альбом», «На устройстве», «Нет файла», «Полный», «Вручную», «Синхронизировать» и т.д.

### 1.4 Отступы и размеры

| Токен/зона | Значение |
|---|---|
| Базисная шкала отступов | **4 / 8 / 12 / 16 / 24** (плюс 2 — gap в группах, 10 — между рядами, 32/40/48 — крупные разрывы) |
| Горизонтальные поля экрана | **16 dp** (Spotik-экраны, списки, настройки); Home — карточки/секции 16, hero wide — `HomeCollageWideRowPadding` |
| Вертикальный gap списков | Spotik liked — **8 dp**, albums — **10 dp**, sync — **12 dp**, Home между секциями — **24 dp** |
| Карточка/строка | padding **12–16 dp**, gap между элементами 8–12 dp, cover 44–76 dp (см. §2) |
| Кнопка Play/Shuffle | min height **56 dp**, gap **8 dp**, icon `ButtonDefaults.IconSize` (18 dp), spacing 8 dp |
| Поля ввода | `OutlinedTextField` full width, в формах синка spacing 10 dp; поиск в настройках — `surfaceContainerHigh`, corner 28 dp, min height 56 dp, padding 20/8, icon 24 + gap 16 |
| Нижний отступ под плеер | `miniPlayerClearance()` = `MiniPlayerHeight (64) + MiniPlayerBottomSpacer (8) + …`; экраны с sync/liked/albums — `screenContentPadding` (start/end 16, top 8 после top bar) + `miniPlayerClearance()` |
| Touch target | минимум **48 dp** (`minimumInteractiveComponentSize`), IconButton 40–48 dp; строки настроек ≥ **78 dp**; nav items 56 dp min width |
| Скругления/иконки | см. §1.2; иконки интерфейса 20–24 dp, в тулбаре плеера 24 dp, play icon 36/44 dp |

### 1.5 Motion

`MotionScheme.expressive()` даёт `default/fast/slow` × `spatial/effects` спецификации; конкретные длительности/пружины в коде:

| Где | Спецификация |
|---|---|
| Нажатие/морф строк и кнопок | `pressMorphClip`: pressed corner `fastSpatialSpec`, анимация Dp; `ButtonDefaults.shapes()`/`IconButtonDefaults.shapes()` |
| Expressive empty state | press `fastSpatialSpec<Float>()`; release `defaultSpatialSpec<Float>()`; morph `Cookie4Sided → Square` |
| Play/Pause morph | `defaultSpatialSpec()` для progress 0→1 (pill ↔ rounded square/corner 0.3 / Cookie9Sided); cookie spin 40° за 1600 ms (только `SPINNING_COOKIE`); press squeeze: expansion 1.1×, neighbors 0.65× |
| Expressive nav | selection `defaultSpatialSpec()`, края пилюли `default/slowSpatialSpec`, visibility threshold 0.002; цвета/альфа привязаны к progress |
| Навигация экранов | forward `SCREEN_OPEN_DURATION = 280 ms`, back `SCREEN_BACK_DURATION = 520 ms`, без роли `450 ms`, `BACK_GESTURE_SHARE = 0.4f`, easing `FastOutSlowInEasing`/`Linear` |
| Player | square cover morph **450 ms** `FastOutSlowInEasing`; top bar fade/slide 350/220 ms; backdrop обложки crossfade **600 ms**; color animate `animatePlayerColorAsState` (в `scoped`) |
| Mini-player | `ANIMATION_DURATION_MS = 255`; переключение обложки keyed; progress читается только в draw |
| Setup hero | morph поворот 45°, scale 0.86→1, `slowSpatialSpec`, смена petal — `fastSpatialSpec` |
| Haptics | нажатия/переключения/скипы — `HapticFeedbackType` (на Linux нет; не переносить) |

---

## 2. Библиотека компонентов PixelPlayer

| Компонент | Визуально / значения | Код PixelPlayer |
|---|---|---|
| **Theme** | `MaterialExpressiveTheme`, `MotionScheme.expressive()`, 48 ролей, AMOLED-поверхности, `PixelPlayerStatusBarStyle` | `ui/theme/Theme.kt`, `Color.kt`, `ColorRoles.kt`, `ThemePresetColors.kt` |
| **Expressive shapes** | `Cookie9Sided` (аватар), `Clover8Leaf` (папка/коллекция), `SoftBurst` (hero), кэш path/outline по размеру | `ui/theme/ShapeCache.kt` |
| **Smooth corners** | `appCornerShape(radius)` / 4-радиусная; `AbsoluteSmoothCornerShape(smoothness=60)` при включённой настройке, иначе `RoundedCornerShape` | `ui/theme/AppCornerShape.kt` |
| **ExpressiveEmptyState** | 112 dp форма `Morph(Cookie4Sided↔Square)`, иконка 47 dp `onSecondaryContainer` на `secondaryContainer`; title `headlineSmall` `RoundedSans SemiBold onSurface`; body `bodyMedium onSurfaceVariant`; опционально `FilledTonalButton`; ширина max 420 dp; scrollable при нехватке места; haptic + лёгкое сжатие 0.94 | `presentation/components/expressive/ExpressiveEmptyState.kt` |
| **ExpressiveBackButton** | `FilledIconButton` с `IconButtonDefaults.shapes()` (морфит форму), container `surfaceContainerHigh`, content `onSurface`, иконка `Icons.AutoMirrored.Rounded.ArrowBack` | `presentation/components/ExpressiveControls.kt` |
| **Segmented actions / sheets** | `SegmentedActionGroup` (внешние 24, gap 2) из `SegmentedActionItem` (min height 56, padding 16/10, иконка 24, label `bodyLarge`, supporting `bodyMedium onSurfaceVariant`, `pressMorphClip` 10→24); `SheetTitle` `headlineSmallEmphasized` | `ExpressiveControls.kt` |
| **Collapsible top bar** | `CollapsibleTopBarScreen(title, onBackClick, lazyListState, expandedHeight=180dp)`: expanded title `headlineMedium`, collapsing до `64dp + statusBar`; back button в тональном кружке; заголовок сжимается/меняет ширину (ось `wdth` 78..100) | `CollapsibleTopBarScreen`, `CollapsibleCommonTopBar.kt`, `ExpressiveTopBarContent.kt` |
| **Dropdown menu** | `ExpressiveDropdownMenu`: `DropdownMenuPopup` + `DropdownMenuGroup(shapes=MenuDefaults.groupShape/…)`, items с `MenuDefaults.itemShape(...)`, standard/vibrant container (`groupVibrantContainerColor`, `itemVibrantColors`) | `ExpressiveDropdownMenu.kt` |
| **PlayShuffleButtons** | `FlowRow`, 2 кнопки min 56 dp: `Button` (Play, filled primary) форма `60/14/60/14` и `FilledTonalButton` (Shuffle) `14/60/14/60`, `pressedShape=14`, иконка 18 + gap 8, перенос подписи на 2 строки | `PlayShuffleButtons.kt` |
| **Navigation bar (default)** | 3 вкладки; `CustomNavigationBarItem`: indicator 64×32 corner 16 `secondaryContainer` (fade/scale spring), icon 48×24 scale 1.1 selected, selected icon filled (home/library), label `labelMedium` 13 sp (Medium selected), высота контента 90 dp (compact 64), верхние углы 32 dp, container `surface` | `scoped/CustomNavigationBarItem.kt`, `PlayerInternalNavigationBar.kt`, `MainActivity.kt` |
| **Navigation bar (expressive, opt-in)** | Высота 76, side gap 14, плавающая пилюля `secondaryContainer` (52 высота, icon 24 + label side-by-side, padding 20, gap 8), unselected только иконки; при скролле сворачивается в док 64×72 рядом с mini-player; item colors `onSurfaceVariant→onSecondaryContainer` по selection | `ExpressiveNavigationBar.kt`, `NavBarLayout.kt`, `NavBarDock.kt` |
| **Bottom nav menu items** | Главная (`rounded_home_24`, selected `home_24_rounded_filled`), Поиск (`rounded_search_24`), Медиатека (`rounded_library_music_24`, selected `round_library_music_24`) | `MainActivity.kt: MainNavItems` |
| **Mini-player** | height 64, `primaryContainer`/`onPrimaryContainer`, shadowElevation 3, cover circle 44 dp (`SmartImage`), title 15 SemiBold / artist 13 α .85, кнопки 36 dp (`pressMorphClip` 18→10), prev/play/next (play — morph pill↔square/cookie), progress режимы `OFF/FILL α .16/LINE 3dp inset 14 bottom 3/RING 2.5 + gap 2.5`; свайп влево/вправо переключает трек | `UnifiedPlayerSheetShared.kt`, `scoped/MiniPlayer*`, `PlayPauseMorphButton.kt` |
| **PlayPauseMorphButton** | paused — pill (height/2), playing — rounded square (corner 0.3) или `Cookie9Sided`; morph в draw-фазе, `defaultSpatialSpec`; иконка `MorphingPlayPauseIcon` 22–44 dp | `PlayPauseMorphButton.kt`, `MorphingPlayPauseIcon.kt` |
| **Full Player (Expressive)** | `ExpressivePlayerContent`: cover wide: `height = min(width*1.15, infoLimit)`, top bar поверх cover со scrim `alpha 0.6` + fade 72 dp, нижние 45% обложки «плавятся» в `primaryContainer` (8 стопов); square cover: `min(width-48, infoLimit-spacing-squareTop)`, corner 24, top bar под cover; metadata min height 70, title/artist, like button справа; progress; controls: transport height 96 (play/pause weight 2.2, icon 44, skip icon 32, соседние кнопки `secondaryContainer`, play `primary`), gap 14, connected toolbar (`ButtonGroupDefaults`, высота ToolbarHeight, до 4 кнопок + меню, checked — `primary/secondary/tertiary` контейнеры) | `ExpressivePlayerLayout.kt`, `FullPlayerContent.kt`, `AnimatedPlaybackControls.kt`, `PlayerControlsToolbar.kt` |
| **Player top bar** | Кнопка collapse — круг 42 dp `onPrimary α .7` (или `.9`), иконка `keyboard_arrow_down` `primary`; `PlayingFromHeader` (labelSmall secondary + labelLargeEmphasized SemiBold + arrow 18); `OutputDeviceChip` — tonal pill (padding 10/12/9, icon 18, gap 6, labelLarge SemiBold, min touch 48) | `FullPlayerContent.kt`, `PlayerTopBarComponents.kt` |
| **Seekbar** | `PlayerSeekbar` (pending 24 dp), `FlatSeekbar`: container 24, idle thickness 4, dragging 12, corner 2; `WaveformSeekbar`: height 32, bar width 3, gap 2, playhead 2; `WavySliderExpressive` (M3 wavy) — опция | `components/player/seekbar/*` |
| **Liked song row** | `Surface(surfaceContainerLow, corner 20)`, padding 12/10, cover 52 corner 12, title `bodyLarge Medium`, artist `bodyMedium onSurfaceVariant`, album `bodySmall`, pills `SpotikPill` (radius 50%, padding 10/4, `labelSmall`: on-device `primaryContainer/onPrimaryContainer`, no-file `surfaceVariant/onSurfaceVariant`, wanted `tertiaryContainer/onTertiaryContainer`), duration `labelMedium`, download `IconButton` tint `primary` | `presentation/spotik/SpotikLikedSongsScreen.kt` |
| **Album card/row** | Card corner 24 `surfaceContainerLow`, padding 14, gap 10; cover 76 corner 18; title `titleMedium SemiBold`, artist `bodyMedium onSurfaceVariant`, «Полный» pill; `LinearProgressIndicator`; progress `bodySmall`; `FilledTonalButton` full width `shapes()` иконка Download 18 + gap 8; detail header cover 104 corner 22, title `headlineSmall SemiBold`; track row corner 18 `surfaceContainerLow`, padding 12/10, gap 10 | `SpotikAlbumsScreen.kt` |
| **Settings row** | `ExpressiveNavigationItem`: min height 78, padding 16, круг 46 dp с фиксированным цветом тона (`SettingsIconTone`: BLUE/ROSE/PINK/AMBER/SLATE/INDIGO/GREEN/TEAL/STEEL/GRAY — пары light/dark), иконка 21 dp, gap 16, title 16/22, subtitle 13/17 α .75; `SettingsItem`/`SwitchSettingItem`/`ThemeSelectorItem`/`SliderSettingsItem` — `surfaceContainer`, corner 10, padding 16; `Switch` с галочкой/крестиком в thumb, colors checked `primary/onPrimary`, unchecked `surfaceVariant/onSurface`; `ExpressiveSettingsGroup` — clip 24, gap 2 | `SettingsScreen.kt`, `SettingsMainList.kt`, `SettingsComponents.kt` |
| **Settings search** | `Surface` corner 28 `surfaceContainerHigh`, min height 56, padding 20/8, иконка Search 24 `primary`, gap 16, placeholder `bodyLarge onSurfaceVariant α .75`; при активации — полноэкранный overlay с `OutlinedTextField` и историей | `SettingsScreen.kt` |
| **Tabs/chips** | `FilterChip` (M3 Expressive shape, selected `secondaryContainer`/`onSecondaryContainer`), табы библиотеки `PrimaryScrollableTabRow` (в `LibraryScreen.kt`) | `SpotikLikedSongsScreen`, `LibraryScreen.kt` |
| **Dialogs/Bottom sheets** | `ModalBottomSheet` с drag handle, `AppModalBottomSheet` (blur host опционально), `SheetTitle`, действия в `SegmentedActionGroup`; `AlertDialog` M3 | `AppModalBottomSheet.kt`, `AppAlertDialog.kt`, `SpotikOnboardingSheet.kt` |
| **Icons** | `androidx.compose.material.icons.Icons.Rounded.*` / `AutoMirrored.Rounded.*` + собственные `res/drawable/rounded_*_24.xml` (home, search, library_music, shuffle, repeat, favorite, lyrics, queue_music, download, etc.); в M3 Expressive — иконки Rounded, залитые для выбранного состояния | `res/drawable/rounded_*`, `MainActivity.kt` |

### 2.1 Что видно на скриншотах (визуальный разбор)

**Android, `artifacts/android-p56-20261230-014326/smoke/` и `.../android-p7-20261230-022522/smoke/` (720×1280, ru, тёмная fallback-схема `#6C4FF5`):**

- Фон почти чёрный с фиолетовым подтоном (`#141318`, не AMOLED-чёрный); поверхности карточек чуть светлее (`#201F25` / `surfaceContainerLow`).
- Верх экрана: круглая тональная кнопка «Назад» 48–56 dp (`surfaceContainerHigh`), под ней крупный жирный заголовок в две строки («Синхронизация Spotik», «Любимые песни», «Альбомы») — белый `onSurface`, занимает заметную часть высоты.
- «Синхронизация Spotik» (p7-sync): под заголовком подпись раздела «Библиотека» `titleMedium SemiBold`; две большие pill-кнопки `FilledTonalButton` (`secondaryContainer` ≈ `#484459`, текст `onSecondaryContainer` ≈ `#E5DFF9`, иконки MusicNote/Album 18 dp): «Любимые песни», «Альбомы»; ниже карточка «Сервер Spotik» (corner 24, `surfaceContainerLow`), заголовок с link-иконкой 22 dp; поле «Сервер» — контурный прямоугольник с тонкой рамкой `outlineVariant`, corner 4 dp; строка «ID устройства» (label `onSurfaceVariant`, значение `onSurface`); debug-предупреждение красным `error`; большая filled-кнопка «Сохранить» на всю ширину — лавандовая (`primary ≈ #C8BFFF`), тёмный текст, форма pill с expressive-морфом. Ниже начинается карточка «Токен Spotik» с key-иконкой.
- «Любимые песни» (p7-liked): счётчик «0 треков · 0 на устройстве» `bodyMedium onSurfaceVariant`; поиск — `OutlinedTextField` (прямоугольный, corner 4, рамка `outlineVariant`, иконка Search слева) на всю ширину; ряд фильтров-чипов «Новые / Старые / Топ / Название»: выбранный «Новые» залит `secondaryContainer`, остальные — outline; две большие кнопки «Слушать» (`primary` filled) и «Перемешать» (`tonal`), при пустом списке disabled: серо-фиолетовые, но всё равно pill-формы; в центре пустое состояние — фиолетовая `Cookie4Sided`-форма ≈112 dp с белой нотой 47 dp, ниже `headlineSmall` «Любимых песен пока нет» и `bodyMedium onSurfaceVariant` «Синхронизируйтесь с сервером Spotik, чтобы загрузить любимые треки.» (обрезка снизу из-за 720×1280).
- «Альбомы» (p7-albums): заголовок «Альбомы», по центру `Cookie4Sided` 112 dp с иконкой Album; «Альбомов пока нет» / «Синхронизируйтесь с сервером Spotik, чтобы загрузить альбомы.»
- Onboarding-sheet (p56 `spotik-screen.png`): `ModalBottomSheet` с закруглёнными верхними углами ~28 dp, drag-handle по центру, фон `surfaceContainerHigh`; заголовок «Подключить Spotik» `headlineSmall`; body `bodyMedium onSurfaceVariant`; два outlined-поля «Сервер», «Токен сервера»; внизу `TextButton` «Позже» и pill `Button` «Сохранить и подключить» (`primary`). За ним затемнён экран синка с тем же крупным заголовком.
- Старый p56 `spotik-liked.png` показывает нижнюю панель из 3 вкладок: широкая тёмная полоса `NavigationBarDefaults.containerColor` с закруглёнными верхними углами 32 dp, иконки 24 dp (Дом/Поиск/Медиатека) и подписи 13 sp; в p7 на вложенных экранах синка/любимых/альбомов панель скрыта.
- Любые диалоги/шиты — скругления 24–28 dp, фиксированные отступы 16–24 dp, кнопки pill/expressive.

**Ponify Linux сейчас (`docs/screenshots/*`, `artifacts/linux-l2-theme-20261230-011405/*`, 1097×740 crop):**

- Тёмная тема: чёрно-зелёный фон, seed `#1DB954` (primary мятно-зелёный ≈ `#5FDE97`), все акценты, выбранные чипы, табы, иконки — одного зелёного цвета; ярлык «Медиатека» слева в узком rail (иконка в светло-зелёной пилюле, подпись 10 sp), Home/Search отсутствуют.
- Библиотека: сверху широкий поиск-пилюля `surfaceContainerHigh` 28 dp иконка лупа + шестерёнка справа; таб «Локальная музыка» подчёркнут зелёной линией; ряд chips «Треки/Альбомы/Исполнители/Папки/Плейлисты/Избранное»; ниже плоский список: номер, квадратная обложка 44 dp corner 4, название 16 sp, исполнитель, длительность, «+» и меню; строки без карточек и без цветовых акцентов (выбранный трек — зелёный текст и зелёные PlayingBars). Снизу мини-плеер: `surfaceContainerHigh` corner 14, тонкий `MiniSeekBar` сверху, обложка-квадрат 40 dp corner 4, название/исполнитель, «+», prev/play/next.
- Настройки: `TopAppBar` с back-стрелкой и «Настройки» 20 sp, по центру колонка max 720 dp; поиск-пилюля 50 dp; карточки-группы corner 16 `surfaceContainer` с тенью-границей; строки: иконка в квадрате 38 dp corner 12 на `primary α 14%`, заголовок 15 sp, подпись 12 sp, шеврон — все иконки одинаково зелёные.
- «Вид и язык»: карточка «Язык», «Цвет» — 10 цветных кружков 36 dp (выбранный с обводкой 3 dp), chips «С обложки», «Matugen», переключатели «Тёмная тема», «Чёрный фон (экономит заряд на OLED)», «Подсветка», «Окно», «Сочетания клавиш»; все карточки 16 dp radius. Светлая тема — мятно-зелёная, фон `#F7FAF3`-подобный, карточки белые.
- Now Playing (десктоп, альбомная ориентация): фон — затемнённое размытое изображение (α 0.5) + градиент; слева большая квадратная обложка 460×460 corner 12, справа название 20 sp Bold, исполнитель зелёный, альбом, тонкий seekbar с круглыми маркерами и временем, ниже ряд иконок (shuffle, prev, круглая кнопка play 72 dp `primary`, next, queue, lyrics); верхний ряд — back, цикл, скорость, таймер, «⋮». Никаких expressive-форм/крупных заголовков/карточек.

---

## 3. Карта экранов PixelPlayer → Ponify Linux

### 3.1 Общая карта

| PixelPlayer (Android) | Состав и порядок блоков | Ponify Linux: цель | Статус/приоритет |
|---|---|---|---|
| **Главная** (`HomeScreen.kt`) | `Scaffold` + `HomeGradientTopBar` (круглая `FilledIconButton` меню, `FilledTonalButton` с иконкой и именем приложения, иконки действий); `LazyColumn` padding bottom + spacing **24 dp**: `YOUR_MIX` (hero 256 dp, title 64 sp авто-размер, collage, круглая LargeFAB Shuffle 36 dp) → `RECAP` → `CONTINUE_LISTENING` → `DAILY_MIX` → `JUMP_BACK_IN` → `SMART_MIX` → `RECENTLY_PLAYED` → `RECENTLY_ADDED` → `LISTENING_STATS`; wide-раскладка: Your Mix и collage рядом | `ui/screens/HomeScreen.kt` (сейчас скрыт в Ponify mode) + новый Ponify-home | **P1**: вернуть вкладку «Главная» с Ponify-контентом (см. ниже); P0 — только стили существующих секций, если Home включается |
| **Поиск** (`SearchScreen.kt`) | `DockedSearchBar` (rounded 28, `surfaceContainerHigh`), фильтры-чипы ALL/TRACKS/ALBUMS/ARTISTS/PLAYLISTS, история поиска (чипы + удаление свайпом), сетка жанров, секции результатов, карточки альбомов/артистов/плейлистов corner **26**, строки песен, `ExpressiveEmptyState`; свайп строки вправо — в очередь | `ui/screens/SearchScreen.kt` (сейчас скрыт) | **P0** стили; **P1** Ponify-поиск по локальной библиотеке + манифесту (`tracks`, `aliases`) |
| **Медиатека** (`LibraryScreen.kt`) | Вкладки/табы (Плейлисты/Альбомы/Исполнители/Треки/Папки/Жанры/Плейлисты), список песен карточками, сетка альбомов, `PrimaryScrollableTabRow`, FAB/меню создания плейлиста, multi-selection sheet, пустые состояния | `ui/screens/LibraryScreen.kt`, `LibraryLocalMusic.kt`, `components/TrackRowItem.kt` | **P0**: карточки/обложки/заголовок/чипы; **P1**: вкладки **Любимые песни**, **Альбомы** (Ponify) |
| **Настройки** (`SettingsScreen.kt`, `SettingsMainList.kt`) | `CollapsibleTopBarScreen("Настройки")`; поиск-пилюля 28/56 `surfaceContainerHigh`; `ExpressiveSettingsGroup` (corner 24, gap 2) из `ExpressiveNavigationItem` (круг 46 dp, фиксированные тона); порядок: Библиотека, Оформление, Воспроизведение, Текст песен, Эквалайзер, Поведение, Резервное копирование, Для разработчиков, Загрузки, Возможности устройства, **Синхронизация Spotik**, Аккаунты, О приложении; ниже версия | `ui/screens/SettingsRoot.kt`, `SettingsParts.kt`, `SettingsIndex.kt`, `DesktopSettingsSections.kt`, `DesktopAppShell.kt` | **P0** каркас/стили; **P1** добавить строку «Синхронизация Ponify» и настройки синка |
| **Оформление → Пресеты темы** (`ThemePresetSettingsScreen.kt`) | Описание, `PresetPreview` (28/20), сетка 3× тайлов 20 dp с цветовым диском 48 dp, «Свой цвет» → color picker; примечание о now-playing theme | `SettingsAppearance.kt` + новый `ThemePresetSettings` | **P0**: заменить 10 кружков/chips на пресеты Pixel + превью/сетку; **P1** палитра обложки/точность |
| **Оформление → Палитра обложки** (`PaletteStyleSettingsScreen.kt`) | Превью мини-плеера/скелетона, селектор 4 стилей (Tonal Spot/Vibrant/Expressive/Fruit Salad), слайдер точности 0..10, кнопка «Применить» | новый экран в `SettingsAppearance.kt`/`SettingsTheme` | **P1** (нужен HCT + извлечение seed как в Pixel) |
| **Оформление → Шрифты заголовков** (`TitleFontsSettingsScreen.kt`) | Превью заголовка «Ваш микс» 184 dp corner 28, список шрифтов с образцами, переключатель «Разные начертания альбомов» | новый экран | **P2** |
| **Now Playing / Full Player** (`FullPlayerContent.kt`, `ExpressivePlayerLayout.kt`) | Top bar (круглая collapse 42, PlayingFrom, OutputDeviceChip, закладка) → cover (full-bleed с плавлением/scrim или inset square 24) → metadata (title/artist, favorite, кликабельный артист) → progress (seekbar/waveform + времена) → transport 96 (prev/play/next, play weight 2.2, icon 44) → connected toolbar (shuffle/repeat/favorite/lyrics/queue/timer/eq/visualizer/add) → sheets (queue/lyrics) | `ui/screens/TrackScreen.kt`, `TrackControls.kt`, `TrackSeekBar.kt`, `TrackQueueSheet.kt` | **P0**: десктопная раскладка в стиле Pixel (wide = two-pane: cover + metadata/progress/controls; compact = expressive); фон `primaryContainer`/blur обложки, крупный заголовок |
| **Mini-player** (`MiniPlayerContentInternal`) | 64 dp, `primaryContainer`, круг cover 44, title 15/artist 13, prev 36, morph play 36, next 36, прогресс fill/line/ring, свайп | `ui/MiniPlayer.kt`, `MiniSeekBar.kt`; desktop `FloatingPlayer.kt` | **P0**: форма/цвет/круглая обложка/кнопки; `FloatingPlayer` — P2 |
| **Низ/верх навигация** (`PlayerInternalNavigationBar`, `MainNavItems`) | Главная/Поиск/Медиатека; default: indicator 64×32 corner 16; expressive: 76 dp плавающая пилюля 52 dp | `RustifyApp.kt` (Scaffold/NavigationRail) + `SpotikUiPolicy.kt` | **P0**: на десктопе — expressive rail (пилюля + подпись) или bottom-bar в узком окне; **P1** вернуть 3 вкладки |
| **Онбординг/Setup** (`SetupScreen.kt`, `SetupHero.kt`) | Страницы с morph-фоном из MaterialShapes, `ExpTitleTypography`, крупные кнопки, тема/язык/папка/бэкап | нет прямого аналога; `SpotikOnboardingSheet` используется на экране синка | **P1**: `SpotikOnboardingSheet` (ModalBottomSheet) при первом запуске без URL/токена; полноценный Setup — не обязателен для Linux |
| **Spotik/Ponify: Любимые песни** (`SpotikLikedSongsScreen.kt`) | См. §3.2 | новый `SpotikLikedSongsScreen.kt` | **P1** |
| **Spotik/Ponify: Альбомы + альбом** (`SpotikAlbumsScreen.kt`) | См. §3.2 | новый `SpotikAlbumsScreen.kt` | **P1** |
| **Spotik/Ponify: Синхронизация** (`SpotikSyncScreen.kt`, `SpotikOnboardingSheet.kt`) | См. §3.2 | новый `SpotikSyncScreen.kt` | **P1** |
| **Прочие экраны** (плейлист, альбом, артист, жанры, статистика, эквалайзер, радио и т.д.) | соответствующие M3 Expressive-экраны | существующие `PlaylistScreen.kt`, `AlbumScreen.kt`, `ArtistScreen.kt`, `MetricsScreen.kt`, `AudioLabScreen.kt`, `LogViewerScreen.kt` и т.д. | **P0** единые токены/формы для видимых; **P2** полировка скрытых апстрим-экранов |

### 3.2 Ponify-экраны (перенос с Android 1:1 по блокам)

#### «Любимые песни» (`SpotikLikedSongsScreen.kt`)

Порядок сверху вниз:

1. **`CollapsibleTopBarScreen`**: заголовок «Любимые песни» (`headlineMedium`, expanded height 180 dp, collapsed 64 dp), круглая `ExpressiveBackButton`; на десктопе — та же collapsing-шапка, но без status bar.
2. `LazyColumn`: padding start/end **16**, top **8**, bottom `miniPlayerClearance`, spacing **8**.
3. **Блок управления** (spacing 10):
   - счётчик `ui.allCount` / `ui.localCount`: «`N` треков · `M` на устройстве» — `bodyMedium onSurfaceVariant`;
   - `OutlinedTextField` full width: placeholder «Поиск любимых песен», leading `Icons.Rounded.Search`, singleLine;
   - `Row.horizontalScroll`: `FilterChip` сортировки: «Новые» (newest), «Старые» (oldest), «Топ» (top_rank), «Название» (title);
   - `PlayShuffleButtons`: «Слушать» / «Перемешать», disabled если `playableSongs` пуст; Play — по `playableSongs` с первой; Shuffle — `playSongsShuffled`.
4. **Содержимое**:
   - loading: `ContainedLoadingIndicator` по центру (padding vertical 48);
   - пустой поиск: `ExpressiveEmptyState(icon=Search, title=«Ничего не найдено», body=«Попробуйте другое название, исполнителя или альбом.»)`;
   - пустой список: `ExpressiveEmptyState(icon=MusicNote, title=«Любимых песен пока нет», body=«Синхронизируйтесь с сервером Spotik, чтобы загрузить любимые треки.»)`;
   - список `LikedSongRow`: `Surface(surfaceContainerLow, corner 20)`, padding 12/10, gap 12: обложка 52 corner 12; колонка title `bodyLarge Medium`, artist `bodyMedium onSurfaceVariant`, album `bodySmall onSurfaceVariant`; строка пилюль: «На устройстве» (`primaryContainer/onPrimaryContainer`) / «Нет файла» (`surfaceVariant/onSurfaceVariant`) + состояние wanted (если не DONE: `tertiaryContainer/onTertiaryContainer`); справа: длительность `labelMedium onSurfaceVariant` и `IconButton(Download, tint primary)` для отсутствующих локально. Клик по строке играет, если есть локальный файл.
5. На десктопе: те же блоки; `OutlinedTextField` можно оставить, но по Pixel-стилю — `OutlinedTextField` M3 (corner 4) или docked search 28 dp на усмотрение реализации (на Android в Spotik-экранах именно `OutlinedTextField`).

#### «Альбомы» (`SpotikAlbumsScreen.kt`) и «Альбом» (`SpotikAlbumDetailScreen`)

- Экран списка: `CollapsibleTopBarScreen("Альбомы")`; `LazyColumn` padding 16 / top 8 / spacing **10**; loading indicator; пустое состояние `ExpressiveEmptyState(icon=Album, title=«Альбомов пока нет», body=«Синхронизируйтесь с сервером Spotik, чтобы загрузить альбомы.»)`; список `AlbumCard`:
  - `Card` corner **24**, `surfaceContainerLow`; padding 14, spacing 10;
  - Row: обложка **76** corner **18**; колонка: название `titleMedium SemiBold`, исполнитель `bodyMedium onSurfaceVariant`, пилюля «Полный» (`primaryContainer/onPrimaryContainer`) если `group.complete`;
  - `LinearProgressIndicator(progress = present/total)` full width; подпись `bodySmall onSurfaceVariant` «`M` из `N` на устройстве» (или «`M` треков на устройстве» для v1);
  - notice (если есть) — `bodySmall`; `FilledTonalButton` full width «Докачать альбом» с иконкой Download 18 + gap 8, `ButtonDefaults.shapes()`.
- Детали альбома:
  - header: Row (обложка **104** corner **22**; название `headlineSmall SemiBold`, исполнитель `bodyMedium`, прогресс `bodySmall`), `LinearProgressIndicator`, `PlayShuffleButtons` («Слушать»/«Перемешать»), `FilledTonalButton` «Докачать альбом», баннер notice (`primaryContainer` corner 18 с Close 18), `SpotikSectionTitle("Треки")`;
  - строки треков: `Surface(surfaceContainerLow, corner 18)`, padding 12/10, gap 10; title `bodyLarge Medium`, subtitle `bodySmall onSurfaceVariant`, длительность `labelMedium`, пилюля статуса: «На устройстве» / «Нет в манифесте» / «Ручной разбор» / state wanted / «В очереди» / «Нет файла», цвет `secondaryContainer` по умолчанию; ошибка `NO_SOURCE_RECIPE` — `labelSmall onSurfaceVariant`.

#### «Синхронизация Spotik/Ponify» (`SpotikSyncScreen.kt` + `SpotikOnboardingSheet`)

- При первом открытии без `serverUrl` и без токена показывается **`SpotikOnboardingSheet`** (`ModalBottomSheet`, `skipPartiallyExpanded=true`, padding 24 horizontal / bottom 28, spacing 12): title `headlineSmall` «Подключить Spotik», body `bodyMedium onSurfaceVariant`, два `OutlinedTextField` (Сервер / Токен сервера password), ошибка `bodySmall error`; ряд вправо: `TextButton` «Позже» + `Button` «Сохранить и подключить»; успешное сохранение закрывает sheet.
- Основной экран: `CollapsibleTopBarScreen("Синхронизация Spotik")`, `LazyColumn` padding 16 / top 8 / spacing **12**, порядок items:
  1. **«Библиотека»** (`SpotikSectionTitle` `titleMedium SemiBold`): `FlowRow` из двух `FilledTonalButton` (`ButtonDefaults.shapes()`, иконки 18 + gap 8): «Любимые песни», «Альбомы»; notice-карточка `primaryContainer` corner 18, padding 12, `bodyMedium`, кнопка Close 18 / TextButton.
  2. **Сервер**: Card corner 24 `surfaceContainerLow`, padding 16 spacing 10; Row(Link 22 + title `titleMedium SemiBold` «Сервер Spotik»); `OutlinedTextField` label/placeholder «Сервер» (`https://player.r4r1ty.fun`); `SpotikInfoRow("ID устройства", value)` (label `bodyMedium onSurfaceVariant` слева, значение `bodyMedium Medium onSurface` справа, padding start 12); опционально debug-строка «Разрешить HTTP для локальной отладки» + `Switch` + красное пояснение `bodySmall error`; `Button` full width «Сохранить» (`ButtonDefaults.shapes()`).
  3. **Токен**: Card 24; Row(Key 22 + «Токен Spotik»); строка маскированного токена/«Токен не сохранён» `bodyMedium onSurfaceVariant`; предупреждение fallback `bodySmall error`; `OutlinedTextField` password «Токен сервера»; Row: `Button` «Сохранить» (enabled при непустом) + `OutlinedButton` «Очистить токен» (если есть).
  4. **Проверка соединения**: Card 24; заголовок «Проверить соединение»; при проверке `LoadingIndicator` 18 + текст «Проверка соединения…»; результат: `bodyMedium primary` «Подключено: протокол N, M мс, возможности: …» или `error` «Ошибка соединения: …»; `FilledTonalButton` full width с Refresh 18 «Проверить соединение».
  5. **Статус**: Card 24; заголовок + `LoadingIndicator` 20 при busy; `SpotikInfoRow` для фазы, последнего синка, курсора, pending ops, missing, downloading, protocol, features, last error; `LinearProgressIndicator` + подпись «шаг · N%» `bodySmall`; `Button` full width с Sync 18 «Синхронизировать»; `FilledTonalButton` full width с CloudDownload 18 «Докачать недостающие (N)» (disabled если 0).
  6. **«Очередь загрузок»** (`SpotikSectionTitle`); если пусто — `bodyMedium onSurfaceVariant` «Пока нечего скачивать.»; иначе `WantedRow`: Card corner 20 `surfaceContainerLow`, padding 14, spacing 6: title `bodyLarge Medium` + пилюля состояния; при активной загрузке `LinearProgressIndicator` (fraction или indeterminate) + `bodySmall` «N% · Состояние»; текст ошибки `bodySmall onSurfaceVariant`; Row из `TextButton` «Повторить» / «Вручную» / «Отменить» (условия: retry для любого != DONE; manual если state != NEEDS_MANUAL; cancel если не DONE/NEEDS_MANUAL).
  7. **Настройки**: Card 24, padding 16 spacing 4, `SpotikSectionTitle("Настройки")`; `ToggleRow` «Автосинхронизация» + описание `bodySmall onSurfaceVariant` + `Switch`; «Автодокачка недостающих» + описание.
  8. **Папка M3U**: Card 24, padding 16 spacing 10: Row с иконкой Folder в `Surface(ShapeCache.expressiveClover, color=secondaryContainer, contentColor=onSecondaryContainer)` padding 10 icon 20 + колонка (title `titleMedium SemiBold` «Папка M3U», путь/имя `bodySmall onSurfaceVariant`, 1 строка); hint `bodySmall onSurfaceVariant`; Row: `FilledTonalButton` «Выбрать папку» (weight 1, Folder 18) + `OutlinedButton` «Очистить папку» (Delete 18); `ToggleRow` «Писать M3U-плейлисты» + описание «Обновлять liked_newest, liked_oldest и top_2026».
- **Linux-отличия (обязательные):**
  - показывать **реальный путь** `~/Music/Ponify/.ponify/playlists` (или `config.library_root/.ponify/playlists`) и кнопку «Открыть папку»/выбор папки через desktop picker; SAF-подсказку Android не переносить;
  - токен: Secret Service `service=fun.r4r1ty.ponify`, `username=<device_id>`, fallback `~/.config/ponify/token` 0600 + предупреждение (не «Android Keystore»);
  - в статусе — реальные поля из `spotik-core` (SQLite meta/cursor/pending outbox/wanted), «последний синк» из `last_sync_at`;
  - кнопка «Синхронизировать» запускает `SpotikSyncRunner` в IO-корутине с `SyncLock` (конфликт с systemd-таймером → сообщение «locked»), без блокировки UI; «Докачать недостающие»/«Докачать альбом» — через постановку в `wanted`/`wanted.json` и запуск `ponify-fetcher` (см. §4.2).

### 3.3 Навигация на десктопе (адаптация PixelPlayer)

- PixelPlayer: телефон — нижний бар (default: 3 вкладки, indicator 64×32; expressive: плавающая пилюля), планшет/ширина ≥ medium — `NavigationRail`.
- Ponify Linux: для широкого окна — **expressive rail** шириной 80–88 dp: `surfaceContainer`/`surface`, сверху логотип/название, пункты как в `ExpressiveNavigationItems`: выбранный — пилюля `secondaryContainer` высотой 52 dp с иконкой 24 dp и подписью `labelLarge SemiBold` (цвет `onSecondaryContainer`), остальные — иконка 24 dp `onSurfaceVariant` с подписью/тултипом; внизу — «Настройки» (и синк-статус/точка). Для узкого окна (< 720 dp) — плавающий нижний expressive-бар (76 dp, side gap 14, bottom gap 12, selection pill 52, `primaryContainer`/`surfaceContainer`).
- В Ponify mode вернуть три пункта: **Главная** (Ponify-обзор: hero «Любимые песни»/«Ваша музыка», недавние, альбомы, статистика), **Поиск** (локальные треки + манифест/алиасы), **Медиатека** (Локальная музыка + Любимые + Альбомы). Шестерёнка настроек — в шапке/rail; в `SpotikUiPolicy` заменить `showNavDestination` (сейчас только Library) на три Ponify-направления; `startScreen = Library` пока сохранить до готовности Home.

---

## 4. План миграции `app-linux`

### 4.0 Что уже есть (L2, не переделывать с нуля)

- `sharedUi/.../theme/SpotikTheme.kt`: `MaterialExpressiveTheme` + `MotionScheme.expressive()`, OKLCH-схема (light/dark/AMOLED, 36 ролей + фиксированные отсутствуют), `SpotikTokens` (Seed `#1DB954`, Shapes, Spacing), `SpotikShapeCache` (прямоугольные аналоги cookie/clover/soft-burst), Roboto Flex, `LocalSpotikUiScale`/Density.
- `design-tokens.json` (корень `app-linux`): seed `#1DB954`, radii `{xs:4, sm:8, md:12, lg:16, xl:20, xxl:28, xxxl:32, huge:48}`, spacing `{4,8,12,16,24}`, 6 typography-токенов, 36 colorRoles; зеркало `shared/src/commonMain/kotlin/com/varuna/rustify/platform/SpotikDesignTokens.kt` с парсером и тестом паритета.
- `Look.kt`: `GREEN #1DB954`, `COLOURS` (10 hex: `1DB954,4FC3F7,7C9CFF,B388FF,FF80AB,FF8A65,FFB74D,FFEB3B,64FFDA,E0E0E0`), `COVER/SYSTEM/MATUGEN`, `look_dark=true` по умолчанию; `Theme.kt` читает `systemAccent()` (сейчас null на desktop) и `matugenAccent()` (`~/.config/ponify/matugen.properties`).
- `SpotikSymbols.kt`: Material Symbols Rounded (`material_symbols_rounded.ttf` 15.2 МБ), codepoints для Home/Search/LibraryMusic/Settings/Palette/Play/Pause/…; `SpotikSymbol()`.
- `SettingsAppearance.kt`: 10 кружков 36 dp + chips «С обложки/Matugen/Системный» + два `Switch` (тёмная/чёрный фон).
- Тесты: `SpotikThemeTest` (26 WCAG-пар light/dark/AMOLED по всем пресетам/произвольным hue, AMOLED pure black, перцептивность, matugen parser, prefs persistence, JSON↔Kotlin паритет, шрифты/лицензии, key-screen контракт без raw colors, `Look.dark` default, expressive API), `SpotikP0ContractTest`.
- Шрифты/лицензии: `roboto_flex.ttf`, `material_symbols_rounded.ttf`, `THIRD-PARTY-NOTICES`, `licenses/`.
- **Нет**: HCT/MCU, Pixel-пресетов, expressive-компонентов, GUI-синка/любимых/альбомов, Ponify-навигации (3 вкладки скрыты), dark/light follow-system, полноценной шкалы типографики.

### 4.1 P0 — тема, токены, шрифты, основные экраны (визуальный паритет)

| # | Файл/функция | Что сделать | Значения из PixelPlayer |
|---|---|---|---|
| P0-1 | `design-tokens.json`, `shared/.../SpotikDesignTokens.kt` | Поднять seed до **`#6C4FF5`**; расширить `colorRoles` до 48 (добавить `primaryFixed`, `primaryFixedDim`, `onPrimaryFixed`, `onPrimaryFixedVariant`, secondary/tertiary fixed); добавить radii для карточек/строк/групп/сегментов (`card 24`, `row 20`, `rowSmall 18`, `coverSm 12`, `coverMd 18`, `coverLg 22`, `group 24`, `segmentedRow 10`, `segmentedGap 2`, `sheet 28`, `dialog 28`); typography — полная шкала 15 стилей + `emphasized` веса; `SpotikDesignTokens` — константы/парсер/`spec()`. | см. §1.1, §1.2, §1.3 |
| P0-2 | `sharedUi/.../ui/theme/SpotikTheme.kt` (`SpotikTokens`, `spotikColorScheme`, `SpotikTheme`, `SpotikShapeCache`) | 1) `Seed = Color(0xFF6C4FF5)`; 2) добавить точные `PixelLightColorScheme`/`PixelDarkColorScheme` из Pixel `Color.kt` (48 ролей, §1.1.2) — для `seed == #6C4FF5` возвращать их (1:1 с Android-скриншотами); 3) AMOLED surfaces — точные hex `#000000/#080808/#101010/#181818/#242424` (§1.1.3) и `songGroupContainer`-хелпер; 4) `Shapes`: `extraSmall=4, small=8, medium=16, large=24, largeIncreased=28, extraLarge=28` (в CMP `Shapes` есть `largeIncreased`/`extraLargeIncreased`/`extraExtraLarge` — заполнить осмысленно: 28/28/48); 5) `SpotikShapeCache`: настоящие `MaterialShapes` (`Cookie9Sided`, `Clover8Leaf`, `SoftBurst`) через `RoundedPolygonShape`/`MaterialShapes.toPath()` + `Morph(Cookie4Sided, Square)` для empty state; 6) зарегистрировать полную variable-семью Roboto Flex (тонкие/жирные 300–900, `opsz`, `wdth`, `GRAD`) и `cachedVariableFont(weight,width,grade)`; 7) `spotikTypography` — все 15 стилей Pixel + `Emphasized` (Bold/ExtraBold) и `LocalTextStyle = bodyLarge`; 8) добавить `LocalRustifyDarkTheme`/`LocalRustifyAmoledTheme` (для фиксированных цветов, как `LocalPixelPlayerDarkTheme`). | §1.1–1.3; HCT-портирование или OKLCH для не-дефолтных seed — см. P1-1 |
| P0-3 | `Look.kt`, `Theme.kt` | Заменить `GREEN #1DB954` на `#6C4FF5`; `COLOURS` заменить на Pixel-пресеты (`ocean/mint/forest/amber/sunset/rose/lavender/graphite` + custom) с русскими названиями; ввести `AppThemeMode`-аналог (`FOLLOW_SYSTEM`/`LIGHT`/`DARK`, default `FOLLOW_SYSTEM`, миграция `look_dark`), `Theme.kt`: `dark = when(mode)…` (`isSystemInDarkTheme()`), `amoled` остаётся всегда тёмным; `Look.COVER/SYSTEM/MATUGEN` сохранить; `CoverAccent` заменить вычисление seed на Pixel-алгоритм (`extractSeedColor`: downscale 128, QuantizerCelebi/HCT, скоринг, accuracy 0..10, grayscale→neutral); добавить `paletteStyle` (TONAL_SPOT/VIBRANT/EXPRESSIVE/FRUIT_SALAD) и `colorAccuracy` в prefs и в генерацию. | §1.1.4–1.1.5 |
| P0-4 | `SettingsAppearance.kt` (+ новый `SettingsAppearanceSections.kt`) | UI как `ThemePresetSettingsScreen`: превью 28/20, сетка 3 колонки тайлов 20 dp с диском 48 dp, выбранный border 3 primary; секция «Палитра обложки» как `PaletteStyleSettingsScreen`: 4 стиля + слайдер точности 0..10; переключатели «Системная/Светлая/Тёмная», «Чёрный фон (AMOLED)», «Сглаженные углы» (smooth corners), «Системный шрифт» (если нужен), выбор шрифта заголовков (P2). | §1.1.4, §1.2, §1.3 |
| P0-5 | `SpotikSymbols.kt` | Добавить недостающие Material Symbols Rounded codepoints для Pixel-компонентов: `Album`, `Download`, `CloudDownload`, `Sync`, `Refresh`, `Link`, `Key`, `Folder`, `Delete`, `MusicNote`, `Close`, `ChevronRight`, `ExpandMore/KeyboardArrowDown`, `Timer`, `Speed`, `Waveform`, `Favorite` (filled/outline), `Menu`, `Tune`, `Shuffle`, `Repeat`, `Lyrics`, `QueueMusic`, `Info`, `Error`; проверить покрытие в тесте шрифта. Заменить `Icons.Default.*` в ключевых экранах на `SpotikSymbol`/`Icons.Rounded` (в CMP `material-icons-extended` доступен). | §2 |
| P0-6 | Новые `ui/components/expressive/` | Создать: `ExpressiveEmptyState.kt` (morph Cookie4↔Square, 112 dp, 47 dp, press spring/haptic-stub), `ExpressiveControls.kt` (`ExpressiveBackButton`, `pressMorphClip`, `SegmentedActionGroup/Item`, `SheetTitle`, `CollapsibleTopBarScreen`/`ExpressiveTopBar`), `PlayShuffleButtons.kt` (формы 60/14), `ExpressiveSettings.kt` (`ExpressiveSettingsGroup`, `ExpressiveNavigationItem` с 46 dp кругом и фиксированными `SettingsIconTone`), `ExpressiveNavigationRail.kt`/`ExpressiveNavBar.kt` (пилюля 52, 76/14/12, docked 64×72). | §1.2, §1.3, §2 |
| P0-7 | `RustifyApp.kt` (оболочка) | Заменить `NavigationRail`/`NavigationBar` на expressive-rail/плавающий бар (§3.3); убрать `Icons.Default.Home/Search` в пользу `SpotikSymbols` (`Home/Search/LibraryMusic` + filled variants); контейнеры `surface`/`surfaceContainer`; анимации входа экранов — `MotionScheme.expressive` или оставить текущие 240 ms до P2; **временно** можно оставить один пункт «Медиатека», но сетка/отступы/фон rail — как Pixel. | §3.3 |
| P0-8 | `screens/LibraryScreen.kt`, `LibraryLocalMusic.kt`, `components/TrackRowItem.kt` | Убрать «плоский» список: строки-карточки `surfaceContainerLow` corner **20**, padding 12/10, обложка **52** corner **12**, без номера/индекса; title `bodyLarge Medium`, subtitle `bodyMedium onSurfaceVariant`, duration `labelMedium`, like/more — иконки 24 `onSurfaceVariant`; группы: `LazyColumn` spacing 8, горизонтальные 16; заголовок — collapsing top bar / крупный `headlineMedium SemiBold`; поиск — `DockedSearchBar`/`Surface` corner 28 `surfaceContainerHigh`, min height 56, иконка Search `primary`; фильтры — `FilterChip` M3 Expressiveshape; пустые состояния — `ExpressiveEmptyState` (Cookie4Sided/SoftBurst); ошибка/настройка — card 24. | §1.2, §2, §3.1 |
| P0-9 | `screens/TrackScreen.kt`, `TrackControls.kt`, `TrackSeekBar.kt`, `TrackQueueSheet.kt` | Десктопная адаптация `ExpressivePlayerContent`: фон `primaryContainer` (или тонированный blur обложки как в Pixel, без тяжёлого blur на каждом кадре — готовить 96 px bitmap в `Dispatchers.Default`, crossfade 600 ms); wide (≥ 900 dp): cover square corner 24 слева (размер `min(height-? , width*0.42)`), справа metadata (`headlineSmall/headlineMedium` SemiBold, вторичный текст `onPrimaryContainer α .85`), seekbar, transport; compact: vertical expressive. Транспорт: высота **96 dp**, иконки prev/next 32 в тональных кнопках формы pill/rounded (`secondaryContainer`/`onSecondaryContainer`), центральная `PlayPauseMorphButton` (морф pill↔rounded square/cookie, иконка 44 dp, вес 2.2, «нажатие растягивает»); toolbar connected (`ToggleButtonGroup`/`ButtonGroupDefaults`), кнопки иконка 24, checked-цвета `primary/secondary/tertiary`; seekbar: idle 4 / drag 12 / container 24 (или waveform 3/2/32); top bar — круглая collapse 42, PlayingFrom, output chip; убрать `blur(80.dp)` на весь экран или заменить подготовленным backdrop’ом. | §1.5, §2, §3.1 |
| P0-10 | `MiniPlayer.kt`, `MiniSeekBar.kt` | Контейнер `primaryContainer`/`onPrimaryContainer`, height **64 dp**, corner pill (≈32 dp или параметр из настроек); обложка круглая **44 dp**; title 15 sp SemiBold -0.2, artist 13 sp α .85; кнопки 36 dp с `pressMorphClip` rest 18→10, play — `PlayPauseMorphButton`; прогресс: mode LINE (3 dp, inset 14, bottom 3) / FILL (`primary α .16`) / RING (2.5 + gap 2.5); свайп переключения оставить; `MiniSeekBar` переделать/убрать дублирующий seekbar (в Pixel прогресс рисуется фоном/линией/кольцом). | §2 |
| P0-11 | `SettingsRoot.kt`, `SettingsParts.kt`, `SettingsIndex.kt`, `DesktopSettingsSections.kt` | `CollapsibleTopBarScreen("Настройки")` с крупным заголовком; поиск-пилюля 28 `surfaceContainerHigh` min 56; меню — `ExpressiveSettingsGroup` (corner 24, gap 2) + `ExpressiveNavigationItem` (46 dp круг, фиксированные `SettingsIconTone` пары из `SettingsMainList.kt`); группы/порядок как в Pixel (адаптированные под Ponify): Вид и язык, Воспроизведение, Звук, Источники, Загрузки, Дополнительно + **Синхронизация Ponify**; строки: title 16/22, subtitle 13/17, gap 2, `surfaceContainer`, min 78; `SettingsCard` corner **24** padding 16; `Switch` с галочкой/крестиком; `SettingLink` иконка 46 dp круг с фиксированным тоном; `SettingsAppearance` — см. P0-4; убрать жёсткие `fontSize = 12/13/15.sp` в пользу typography. | §1.2, §1.3, §2 |
| P0-12 | `SearchScreen.kt` | Заменить `OutlinedTextField`-строку на docked-search (corner 28, `surfaceContainerHigh`, height ≥56, иконка `primary`); фильтры — чипы; строки результатов — карточки (26 dp для альбомов/артистов/плейлистов), `ExpressiveEmptyState` для пустого поиска; пока в Ponify mode Search скрыт — стили пригодятся после P1. | §2, §3.1 |
| P0-13 | `PlaylistScreen.kt`, `AlbumScreen.kt`, `ArtistScreen.kt`, `LogViewerScreen.kt`, `DesktopAppShell.kt` sign-in | Единые токены: back-кнопка 42 dp круг, collapsible title, card 24 `surfaceContainerLow`, cover radius 12/16/24, `ExpressiveEmptyState`; sign-in страницы — карточки/поля pill/кнопки expressive. | §1–2 |

**Важно по цветам:** на первом шаге P0 достаточно точных `LightColorScheme`/`DarkColorScheme` для DEFAULT и AMOLED-таблицы, чтобы совпасть со скриншотами; для остальных пресетов/обложек/палитр — см. P1-1 (HCT). Временно можно оставить OKLCH для не-дефолтных seed, но тесты контраста должны покрывать и новые фиксированные роли, и точные fallback-значения.

### 4.2 P1 — Ponify-экраны и GUI-синхронизация через `spotik-core`

1. **HCT-палитра (Pixel-паритет всех seed):**
   - `sharedUi/.../theme/PixelColorScheme.kt` (commonMain, без Android): портировать из `com.google.android.material:material-color-utilities` (Apache-2.0; добавить attribution в NOTICE/THIRD-PARTY-NOTICES) минимально нужное: `Hct`, `SchemeTonalSpot`, `SchemeExpressive`, `SchemeVibrant`, `SchemeFruitSalad`, `SchemeMonochrome`, `QuantizerCelebi`, `ColorUtils`; либо подключить MCU jar в `desktopMain` и вызывать через expect/actual. Использовать `generateColorSchemeFromSeed`-алгоритм 1:1 (§1.1.5): seed→HCT→scheme light/dark→48 ролей; fallback на OKLCH/статические схемы при ошибке. `SpotikTheme` переключается с OKLCH на HCT для всех seed/пресетов/обложки.
   - Расширить `Look`/`CoverAccent`: `AlbumArtPaletteStyle`, `AlbumArtColorAccuracy` в prefs (`look_palette_style`, `look_color_accuracy`); `CoverAccent` использовать `extractSeedColor` (как `ColorSchemeProcessor`), хранить pair light/dark, не сбрасывать предыдущую схему до готовности новой (как `ThemeStateHolder`).
2. **Мост `spotik-core` → UI (desktop):**
   - `sharedUi/build.gradle.kts` (`desktopMain`): `implementation(project(":spotik-core"))` (или перенести мост в `shared/desktopMain`, чтобы не тянуть в common). `SpotikPaths` уже знает `ponify`-пути: БД `~/.local/share/ponify/ponify/ponify.sqlite`, конфиг `~/.config/ponify/config.json`, токен `~/.config/ponify/token`, состояние `~/.local/state/ponify`, playlists `~/.local/share/ponify/ponify/playlists`.
   - Новый `sharedUi/src/desktopMain/kotlin/.../spotik/DesktopSpotikController.kt` (или `SpotikController`): состояние `StateFlow<SpotikUiState>` — `configured`, `serverUrl`, `deviceId`, `maskedToken/hasToken`, `loading`, `status` (phase/progressStep/progress 0..1/lastSyncAt/cursor/pendingOps/missingCount/downloading/protocol/features/lastError), `tracks`, `liked`, `albums`, `wanted`; методы:
     - `load()` — читает `SpotikConfigLoader.readFile(SpotikPaths.configFile)` (при отсутствии — not configured), токен через `TokenStore`/Secret Service `fun.r4r1ty.ponify` (fallback 0600); читает `SqliteSpotikStore(SpotikPaths.database).loadTracks()/loadWanted()/getMeta(...)/pendingOutboxCount()/cursorValue()`;
     - `saveServer(url)` — валидирует `SpotikApi.validateBaseUrl` (http только loopback/allowInsecure), пишет `config.json` атомарно (0644, без секретов), сохраняет `device_id`, `library_root` (по умолчанию `~/Music/Ponify`), `auto_download`, `fetcher_path`;
     - `saveToken(token)/clearToken()` — `SpotikSecrets`/`TokenStore` (keyring → fallback 0600, в логах только факт/masked, никогда значение); `testConnection()` — `SpotikApi.healthz/time` (без сохранения);
     - `syncNow()` — `withContext(Dispatchers.IO) { SpotikSyncRunner(config, paths, token, options).run() }`; соблюдает `SyncLock`; после — reload state; статус `last_error`/`last_sync_at` из store meta; писать `SpotikLog` без токена/URL с userinfo;
     - `downloadMissing()` / `downloadAlbum(albumKey)` / `retryWanted(trackId)` / `markManual` / `cancel` — пересчитать wanted (через `SpotikPlaylistWriter.generate`/`store.replaceWanted`) и запустить `SpotikSyncRunner` с `runFetcher=true`/`fetcherPath`; если fetcher не настроен — понятная ошибка, не падать;
     - `likedSongs(state)` — `tracks.filter { !it.deleted && it.isLiked }`, сортировки: Newest `addedAt desc`, Oldest `addedAt asc`, Top `topRank` (1..99, null в конец), Title; поиск по title/artists/album; «на устройстве» — `local_tracks`/файл существует по `libraryRoot.resolve(track.path)`; play — найти локальный `FullTrack` по пути/ISRC (через `LocalLibrary`/сканер, см. п.3);
     - `albums(state)` — активные `tracks.groupBy { it.album to it.albumArtist }`; `complete`/`expectedTotal`/`expectedTrackIds` из `AlbumCompletion` (v2), v1-fallback: `total = tracks.size`, `showExpectedTotal=false`; `presentCount` — сколько локально; детали — треки группы + статусы.
   - **Единый источник локальной музыки:** `SpotikConfig.libraryRoot` (`~/Music/Ponify`) добавить в `local_music_directories` (или переключать сканер на него), чтобы `LocalLibrary.localTracks` и `spotik-core` смотрели в одну папку; маппинг `Track.path` ↔ `FullTrack` по относительному пути/ISRC; при проигрывании «Любимых»/альбома передавать `List<FullTrack>` из локальных треков (игнорируя отсутствующие).
   - **Экраны и маршруты:** `sharedUi/.../Navigation.kt` — `Screen.LikedSongs`, `Screen.Albums`, `Screen.SpotikAlbum(key)`, `Screen.SpotikSync`; новые файлы в `sharedUi/.../ui/screens/` (или `.../ui/spotik/`): `SpotikLikedSongsScreen.kt`, `SpotikAlbumsScreen.kt`, `SpotikSyncScreen.kt`, `SpotikOnboardingSheet.kt`; добавить их в `when(currentScreen)` в `RustifyApp.kt`, в `SpotikUiPolicy` (доступность), `SettingsIndex`/`SettingsRoot` (строка «Синхронизация Ponify» в меню, слот в `CategorySections`); строки — перенести из `app/app/src/main/res/values-ru/strings_spotik.xml` в `sharedUi/src/commonMain/composeResources/values-ru/strings_*.xml` (и `values/`), заменить «Spotik» на «Ponify» согласно ребрендингу. Обновить `spotikTabs`/навигацию: Library-табы «Любимые песни»/«Альбомы»/«Треки»/…; кнопки быстрого перехода из синка; onboarding-sheet при первом открытии синка без URL/токена.
   - **M3U из UI:** в настройках синка — путь `<libraryRoot>/.ponify/playlists`, статус записи из `PlaylistStats`; кнопка «Открыть папку» через `platform.openUrl(file://…)`/desktop.
3. **Навигация Ponify:** реализовать 3 вкладки (Главная/Поиск/Медиатека) в expressive rail/bottom bar; `SpotikUiPolicy` — новые `showNavDestination`/`startScreen`; Home — Ponify-версия (hero «Любимые песни» с `PlayShuffleButtons`/счётчиком, «Недавно добавленные»/«Альбомы», «Продолжить» из `ContinueListening`), Search — поиск по локальным трекам + `Track`/`aliases` из `spotik-core`.

### 4.3 P2 — полировка

- `TitleFont` / `variedAlbumTitles` и экран выбора шрифтов заголовков; `LocalUseSmoothCorners` (smooth corners) для карточек/кнопок; «Системный шрифт»; blur обложки в плеере/шитах; `FloatingPlayer` в стиле mini-player; `Visualizer`/`CommandPalette`/`QueueSheet` — M3E-формы и токены; `SetupHero`-анимации на онбординге; локализация остальных языков (перенести `strings_spotik` в `values-*` при необходимости); subset Material Symbols (15.2 МБ → только используемые glyphs); анимации переходов экранов в стиле `Transitions.kt` (280/520 мс, shared-axis/fade-through M3E); desktop hover-состояния и тултипы для rail; кастомный цвет (color picker) как в `ThemePresetSettingsScreen`.

### 4.4 Тесты: обновить и добавить

| Тест/файл | Что проверить |
|---|---|
| `sharedUi/src/desktopTest/.../theme/SpotikThemeTest.kt` (обновить) | `designTokensJsonMatchesKotlinConstants`: seed **`#6C4FF5`**, новые radii/typography/48 roles; `lightDarkAndAmoledSchemesMeetWcagForAllPresetsAndHues`: **26+ пар** (добавить fixed-пары `onPrimaryFixed/primaryFixed`, `onPrimaryFixedVariant/primaryFixedDim`, secondary/tertiary fixed; `onSurface` на всех 5 surfaceContainer; `outline/surface` ≥3, `outlineVariant/surface` ≥1.5) для всех Pixel-пресетов + arbitrary hue; отдельно точные fallback-значения `#6C4FF5` (48 ролей) и AMOLED `#000000/#080808/#101010/#181818/#242424`; `Look` default seed/dark-mode; HCT seed extraction (если портирован): детерминизм, grayscale→monochrome, accuracy 0..10, style TONAL_SPOT/EXPRESSIVE/VIBRANT/FRUIT_SALAD; `Look.dark`/mode migration; `bundledFontsHaveCyrillicAndMaterialSymbolsGlyphs`: все новые codepoints и Roboto Flex кириллица; expressive API: `MotionScheme.expressive`, `MaterialExpressiveTheme`, `MaterialShapes` (`Cookie9Sided`, `Clover8Leaf`, `SoftBurst`, `Cookie4Sided`), `Shapes.largeIncreased=28`, `ButtonDefaults.shapes()`. |
| `SpotikThemeTest.keyScreensUseThemeRolesAndTokensInsteadOfHardcodedColors` (обновить) | В список key-screens добавить новые/изменённые файлы: `ExpressiveEmptyState.kt`, `PlayShuffleButtons.kt`, `ExpressiveControls.kt`, `ExpressiveSettings.kt`, `SpotikLikedSongsScreen.kt`, `SpotikAlbumsScreen.kt`, `SpotikSyncScreen.kt`, `SpotikOnboardingSheet.kt`, `DesktopSpotikController.kt` (без raw `Color.White/Black/Gray`, `Color(0x…)`, `AppBackground`, `AccentColor`); проверять `MaterialTheme.colorScheme`, `SpotikTokens.Shapes/Spacing`, `SpotikShapeCache`/`MaterialShapes`; для новых экранов допускается allowlist только для намеренных цветов (например, ничего). |
| Новый `SpotikUiLogicTest` (sharedUi/desktopTest или spotik-core commonTest) | логика экранов без Compose: liked-фильтр (`!deleted && isLiked`), сортировки Newest/Oldest/Top/Title (null topRank в конце), поиск по title/artists/album; albums-группировка v2 `album_completion` (`complete`, `expectedTotal`) и v1 fallback; `presentCount` по локальным файлам; `wanted` state-фильтры (retry/manual/cancel условия); маскирование токена; `saveServer` пишет `config.json` 0644 без токена; `token` только keyring/0600 (0600 проверять на temp-пути, не на реальном `~/.config/ponify/token`); `SpotikSyncRunner` с `MockEngine`/dry-run — статус не раскрывает секреты. |
| `SpotikP0ContractTest` (обновить при ребрендинге) | актуализировать ожидания `Ponify` (`SpotikMode.APP_NAME`, `fun.r4r1ty.ponify`, пути `~/.local/share/ponify`, `~/.config/ponify`, `~/.local/state/ponify`, `ponify.sqlite`, `KEYRING_SERVICE`), убедиться, что новые UI-файлы не обходят `SpotikUiPolicy`; существующие проверки сохранены. |
| Golden/screenshot (новые) | Compose desktop screenshot-тесты (Skiko render в `desktopTest`, фиксированный размер и шрифты) для ключевых экранов/состояний: Library (light/dark/AMOLED), Settings, Appearance/ThemePresets, Now Playing (wide + compact), MiniPlayer, Liked (empty + rows), Albums (empty + card), Sync (empty + status + wanted), Onboarding sheet; ru-локаль, seed `#6C4FF5`; хранить эталоны+diff в `artifacts` или `sharedUi/src/desktopTest/resources/goldens` (не обязателен, если нет инфраструктуры — заменить niri-скриншот-чеклистом). |
| Runtime smoke (niri) | Скрипт: запустить app-image, `grim` скриншоты light/dark/AMOLED, `playerctl`/`busctl` (MPRIS), лог без секретов/исключений; проверка персистентности темы после рестарта; проверить `~/.local/share/ponify/ponify/ponify.sqlite` не содержит токен. |

### 4.5 Как проверить визуально (niri + grim)

1. Окружение и сборка (как в L2/HiDPI):
   ```bash
   source /home/alex/dev/spotik/artifacts/linux-spike-20261229-232441/env.sh
   cd /home/alex/dev/spotik/app-linux
   ./gradlew -Prustify.desktop=true -Prustify.loginHelper=false \
     :desktopApp:createDistributable :sharedUi:desktopTest :shared:desktopTest :spotik-core:desktopTest
   ```
2. Быстрая проверка темы без данных: `--ponify-theme-demo --dark` / `--light` / `--dark --amoled` (обновить `SpotikThemeDemo.kt`, чтобы галерея показывала новые компоненты: empty state, Play/Shuffle, settings group, mini-player, палитру).
3. Запуск: `desktopApp/build/compose/binaries/main/app/Ponify/bin/Ponify` (после ребрендинга; до — `.../Spotik/bin/Spotik`), лог в `~/.local/state/ponify/app.log`; на niri окно разворачивается на tile (HiDPI scale из `SpotikUiScale`).
4. Переключить тему через Настройки → Вид и язык (или prefs `look_dark`, `look_black`, `look_accent` в `rustify_settings`/новых ключах); для каждого режима light / dark / AMOLED снять:
   ```bash
   grim -g "$(niri msg --json windows | jq -r '.[] | select(.app_id|test("ponify|spotik";"i")) | "\(.pid) \(.title)"' ...)" shot.png
   # проще: grim /tmp/opencode/shot-<theme>-<screen>.png (полный экран) и обрезать окно в редакторе/ImageMagick
   ```
   Проверить: Медиатека (список/пустое состояние), Настройки, Вид и язык (пресеты/палитра), Now Playing (широкое и узкое окно), Mini-player, Любимые песни (пусто/данные), Альбомы (пусто/карточка), Синхронизация (форма/статус/очередь), onboarding-sheet.
5. Проверить ru-текст без tofu, Material Symbols во всех кнопках, отсутствие зелёного `#1DB954`, отсутствие старых квадратных обложек 4 dp/плоских строк, контраст текста на `surfaceContainer*` (визуально + тест WCAG), AMOLED поверхности ровно `#000000` (кроме surfaceContainer*), радиусы карточек 24/строк 20.

---

## 5. Риски и ограничения

### 5.1 Compose Multiplatform 1.13 Material3 vs Android Material3

Проверено по фактическому артефакту `org.jetbrains.compose.material3:material3-desktop:1.13.0` (и `material3-android/iosarm64/...` в кэше Gradle) и компиляции `SpotikTheme.kt`:

| API PixelPlayer | В CMP Material3 1.13 | Примечание |
|---|---|---|
| `MaterialExpressiveTheme`, `MotionScheme.expressive()/standard()` | **Есть** (`MaterialThemeKt`, `MotionScheme`, `SpotikTheme.kt` уже использует) | Полностью доступно на desktop |
| `MotionScheme.fast/default/slowSpatialSpec/EffectsSpec` | **Есть** | Использовать вместо ручных `spring/tween` |
| `MaterialShapes` (`Cookie4Sided`, `Cookie9Sided`, `Clover8Leaf`, `SoftBurst`, …) | **Есть** (`androidx.compose.material3.MaterialShapes`), `androidx.graphics:graphics-shapes-desktop:1.1.0` приходит транзитивно из material3; в кэше есть также `graphics-shapes-android/iosarm64/iossimulatorarm64` | Для `Morph`/`RoundedPolygon`/`toPath` в commonMain проверить/явно добавить зависимость под все таргеты (web/wasm не проверен — там можно fallback на rounded rect/без morph) |
| `Shapes` с `largeIncreased`, `extraLargeIncreased`, `extraExtraLarge` | **Есть** (8 полей в `Shapes`) | В `SpotikTokens.Shapes` сейчас заполнены только 5 из 8 — добавить |
| `Typography` `*Emphasized` (15 полей) | **Есть** | Нужно задать вручную (иначе копии baseline) |
| `ButtonDefaults.shapes()/shapesFor(dp)`, `IconButtonDefaults.shapes()`, `ToggleButtonDefaults`, `ButtonGroupDefaults`, `MenuDefaults` группы/`itemShape`, `MenuDefaults.groupVibrantContainerColor/itemVibrantColors`, `LoadingIndicator`, `LinearWavyProgressIndicator/ContainedLoadingIndicator`, `WavySlider` | **Есть** в jar (проверено `javap`) | Можно портировать `PlayShuffleButtons`, `ExpressiveDropdownMenu`, `Settings`-компоненты почти 1:1 |
| `dynamicLightColorScheme/dynamicDarkColorScheme` | **Нет на Linux** (Android API 31+ only) | Заменить источниками: seed/пресеты, обложка, `~/.config/ponify/matugen.properties`, системный акцент (на desktop `systemAccent()` пока `null` — можно позже через XDG portal/gsettings) |
| `MaterialShapes.toShape()` / `RoundedPolygon.toPath()` | `MaterialShapesKt.toShape` — `@Composable`; `toPath` расширения есть | Для `ShapeCache` лучше свой `RoundedPolygonShape` (как в Pixel) с кэшем Outline, чтобы не зависеть от `@Composable toShape` |
| `AbsoluteSmoothCornerShape` (`racra.compose.smooth_corner_rect`) | **Нет** (Android-библиотека) | Либо не переносить настройку smooth corners (оставить обычные радиусы), либо реализовать smooth-corner path вручную (P2, не блокер) |
| Android haptics, status/navigation bars, `WindowInsets.statusBars`, edge-to-edge, `dynamic*`, `Media3`, Room/DataStore | Android-only | На Linux не нужны; отступы окна — `WindowInsets(0)`/desktop, `LocalSpotikUiScale` для HiDPI |
| `androidx.compose.material3.adaptive` | Не использовать в CMP-коде без проверки | Адаптивность сделать на `windowWidthDp()`/`isLandscape()`/`BoxWithConstraints` |
| `material-color-utilities` (HCT, `SchemeExpressive` и др.) | **Нет в CMP**; Android-классы из `com.google.android.material` недоступны на JVM desktop | Нужен порт/зависимость MCU (Apache-2.0) либо временно оставить OKLCH + точные fallback-схемы |

### 5.2 Шрифты

- Google Sans Flex (`gflex_variable.ttf`) **не содержит кириллицы** (проверено `fc-query`: диапазоны `20-7e`, `a0-107`, … без `0400–045F`), поэтому на Android русский текст рисуется системным fallback-шрифтом; переносить Google Sans Flex в Linux бессмысленно и юридически рискованно. **Roboto Flex** (`genre_variable.ttf` в Android, `roboto_flex.ttf` в Linux) содержит кириллицу и OFL-1.1 — использовать его.
- Отличия визуала: у Google Sans Flex есть ось `ROND` (округлость), у Roboto Flex — нет; заголовки Pixel (`width 152, ROND, XTRA`) нельзя повторить 1:1. Компенсация: `FontVariation` Roboto Flex (`wght 650–800`, `wdth 120–150` для крупных заголовков, `GRAD`, `opsz`), `TextGeometricTransform(scaleX)` для эффекта широкого заголовка (как `ExpTitleTypography`), жирные Emphasized-стили.
- В Linux `spotikFontFamily()` регистрирует только 4 начертания (400/500/600/700) с фиксированными `opsz/wdth`; для новых стилей (ExtraBold, Light, Bold 800, display) добавить полный набор вариаций или фабрику `variableFontFamily` с кэшем по (weight,width,grade,opsz) — иначе Compose синтезирует жирность/выберет ближайшее начертание и заголовки будут выглядеть тоньше Pixel.
- Material Symbols Rounded 15.2 МБ (полный variable); subset — P2; при добавлении codepoints проверять `SpotikThemeTest.bundledFontsHaveCyrillicAndMaterialSymbolsGlyphs`.

### 5.3 Dynamic color и палитра

- На Linux нет wallpaper Material You; аналог источников: seed/пресеты, обложка, matugen, будущий системный акцент (XDG portal). По умолчанию — `#6C4FF5` (как fallback Pixel).
- Текущая OKLCH-палитра Linux даёт похожие, но не идентичные тона M3 HCT (особенно tertiary/контейнеры и fixed-роли); для полного паритета нужен HCT-порт (P1-1) или хотя бы точные fallback-схемы для DEFAULT/AMOLED (P0).
- `matugen.properties` читается при старте; watcher — не реализован; `systemAccent()` на desktop `null`.
- Пресеты Pixel генерируются `SchemeTonalSpot` от seed + error-роли fallback; если на Linux использовать OKLCH для пресетов, их оттенки разойдутся (тесты контраста всё равно обязательны).

### 5.4 Десктоп vs телефон, safe areas

- В Android safe areas/`WindowInsets`/edge-to-edge/status bar стили — на Linux отсутствуют; использовать `WindowInsets(0)`/отступы окна, `SpotikUiScale`/`LocalDensity` (niri HiDPI) и `WindowMemory` уже учтены.
- Компоновка: телефон 360–430 dp; Linux окно 1100–2900 px / логически ~960–1600 dp (niri scale 1.75). Нельзя копировать телефонные фиксированные ширины 1:1:
  - контентные колонки ограничивать по ширине (настройки `max = 720 dp` уже есть; списки/плеер — `max ~1100–1200 dp` или двухпанельный layout);
  - bottom nav на широком окне заменять expressive rail; на узком (< 720 dp) — плавающий bottom bar;
  - Now Playing: при ширине ≥ 900 dp — двухпанельная раскладка (обложка слева, управление справа — как Pixel foldable two-pane), на узком — вертикальная expressive;
  - `hover/focus/keyboard` (Tab, Enter, Ctrl+K) — обязательны на десктопе; ripple/нажатия должны работать и мышью; тултипы для rail;
  - safe area для FloatingPlayer/окон — учитывать `SpotikUiScaleResolver.awtScale()` и screen bounds (уже сделано).
- Плотность/масштаб: не уменьшать touch-targets ниже 48 dp (мышь точнее, но M3-спецификация и доступность); использовать `LocalDensity` override из `SpotikTheme`, не хардкодить px.
- Скроллбары: на desktop нужны `VerticalScrollbar`/колесо мыши; в Pixel-экранах `LazyColumn` без скроллбара — на Linux добавить вертикальный скроллбар (как уже в `LibraryLocalMusic`/`VerticalScrollbarWithTooltip`), не ломая отступы.

### 5.5 Данные, секреты, производительность

- `spotik-core` сейчас только `desktopMain` (JVM); в `sharedUi` подключать через `desktopMain`/expect-actual, чтобы не тянуть JVM-зависимости в iOS/Wasm. Android-клиент использует свой Room-слой — не путать.
- Токен: только Secret Service `service=fun.r4r1ty.ponify`, `username=<device_id>` или файл `~/.config/ponify/token` 0600; **никогда** в `config.json`, SQLite, prefs, логах, argv. URL с userinfo отклонять до логирования (`SpotikApi.validateBaseUrl`). В UI показывать только маску/наличие токена.
- `~/.config/ponify/config.json` — 0644, без секретов; путь библиотеки по умолчанию `~/Music/Ponify` (`SpotikConfigLoader.defaultLibraryRoot`), согласовать с `LocalLibrary`/`SpotikUiScale` и сканером, иначе «Любимые» будут считаться отсутствующими.
- `SpotikSyncRunner` синхронный и блокирующий (`runBlocking`, `flock`), с fetcher до 300 с; запускать только в `Dispatchers.IO`, не на UI-потоке; показывать прогресс/фазу, блокировать повторный запуск (или показывать «locked»); systemd-таймер может держать lock.
- `ponify-fetcher` bridge не реализован (O16): кнопки «Докачать» должны корректно работать без fetcher (очередь wanted + сообщение об ошибке/настройке пути), не выдумывать передачу токена в argv.
- Производительность: анимации `Morph`/`MaterialShapes` — только в draw-фазе, path/outline кэшировать (как `RoundedPolygonShape`/`PlayPauseMorphShapes`); blur обложки на desktop делать по уменьшенной копии (96 px) в фоне и кэшировать, не `blur(80.dp)` по full-screen каждый кадр; `CoverAccent`/`extractSeedColor` — в `Dispatchers.Default`, схему держать в памяти.
- Лицензии: при копировании/порте HCT (Apache-2.0, Material Color Utilities) добавить уведомление в `NOTICE`/`THIRD-PARTY-NOTICES`; не тянуть Google Sans Flex; Roboto Flex/Material Symbols уже отражены.

---

## 6. Чек-лист приёмки «Linux выглядит как PixelPlayer»

Проверять на скриншотах light / dark / AMOLED (ru), окно niri и/или golden-тестах:

- [ ] **Цвет:** дефолт — `#6C4FF5` Tonal Spot; тёмный фон `#141318`, `primary #C8BFFF`, карточки `surfaceContainerLow #1C1B20`/`surfaceContainer #201F25`; светлая — `#FDF8FF`/`#5F5791`; AMOLED — `background/surface #000000`, `surfaceContainer #101010`, `surfaceContainerHigh #181818`; нигде нет зелёного `#1DB954`/старых зелёных акцентов; пресеты «Океан/Мята/…/Графит» и «Свой цвет» на месте.
- [ ] **Режим темы:** по умолчанию системная (или light/dark явно), AMOLED всегда тёмный даже при светлом режиме; переключение live, сохраняется после рестарта.
- [ ] **Формы:** карточки/строки 24/20/18, обложки 12/18/22, группы настроек 24 с gap 2, кнопки Play/Shuffle формы 60/14, empty state — `Cookie4Sided` с morph на нажатие, папка/аватар — clover/cookie, expressive-пилюля навигации; нет старых 4 dp обложек и 16 dp карточек.
- [ ] **Типографика:** Roboto Flex рендерит всю кириллицу без tofu; крупные жирные заголовки экранов (collapsible, `headlineMedium`/Emphasized) сверху; стили 15 шт. + Emphasized; настройки 16/13 sp, mini-player 15/13; Material Symbols Rounded во всех иконках, выбранные иконки filled.
- [ ] **Навигация:** expressive rail на широком окне (выбранная пилюля `secondaryContainer` 52 dp с иконкой+подписью) / плавающий бар на узком; 3 вкладки «Главная / Поиск / Медиатека» (или как минимум стилизованный rail с Медиатекой и шестерёнкой); нет одинокой узкой колонки 66 dp со старой иконкой.
- [ ] **Медиатека:** поиск-пилюля 28/56 `surfaceContainerHigh`, заголовок/секции как Pixel, строки-карточки с обложкой 52/12 и без номеров, пустые состояния на cookie-форме 112 dp с заголовком `headlineSmall`, а не голый текст.
- [ ] **Now Playing:** фон `primaryContainer`/тонированный blur, квадратная обложка 24 dp (или full-bleed), крупные метаданные, transport 96 dp с morph-кнопкой Play/Pause (pill ↔ rounded square/cookie), connected toolbar, тонкий seekbar (4→12 dp), круглая collapse-кнопка 42 dp; на широком окне — двухпанельная раскладка, а не «обложка 460 + мелкий текст».
- [ ] **Mini-player:** 64 dp, `primaryContainer`, круглая обложка 44 dp, title 15 SemiBold / artist 13, кнопки 36 dp с morph-скруглением, прогресс line/fill/ring; в FloatingPlayer — те же цвета/круглая обложка.
- [ ] **Настройки:** collapsing-заголовок «Настройки», поиск-пилюля, группы 24/gap 2, строки 78 dp с круглыми цветными иконками 46 dp (фиксированные тона, а не всё зелёное), заголовок 16/22 + подпись 13/17; карточка «Вид и язык» — сетка пресетов 3 колонки с превью и цветовым диском; настройка «Синхронизация Ponify» в меню.
- [ ] **Ponify-экраны:** «Любимые песни» (счётчик, поиск, чипы сортировки, Play/Shuffle 56 dp, карточки 20 с обложкой 52/12, пилюли «На устройстве/Нет файла», empty state с нотой), «Альбомы» (empty state с Album, карточка 24 с обложкой 76/18, «Полный», прогресс, «Докачать альбом»), «Синхронизация» (quick links, карточки сервера/токена/соединения/статуса, очередь wanted, настройки, папка M3U с clover-иконкой, onboarding-sheet с полями/кнопками) — порядок блоков и стили как в §3.2; данные идут из `spotik-core` (`ponify.sqlite`), токен не светится в UI/логах.
- [ ] **Контраст/доступность:** WCAG AA для всех пар light/dark/AMOLED (включая fixed-роли и новые экраны), outline/surface ≥ 3:1, touch targets ≥ 48 dp, клавиатурная навигация и фокус на десктопе.
- [ ] **Тесты/сборка:** `:sharedUi:desktopTest` (theme + новые logic/key-screen/golden тесты), `:shared:desktopTest`, `:spotik-core:desktopTest`, `:spotik-core:spotikLiveTest` (если есть стенд) зелёные; app-image/RPM собираются; на niri нет исключений/утечек секретов в логе; prefs/тема переживают рестарт.
