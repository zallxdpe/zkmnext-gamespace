# FPS Float & Texture Quality — APK mandhiri

Folder [`android/`](android/) ngisi app Android mandhiri (Kotlin) sing ngemot rong fitur saka ZKMNEXT GameSpace:

1. **FPS Melayang (Floating FPS)** — overlay FPS tanpa root.
2. **Kualitas Tekstur (BETA)** — override fitur ANGLE per-game lewat `Settings.Global` Android.

APK dibuild otomatis karo GitHub Actions (`.github/workflows/android.yml`) lan diterbitake ing release
[`apk-latest`](../../releases/tag/apk-latest).

## Pandhuan cepet

1. Download `app-release.apk` (universal — ora ana kode native, mlaku ing **armeabi-v7a**, **arm64-v8a**, x86/x86_64) saka release `apk-latest`.
2. Instal (aktifake **Instal aplikasi ora dikenal**).
3. **FPS melayang**: bukak app → idupake switch → wenehi izin **Tampil ing ndhuwur app liya** (overlay).
   Gelembung FPS langsung katon; ketuk kanggo ganti ringkas/lengkap, seret kanggo mindhah.
4. **Kualitas tekstur** (butuh **root** utawa **ADB**):
   - Pilih game → pilih level (Ringan/Retro/Blocky/Ekstrem) → **Terapkan** (root) utawa **Salin perintah ADB**
     banjur jalanake saka PC (`adb shell settings put global ...`).
   - Game bakal di-force-stop; bukak maneh kanggo ndeleng asile.
   - **Wangsulake asli** mbalekake setelan ANGLE kaya sadurunge.

## Catetan teknis

- FPS diukur saka VSYNC layar (`Choreographer`, 500 ms) utawa `measured_fps` sysfs yen kebaca — dudu FPS internal game.
- Override ANGLE: `angle_gl_driver_selection_pkgs`, `angle_gl_driver_selection_values`, `angle_egl_features`
  (fitur: `forceNearestFiltering`, `forceNearestMipFiltering`, `forceNearest*`, `forceTextureLodOffset1`).
- Mung ampuh kanggo game sing mlaku liwat ANGLE (OpenGL ES → ANGLE), umume Android 12+.
- Kode app iki asli (MIT), ora njupuk kode/APK ZKMNEXT sing proprietary.
