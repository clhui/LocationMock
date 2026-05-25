# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Build & Run

```bash
# Build debug APK
./gradlew assembleDebug

# Build release APK
./gradlew assembleRelease

# Install on connected device/emulator
./gradlew installDebug

# Run lint
./gradlew lint
```

Android Studio is the expected IDE. The project uses Gradle 8.7, AGP 8.3.0, Kotlin 1.9.23, and targets SDK 34 (min 26).

## Architecture

Single-Activity Compose app. `MainActivity` owns the `MockLocationService` binding and passes callbacks down to composables.

**Service layer** — `MockLocationService` is a foreground service that registers a test GPS provider via `LocationManager.addTestProvider()` and pushes mock `Location` objects every second. The Activity binds to it for state queries (`isRunning`, `getCurrentLocation`) and control (`updateLocation`). The service is the only component that holds the `ACCESS_MOCK_LOCATION` permission requirement at runtime.

**UI** — `MainScreen` is the single screen, composed of:
- An osmdroid `MapView` embedded via `AndroidView`, with a draggable marker and a polyline overlay for route display
- `TopInfoBar` showing mock status and reverse-geocoded address
- `BottomControlPanel` with action buttons (search, favorites, route mode, start/stop)
- Dialog/sheet composables for search (`SearchDialog`) and favorites (`FavoritesSheet`)

**Data** — `LocationRepository` wraps DataStore Preferences, storing favorites as a JSON-serialized list (max 20). The `favorites` field is a `Flow<List<FavoriteLocation>>` collected as Compose state.

**Geocoding** — `GeocodingHelper` is a singleton object calling Nominatim (OpenStreetMap) for forward search and reverse geocoding via OkHttp + Gson.

**Theme** — `LocationTheme` supports light/dark based on system setting, with Teal/Orange brand colors.

## Key Behaviors

- The mock location check (`Settings.Secure.MOCK_LOCATION`) verifies the app is selected in Developer Options before starting.
- osmdroid tile cache is configured to use the app's internal `cacheDir`, so `WRITE_EXTERNAL_STORAGE` is only requested on API < 29.
- Route simulation (`simulateWalk`) interpolates between GeoPoints at a configurable speed (m/s), updating the marker and optionally the mock location each second.
- Reverse geocoding has a 1500ms debounce in the `LaunchedEffect` to avoid rate-limiting Nominatim during drags.
