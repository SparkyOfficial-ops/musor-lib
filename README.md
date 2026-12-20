# musorlib

Небольшая Kotlin-библиотека для плагинов **Paper 26.3 / Java 25**: уборка временных объектов сцен, аллокатор слотов, top-down камера, посимвольный диалог и мелкие шорткаты для Paper & PDC.

## Модули

1. **`musorlib.scope`** (`GarbageScope`, `GarbageScopeRegistry`, `InvSnapshot`, `SlotAllocator`)
   - Единый скоуп на сессию: регистрирует `Entity`, `BlockState` (снимок области), Adventure/Bukkit `BossBar`, `BukkitTask`, `InvSnapshot` и произвольные коллбэки `onDispose { ... }`.
   - `scope.dispose()` откатывает всё в обратном порядке (LIFO), изолируя ошибки.
   - `GarbageScopeRegistry` автоматически вызывает `dispose()` при `PlayerQuitEvent`, `PlayerChangedWorldEvent` и `disposeAll()` в `onDisable()`.
   - `SlotAllocator` выделяет слоты внутри `world.worldBorder` и чистит старые `propKey`-сущности.

2. **`musorlib.cam`** (`TopDownCam`, `CamInput`)
   - Спавн `ItemDisplay`-камеры, авто-перепривязка в `PlayerTrackEntityEvent`, блокировка `PlayerStopSpectatingEntityEvent`.
   - `player.readCamInput()` / `cam.input()` — чтение `player.currentInput` в `(dx, dz, jump, sneak, sprint)`.

3. **`musorlib.text`** (`Typewriter`)
   - Посимвольная машина состояний с `holdTicks`, озвучкой (`Sound.BLOCK_NOTE_BLOCK_DIDGERIDOO`), `onDone`, `onLine`, `skip()`, `reset()`.

4. **`musorlib.trash`** (`RateWindow`, `ItemPdcExt`, `ScoreboardGarbage`)
   - `RateWindow<K>` — потокобезопасный скользящий счётчик за окно (по умолчанию 1000 мс).
   - `item.noItalic()`, `item.pdcSet(key, value)`, `item.pdcGet<T>(key)`, `item.serializeAsBytesBounded(maxBytes)`.
   - `ScoreboardGarbage` и `ScoreboardGarbage.purgeByPrefix(scoreboard, "oci${plot}_")`.

## Подключение в `oci`

В `settings.gradle.kts` корневого проекта:

```kotlin
include("musorlib")
```

В `build.gradle.kts` корневого проекта (`oci`):

```kotlin
dependencies {
    implementation(project(":musorlib"))
}
```

`shadowJar` автоматически упакует `musorlib` внутрь `oci-2.5.jar` без публикации в Maven.

> Если в корневом `build.gradle.kts` уже объявлена версия `kotlin("jvm")`, уберите `version "..."` из `plugins { kotlin("jvm") }` в `musorlib/build.gradle.kts` (или подключите через `includeBuild("musorlib")`).
