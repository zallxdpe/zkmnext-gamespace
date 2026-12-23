# android — FPS Float & Texture Quality

App Android native (Kotlin, view-based, minSdk 26, targetSdk 34).

## Struktur

- `app/src/main/java/com/zallxdpe/fpsfloat/`
  - `MainActivity.kt` — UI: kartu FPS melayang + kartu kualitas tekstur.
  - `FpsOverlayService.kt` — foreground service + overlay `TYPE_APPLICATION_OVERLAY` (seret, ketuk ganti gaya).
  - `FpsMeter.kt` — pangukur FPS (Choreographer VSYNC + sysfs `measured_fps`).
  - `TextureController.kt` — panulis `Settings.Global` ANGLE lewat root `su`, plus generator perintah ADB.
  - `Shell.kt`, `Prefs.kt`.
- `.github/workflows/android.yml` (root repo) — build APK + release `apk-latest`.

## Build lokal

```bash
cd android
gradle assembleRelease     # butuh JDK 17 + Android SDK platform 34
```

APK: `app/build/outputs/apk/release/app-release.apk` (ditandatangani debug keystore supaya langsung bisa diinstal).

## Izin

- `SYSTEM_ALERT_WINDOW` — overlay FPS.
- `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_SPECIAL_USE` — service overlay.
- `POST_NOTIFICATIONS` — notifikasi service (Android 13+).
- Root (`su`) utawa ADB — kanggo nulis `Settings.Global` ANGLE (kualitas tekstur).
