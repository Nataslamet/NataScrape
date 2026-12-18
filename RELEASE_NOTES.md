# NataScrape v1.3.0

Lima fitur sekaligus, atas permintaan Nata ("Gas aja semuanya").

## Yang baru

- **Antrean banyak link**: tempel beberapa link sekaligus (satu per
  baris/spasi), tekan Analisis, semuanya dianalisis + diunduh
  berurutan dengan kualitas tertinggi yang tersedia per link
  (carousel foto diunduh semua). Progres per link + keseluruhan,
  satu link gagal tidak menghentikan sisanya, bisa dibatalkan,
  ringkasan akhir ditampilkan, riwayat link + download tercatat.
- **Cek update di aplikasi**: tombol Cek update + cek otomatis
  paling sering sekali sehari saat aplikasi dibuka (diam saja bila
  gagal jaringan). Membandingkan versi terpasang dengan rilis
  terbaru GitHub Nataslamet/NataScrape (API publik, cadangan
  redirect releases/latest bila API membatasi); bila ada versi
  baru muncul tombol Unduh update.
- **Tombol Bagikan hasil**: setelah unduhan selesai (tunggal,
  unduh semua, maupun antrean) hasil bisa langsung dibagikan ke
  aplikasi lain, banyak file sekaligus bila hasilnya banyak.
- **Pilihan folder simpan**: nama subfolder di Movies/Music/Pictures
  bisa diganti di pengaturan (default tetap `NataScrape`, nama
  divalidasi aman, kosong = kembali ke default).
- **Audio saja IG/FB/X**: hasil video Instagram/Facebook/X punya
  pilihan "Audio saja (M4A, diekstrak dari video di HP)". Trek
  audio diekstrak tanpa transcode; hanya bisa bila codec-nya AAC
  dan videonya punya trek audio, selain itu error-nya jujur.

## Catatan jujur

- Nama file tetap `username_judul_NataScrape.ext`, kredit + tautan
  GitHub tetap, saklar cadangan pihak ketiga tetap. Data yang
  terkirim saat cadangan dipakai tetap **link + alamat IP HP** ke
  server layanan yang kepakai.
- Antrean selalu mengambil kualitas tertinggi yang tersedia; buat
  memilih format tertentu, analisis satu link seperti biasa.
- **Belum terbukti di HP** sampai kelima fitur dicoba di Galaxy A56.

## File

- `NataScrape-v1.3.0.apk` — universal (semua arsitektur CPU),
  Android 8 ke atas, ditandatangani keystore yang sama dengan
  versi sebelumnya jadi bisa langsung menimpa instalasi lama
  tanpa uninstall.
