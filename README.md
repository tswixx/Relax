# Rhyme (Roamy) — Android Edition (Kotlin & Jetpack Compose)

A native Android rewrite of **Rhyme** built in **Kotlin** and **Jetpack Compose**, faithfully matching the original app's UI, typography, color system, vector icons, 3D onboarding illustrations, interactive street maps, GeoJSON 3D globe, and AI trip planning workflows.

## Highlights & Modules

- **Simple Local Login & Portable JSON Backup (`SimpleLoginScreen.kt`, `PassportProfileScreen.kt`)**: Zero cloud sign-in, OAuth, or external accounts needed — enter a local name & `@handle` or restore directly on the login screen from a portable `.json` backup file (exportable/importable via file picker, share sheet, or clipboard).
- **Onboarding & Passport Keepsake (`OnboardingScreen.kt`)**: Warm `#FCF8F5` launch backdrop with subtle map texture, floating 3D icons (`flow3d_*`), guide video preview, vibe quiz, and signed Travel Pass stamp card (`Caveat` & `Signature` fonts).
- **Trips Hub & 6-Step Create Trip Wizard (`TripsScreen.kt`, `CreateTripWizard.kt`)**:
  - Destination search, Flexible Day Wheel vs. Specific Dates Calendar, Vibe/Interests grid, Hotel & Lodging picker, Multi-spot selector, Trip Notes, and **Live AI Trip Planning Progress** screen.
- **Interactive Trip Itinerary & Route Map (`TripDetailScreen.kt`, `RhymeMapView.kt`)**:
  - OpenStreetMap (`OSMDroid`) route map with color-coded Day polylines, numbered stop pins, and `Day N • X.X km` badges.
  - `Overview`, `Unplanned`, and `Day 1..N` timeline tabs with walking/transit/driving connectors, multi-select **Reorder / Move / Delete / Undo** mode, **Invite Friends** boarding-pass share ticket, and **Ask Rhyme AI Trip Assistant**.
- **Spots Map, Lists, Folders & AI Auto-Sort (`SpotsScreen.kt`, `SpotDetailSheet.kt`)**:
  - Floating map callout cards, collapsible folders, city & category filter pills, personal handwritten notes, native map directions, and **AI Auto-Sort** for unsorted spots.
- **Universal Add & Import Engine (`AddImportSheet.kt`, `SmartLocationParser.kt`)**:
  - Import via **Link** (TikTok, Instagram, Web), **Notes** (bulleted text to spots or multi-day itinerary), **Screenshots** (Android Photo Picker), **Google Maps List**, or **Manual Entry** — plus Android system **Share Sheet (`ACTION_SEND`)** integration.
- **Explore Travel Reels (`ExploreScreen.kt`)**:
  - Full-screen vertical Reels pager with Country & Category filters, Popular Searches, Like/Bookmark actions, and `"Show N Spots"` extraction sheet with confetti celebration.
- **3D Travel Globe, Passport Stamps & Flight Tracker (`PassportProfileScreen.kt`, `InteractiveGlobeCanvas.kt`)**:
  - Interactive 3D Orthographic Globe rendered from `world_countries.geojson`, UV Blacklight stamp mode, live Flight Tracker powered by `airports.json` (3,274 airports) & `airlines.json` (130 airlines), AI Memory manager, and interactive 3D-tilt Rhyme Pro Pass card.

## Building an Installable APK via GitHub Actions (Manual Workflow)

1. Push this branch to GitHub.
2. Open the **Actions** tab in your GitHub repository.
3. Select **Build Android APK** ([`.github/workflows/build-apk.yml`](.github/workflows/build-apk.yml)).
4. Click **Run workflow**, choose `release` (signed & ready to install) or `debug`, and optionally toggle **Publish as a GitHub Release**.
5. Once complete, download **`Rhyme-Android-release.apk`** from the workflow run's **Artifacts** section and install it directly on any Android 8.0+ (API 26+) device.

## Local Build

```bash
./gradlew :app:assembleRelease
```

The signed installable APK is written to `app/build/outputs/apk/release/app-release.apk`.
