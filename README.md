# Relax — Android Travel Planner (Kotlin & Jetpack Compose)

**Relax** is a sleek, tactile, personal travel companion for Android built in **Kotlin** and **Jetpack Compose**—combining iOS-inspired map-and-sheet architecture, original custom typography (`RethinkSans`, `InstrumentSans`, `Caveat`, `Signature`), 91 custom vector icons, bouncy spring physics, worldwide place search, live social travel videos, and smart route planning.

> [!NOTE]
> **Disclaimer & Inspiration**: **Relax** is an independent project that draws design and workflow inspiration from the popular **Rhyme** travel and itinerary planner app by **Logos Studio Inc.** (Logo Studios). Relax is **not** affiliated, associated, authorized, endorsed by, sponsored by, or in any way officially connected with **Rhyme**, **Logos Studio Inc.**, or any of its subsidiaries or affiliates.

## Key Features

- **Personal Workspace & Real Join Date (`SimpleLoginScreen.kt`, `PassportProfileScreen.kt`)**:
  - Clean, user-owned workspace with zero forced templates, fake profiles, or cloud sign-in gates.
  - Records your real join date (`Joined since <actual date>`) on first sign-in and supports one-tap `.json` export/import (`relax_backup_*.json`) via file picker, clipboard, or system share sheet.
- **Functional Cross-Device Share Codes (`ShareCodeCodec.kt`)**:
  - Generate self-contained compressed **Trip (`RLXT-...`)** and **List (`RLXL-...`)** share codes and `relax://join?code=...` deep links that transfer full multi-day itineraries, lists, notes, and exact GPS pins between devices without a backend server.
- **Every City, Town, Village & Venue on Earth (`WorldPlacesService.kt`, `world_cities.json`)**:
  - Combines 3,040 bundled world cities & 3,274 GPS-enriched airports offline with live **OpenStreetMap Photon** and **Wikipedia GeoSearch** so any village, island, café, restaurant, hotel, or landmark worldwide can be searched, discovered, or pinned via map long-press.
- **Context-Accurate Link, Note & Screenshot Importing (`AddImportSheet.kt`, `SmartLocationParser.kt`, `SocialMediaService.kt`)**:
  - Reads real **TikTok / YouTube oEmbed**, OpenGraph metadata, **Google Maps `@lat,lng` URLs**, structured notes, and **on-device ML Kit OCR** on screenshots to geocode the exact venues & city in your content.
- **Smarter Relax AI Trip Assistant (`RelaxAiEngine.kt`, `TripDetailScreen.kt`)**:
  - Live 5-day destination weather & local essentials (currency, plugs, tipping) via **Open-Meteo**, real venue discovery in any city, smart packing checklist items, morning start-time shifting, and **2-opt TSP** route uncrossing.
- **Live Social Media Travel Videos (`ExploreScreen.kt`)**:
  - Streams real creator `.mp4` / HLS travel videos from public social feeds via **Media3 ExoPlayer** with tap-to-pause, mute toggle, hold-for-2x speed, destination/topic sheets, custom video URL import, and live caption-to-map place matching.
- **Custom Trip & Going-Home Countdown Widgets (`RelaxCountdownWidgetReceiver.kt`, `TripCountdownWidgets.kt`)**:
  - Counts down **days until your trip** AND **days until going home** both in-app (Dual Horizon, Boarding Pass, and Minimal Ring Dial styles) and via an installable **Android Home Screen Widget**.
- **60fps GPU Vector HD World Map & Pinch-to-Zoom 3D Globe (`RhymeMapView.kt`, `InteractiveGlobeCanvas.kt`)**:
  - Razor-sharp native vector maps powered by **MapLibre** & keyless **OpenFreeMap** with 5 switchable layers (**Liberty Vector HD** with 3D buildings, **Minimal Light**, **Night Dark**, **Topographic HD**, and **Satellite HD**), smooth rotation/tilt, long-press anywhere to pin & reverse-geocode, and a pinch-to-zoom 3D Orthographic Travel Globe with UV blacklight passport stamps.
- **7 App Themes, Bouncy Physics & 3D Scrolling Wheels (`Theme.kt`, `MotionAndPickers.kt`)**:
  - Switch live between 7 light & OLED dark themes (**Relax Sky**, **Midnight Dark**, **Amalfi Terracotta**, **Kyoto Matcha**, **Santorini Cobalt**, **Tokyo Sunset**, **Nordic Minimal**), spring-animated `bouncyClickable` controls, 3D cylindrical scrolling date/time/duration wheels (`RelaxWheelPicker`), and sleek `RelaxSelectionSheet` menus.

## Building an Installable APK via GitHub Actions (Manual Workflow)

1. Open the **Actions** tab in this GitHub repository.
2. Select **Build Android APK** ([`.github/workflows/build-apk.yml`](.github/workflows/build-apk.yml)).
3. Click **Run workflow**, choose `release` (signed & ready to install) or `debug`, and optionally toggle **Publish as a GitHub Release**.
4. Download **`Relax-Android-release`** (`Relax-release.apk`) from the workflow run's **Artifacts** section and install it on any Android 8.0+ (API 26+) device.

## Local Build

```bash
./gradlew :app:assembleRelease
```

The signed installable APK is written to `app/build/outputs/apk/release/app-release.apk`.

## Disclaimer & Trademarks

**Relax** is an independent, community-built Android application inspired by the design philosophy and travel-planning experience of the **Rhyme** travel and itinerary planner application developed by **Logos Studio Inc.** (Logo Studios).

This project is **not** affiliated with, associated with, authorized by, endorsed by, sponsored by, or in any way officially connected with **Rhyme**, **Logos Studio Inc.** (Logo Studios), or any of their respective subsidiaries or affiliates. All product names, logos, brands, trademarks, and registered trademarks mentioned in this repository are the property of their respective owners and are used strictly for identification and attribution of inspiration, without implying any endorsement or partnership.
