# FiveGTile

English | [简体中文](README_zh.md)

A minimal, root-powered Android Quick Settings Tile app (`com.snowball.fivegtile`) that lets you toggle **5G (NR)** on and off directly from the notification shade / control center without digging into system settings.

Built with zero UI frameworks, zero background daemons, and R8 shrinking — producing a ~60 KB release APK.

## Features

- **Ultra-minimal footprint**: Pure Android framework `TileService` with a single 24dp vector icon (`ic_5g.xml`). No `Activity`, no launcher icon, no AndroidX/Material/Compose, no coroutines, and no local database.
- **Zero background residency**: Uses `TOGGLEABLE_TILE=true` without `ACTIVE_TILE`, so SystemUI binds the service on demand when you pull down Quick Settings.
- **Preserves carrier/band bits**: Reads the current allowed network types mask and flips only bit 19 (`NR`, `1 shl 19`) via XOR, leaving all lower technology bits untouched.
- **Dual-SIM data awareness**: Automatically targets the active default data SIM slot via `SubscriptionManager.getDefaultDataSubscriptionId()` and `SubscriptionManager.getSlotIndex(subId)` (falls back to slot `0`).
- **Flexible output parser**: Supports `|`-separated enum names (e.g., `LTE|LTE_CA|NR`), 20-bit binary strings, and decimal integer masks from `cmd phone`.
- **Safe fallbacks & debounce**: Prevents overlapping switches during modem updates, refreshes from baseband after `1500 ms`, and displays `No Root` or `SIM<n> · Error` with `STATE_UNAVAILABLE` when root or baseband queries fail.

## How It Works

1. Determines the target SIM slot index from the default data subscription (`SIM1` = slot `0`, `SIM2` = slot `1`).
2. Queries the current allowed network types via [`libsu`](https://github.com/topjohnwu/libsu):
   ```sh
   cmd phone get-allowed-network-types-for-users -s <slot>
   ```
3. Parses the returned mask and toggles bit 19 (`NR`).
4. Writes the updated 20-bit binary mask back to the telephony service:
   ```sh
   cmd phone set-allowed-network-types-for-users -s <slot> <20-bit-binary>
   ```
5. Updates the Quick Settings tile (`STATE_ACTIVE` / `STATE_INACTIVE`, subtitle `SIM<n> · 5G` / `SIM<n> · 4G`) and performs a baseband readback after `1500 ms`.

## Requirements

- **Android 13+** (`minSdk = 33`, `targetSdk = 36`)
- **Root access** (Magisk, KernelSU, or APatch)
- Device firmware supporting AOSP `cmd phone get-allowed-network-types-for-users` / `set-allowed-network-types-for-users`

> Verified on Redmi Note 12T Pro running ColorOS 17 (Android 17 / SDK 37) with KernelSU.

## Installation & Setup

1. Install the APK (built from source or installed via ADB):
   ```sh
   adb install -r app/build/outputs/apk/release/app-release.apk
   ```
2. **Grant Root access**:
   - **KernelSU / APatch**: Because this app has no launcher `Activity`, open your root manager's Superuser list, locate `com.snowball.fivegtile` (`5G Switch`), and grant root permission manually.
   - **Magisk**: Grant root on the prompt when first adding or tapping the tile.
3. **Add the Quick Settings tile**:
   - Pull down Quick Settings / Control Center, tap **Edit**, and drag the **5G** tile into your active tiles.
4. **Prevent background freezing (important on custom ROMs)**:
   - Make sure system battery management or third-party freezer/tombstone tools do not fully freeze `com.snowball.fivegtile`, otherwise SystemUI may fail to bind `TileService`.

## Build from Source

### Prerequisites

- JDK 17+
- Android SDK (Platform API 36 / Build-Tools 36.0.0)
- Gradle wrapper (`./gradlew` included)

### Signing (Optional for Release)

To generate a signed release APK:

1. Copy `keystore.properties.example` to `keystore.properties`.
2. Fill in your keystore path, alias, and passwords (`keystore.properties` and `*.jks` are ignored by Git).

If `keystore.properties` is omitted, `./gradlew assembleRelease` builds an unsigned release APK.

### Commands

```sh
# Build Debug APK
./gradlew assembleDebug

# Build Release APK (R8 minified & resource-shrunk)
./gradlew assembleRelease
```

The release APK is written to `app/build/outputs/apk/release/`.

## Architecture & Project Structure

```text
FiveGTile/
├── app/
│   ├── src/main/
│   │   ├── AndroidManifest.xml                  # Service-only manifest (no Activity)
│   │   ├── java/com/snowball/fivegtile/
│   │   │   └── FiveGTileService.kt              # Complete TileService + bitmask logic
│   │   └── res/drawable/
│   │       └── ic_5g.xml                        # Single 24dp vector icon
│   ├── build.gradle.kts                         # Single dependency: libsu:core:6.0.0
│   └── proguard-rules.pro                       # R8 keep rules for TileService & libsu
├── build.gradle.kts
├── gradle.properties
├── settings.gradle.kts                          # Includes JitPack for libsu
├── keystore.properties.example
├── LICENSE
├── README.md
└── README_zh.md
```

## License

This project is licensed under the [MIT License](LICENSE).
