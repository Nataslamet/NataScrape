# NataScrape v1.8.0

Animasi premium + fitur riwayat/hemat kuota, atas permintaan
Nata (20 Desember 2026): dia mau ukuran APK 5 MB+++ dan tanya
animasi bisa atau tidak. Jawaban jujurnya: animasi native
**tidak** membuat APK jadi 5 MB, dan aplikasi ini sengaja tidak
digelembungkan dengan file sampah. Ukuran v1.8.0 tetap
**±169 KB** — animasinya terasa, ukurannya tetap kecil.

## Yang baru

- **Animasi di mana-mana** (native Android, tanpa library):
  transisi antar tab fade/slide searah perpindahan, kartu hasil
  muncul membal, semua tombol membal saat ditekan, progres
  unduhan bergerak halus (tidak loncat-loncat), kartu 21 platform
  masuk bergantian (stagger), **checkmark sukses digambar**
  setelah unduhan selesai, **shimmer** berjalan selama analisis,
  dan dialog (profil, jadwal, layar penuh, hemat kuota) muncul
  membal. Durasi pendek dan mengikuti tema terang/gelap.
- **Riwayat Download bisa dicari**: kolom cari judul/platform,
  filter **Semua/Video/Foto/Audio/File**, tombol **Urutkan**
  (Terbaru/Terlama/Judul A-Z/Platform), dan baris riwayat masuk
  beranimasi.
- **Thumbnail riwayat**: tiap file hasil unduhan menampilkan
  thumbnail 64dp dari file-nya sendiri; ketuk baris untuk
  membuka file seperti sebelumnya. Ukuran file juga tampil.
- **Statistik unduhan** di Riwayat dan Pengaturan → Unduhan:
  total file, total ukuran, platform tersering. Ukuran dicatat
  dari MediaStore saat unduhan selesai; riwayat lama yang
  ukurannya belum tercatat disebut apa adanya.
- **Hemat kuota**: saklar di Pengaturan → Unduhan (default
  nyala). Sebelum mengunduh file di atas **50 MB** yang
  ukurannya diketahui saat memakai **data seluler** (bukan
  Wi-Fi), aplikasi meminta konfirmasi "Tetap unduh / Batal".
  Berlaku untuk unduhan tunggal dan unduh semua foto.

## Catatan jujur

- **Ukuran tidak jadi 5 MB** dan memang tidak dipaksakan:
  mencapai 5 MB+++ butuh mesin besar (mis. yt-dlp seperti
  NataDL ±54 MB atau editor video), bukan animasi. Versi ini
  memilih animasi + fitur berguna, ukuran apa adanya ±169 KB.
- Hemat kuota hanya memperingatkan bila ukuran file diketahui
  dari hasil analisis dan jaringan terdeteksi seluler; antrean
  banyak link, unduh profil, dan jadwal malam tidak
  diperingatkan.
- Thumbnail riwayat bergantung file hasil unduhan masih ada;
  file yang sudah dihapus/dipindah menampilkan kotak kosong.
- Platform/rantai cadangan tidak berubah dari v1.7.1. Data yang
  terkirim saat cadangan pihak ketiga dipakai tetap
  **link + alamat IP HP** ke server layanan yang kepakai.
  Tanpa izin `REQUEST_INSTALL_PACKAGES` (tetap dicabut sejak
  v1.6.3); update lewat folder Download seperti v1.7.1.
- **Belum terbukti di HP**: animasi dan fitur baru ini baru
  lulus build dari komputer riset, belum dicoba di Galaxy A56.
  Tesnya: pindah-pindah tab, analisis link (shimmer + kartu
  membal), unduh sampai selesai (checkmark), cari/filter/urut
  riwayat, lihat statistik + thumbnail, dan unduh file besar
  di data seluler (peringatan hemat kuota).

## File

- `NataScrape-v1.8.0.apk` — universal (semua arsitektur CPU),
  Android 8 ke atas, ±169 KB, ditandatangani keystore yang sama
  dengan versi sebelumnya jadi bisa langsung menimpa instalasi
  lama tanpa uninstall.
