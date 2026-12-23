# GameSpace Lite — FPS Melayang & Kualitas Tekstur

Folder [`android/`](android/) berisi aplikasi Android native (Kotlin) yang mengimplementasikan ulang dua fitur dari ZKMNEXT GameSpace:

1. **FPS Melayang (Floating FPS)** — overlay FPS tanpa root.
2. **Kualitas Tekstur (BETA)** — override fitur ANGLE per-game lewat `Settings.Global` Android.
3. **Launch Game** — daftar game tersimpan (logo otomatis dari perangkat), tinggal ketuk untuk membuka.

APK dibangun otomatis lewat GitHub Actions (`.github/workflows/android.yml`) dan dipublikasikan ke release
[`apk-latest`](../../releases/tag/apk-latest).

## Panduan cepat

1. Unduh `app-release.apk` dari release `apk-latest` (universal — tanpa kode native; jalan di **armeabi-v7a**, **arm64-v8a**, x86/x86_64).
2. Pasang (aktifkan **Instal aplikasi tidak dikenal**).
3. **FPS Melayang**: buka aplikasi → nyalakan sakelar → beri izin **Tampilkan di atas aplikasi lain** (overlay).
   Gelembung FPS langsung tampil; ketuk gelembung untuk ganti gaya Ringkas/Lengkap, seret untuk memindahkan, atur ukuran & opasitas dari kartu FPS.
4. **Kualitas Tekstur** (butuh **root**, **Shizuku**, atau **ADB**):
   - Pilih game → pilih level (Ringan/Retro/Blocky/Ekstrem) → **Terapkan**, atau **Salin perintah ADB** lalu jalankan dari PC.
   - Game akan dihentikan paksa (force-stop); buka lagi untuk melihat hasilnya.
   - **Pulihkan** mengembalikan setelan ANGLE seperti semula.
5. **Launch Game**: tekan **Tambah** → masukkan package name atau pilih dari aplikasi terpasang → **Simpan**.
   Ketuk game di daftar untuk langsung membuka; ikon tombol tempat sampah untuk menghapus.

## Kompatibilitas

- **minSdk 31 (Android 12)** sampai **targetSdk 37 (Android 18)**, compileSdk 37, JDK 17, AGP 9.5.3, Gradle 9.6.0.
- Edge-to-edge (Android 15+) ditangani lewat window insets; izin overlay & notifikasi dicek saat runtime.
- `QUERY_ALL_PACKAGES` dipakai untuk daftar aplikasi terpasang (picker & logo game).

## Akses istimewa (Requires Shizuku / Root)

Kualitas tekstur menulis `Settings.Global` sehingga butuh salah satu:

- **Root** (`su`) — langsung dari aplikasi.
- **Shizuku** (API 13.1.5, `moe.shizuku.manager.permission.API_V23`) — izin diminta dari aplikasi; jalankan Shizuku lewat Wireless Debugging/ADB, lalu setujui permintaan izin.
- **ADB** — salin perintah dari aplikasi, jalankan di PC.

## Catatan teknis

- FPS diukur dari VSYNC layar (`Choreographer`, 500 ms) atau `measured_fps` sysfs bila terbaca — bukan FPS internal game.
- Override ANGLE: `angle_gl_driver_selection_pkgs`, `angle_gl_driver_selection_values`, `angle_egl_features`
  (fitur: `forceNearestFiltering`, `forceNearestMipFiltering`, `forceNearest*`, `forceTextureLodOffset1`).
- Hanya ampuh untuk game yang berjalan lewat ANGLE (OpenGL ES → ANGLE), umumnya Android 12+.
- Kode aplikasi ini asli (MIT), tidak mengambil kode/APK proprietary ZKMNEXT. Kredit desain & fitur asal: ZKMNEXT GameSpace, TikTok [@lazpa_vibecoder](https://www.tiktok.com/@lazpa_vibecoder).
