# android — GameSpace Lite (FPS Melayang & Kualitas Tekstur)

Aplikasi Android native (Kotlin, view-based): minSdk 31 (Android 12), targetSdk 37 (Android 18), compileSdk 37.

## Struktur

- `app/src/main/java/com/zallxdpe/fpsfloat/`
  - `MainActivity.kt` — UI: status akses, kartu FPS melayang, kartu kualitas tekstur, kartu Launch Game, kartu Tentang.
  - `FpsOverlayService.kt` — foreground service + overlay `TYPE_APPLICATION_OVERLAY` (seret, ketuk ganti gaya).
  - `FpsMeter.kt` — pengukur FPS (Choreographer VSYNC + sysfs `measured_fps`).
  - `TextureController.kt` — penulis `Settings.Global` ANGLE lewat root/Shizuku, plus generator perintah ADB.
  - `Shell.kt` — eksekusi shell (root `su` / Shizuku), `ShizukuBridge.kt` — jembatan Shizuku API 13.1.5.
  - `Prefs.kt` — setelan + daftar game; `GamesAdapter.kt`, `AppPickerAdapter.kt`, `AppEntry.kt` — daftar game & picker aplikasi.
- `app/src/main/res/` — layout Material 3, ikon vektor, warna/tema dark Swiss-minimal.
- `.github/workflows/android.yml` (root repo) — build APK + release `apk-latest`.

## Build lokal

```bash
cd android
gradle assembleRelease     # butuh JDK 17 + Android SDK platform 37
```

APK: `app/build/outputs/apk/release/app-release.apk` (ditandatangani debug keystore supaya langsung bisa diinstal).

## Izin

- `SYSTEM_ALERT_WINDOW` — overlay FPS.
- `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_SPECIAL_USE` — service overlay.
- `POST_NOTIFICATIONS` — notifikasi service (Android 13+).
- `QUERY_ALL_PACKAGES` — daftar aplikasi terpasang & logo game.
- `moe.shizuku.manager.permission.API_V23` — izin Shizuku (shell tanpa root).
- Root (`su`), Shizuku, atau ADB — untuk menulis `Settings.Global` ANGLE (kualitas tekstur).
