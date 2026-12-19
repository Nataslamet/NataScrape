# NataScrape v1.6.3

Kurangi peringatan Play Protect, update di dalam aplikasi tetap
jalan. Di v1.6.2 Galaxy A56 Nata kena Play Protect "Aplikasi
berbahaya diblokir" (screenshot 19 Desember 2026 11:30 WIB),
diduga karena izin baru `REQUEST_INSTALL_PACKAGES`. Nata minta
peringatan itu difix tapi update tetap di dalam APK.

## Yang berubah

- **Izin `REQUEST_INSTALL_PACKAGES` dicabut dari manifest.**
  Aplikasi tidak lagi mendeklarasikan izin sensitif install
  paket, dan kode tidak lagi bergantung
  `canRequestPackageInstalls`.
- **Update tetap di dalam aplikasi**: tombol **Unduh update**
  mengunduh APK rilis GitHub di dalam aplikasi (progres + batal,
  cache internal), memverifikasi ukuran/magic ZIP/package name/
  versi, lalu membuka installer sistem lewat `ACTION_VIEW`
  `application/vnd.android.package-archive` + content URI.
  Bila NataScrape belum diizinkan "install aplikasi tidak
  dikenal", alur sistem installer yang menuntun ke pengaturan;
  kembali ke aplikasi, installer dicoba lagi otomatis.
- Bila intent installer ditolak
  (`ActivityNotFoundException`/`SecurityException`), aplikasi
  menampilkan sebab jujur, membuka pengaturan izin install
  NataScrape, dan menyediakan tombol cadangan **Unduh lewat
  browser**.

## Catatan jujur

- Menghilangkan izin sensitif itu **diharapkan** menurunkan
  peringatan Play Protect ke level scan biasa, tapi **tidak
  bisa dijamin** dari komputer riset — hanya tes install di
  Galaxy A56 yang membuktikan. Satu-satunya cara menghilangkan
  peringatan total adalah mendistribusikan lewat Play Store.
- Platform/rantai cadangan/UI tidak berubah dari v1.6.2. Data
  yang terkirim saat cadangan pihak ketiga dipakai tetap
  **link + alamat IP HP** ke server layanan yang kepakai.
- **Belum terbukti di HP**: baru lulus build + verifikasi
  manifest (aapt2 badging tidak lagi memuat
  `REQUEST_INSTALL_PACKAGES`) dari komputer riset. Tesnya:
  install v1.6.3 (perhatikan level peringatan Play Protect),
  lalu Pengaturan -> Tentang -> Cek update.

## File

- `NataScrape-v1.6.3.apk` — universal (semua arsitektur CPU),
  Android 8 ke atas, ±137 KB, ditandatangani keystore yang sama
  dengan versi sebelumnya jadi bisa langsung menimpa instalasi
  lama tanpa uninstall.
