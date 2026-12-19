# NataScrape v1.7.1

Perbaiki update di dalam aplikasi yang buntu, dari laporan Nata
(19 Desember 2026 14:06 WIB, masih v1.6.4): update v1.7.0
terunduh, tombol Install update membuka daftar "install aplikasi
tidak dikenal", tapi **NataScrape tidak ada di daftar itu**
(yang ada Chrome, Mori, File Saya, dll), jadi update tidak bisa
selesai.

## Sebabnya

Sejak v1.6.3 aplikasi tidak lagi mendeklarasikan izin
`REQUEST_INSTALL_PACKAGES`, karena izin sensitif itu memicu
Play Protect "Aplikasi berbahaya diblokir" di Galaxy A56.
Tapi Android hanya menampilkan aplikasi yang mendeklarasikan
izin itu di daftar "install aplikasi tidak dikenal", dan hanya
aplikasi yang mendeklarasikan + diaktifkan pengguna yang boleh
meminta install. Jadi installer yang dibuka langsung dari
NataScrape memang buntu — bukan bug tombolnya.

## Yang diperbaiki

- **Sumber install digeser ke aplikasi Unduhan/File HP.**
  Tombol **Unduh update** tetap mengunduh APK rilis GitHub di
  dalam aplikasi (progres + batal) dan memverifikasinya
  (ukuran, magic ZIP, package name, versi), lalu menyalinnya
  ke folder **Download** publik dan membuka daftar
  Unduhan/File HP. Ketuk `NataScrape-vX.Y.Z.apk` di sana untuk
  install; bila diminta izin "install aplikasi tidak dikenal",
  aktifkan untuk aplikasi Unduhan/File itu (di Galaxy: File
  Saya) sekali, kembali, ketuk file-nya lagi.
- Tombol sesudah terunduh jadi **Buka folder Download** (bukan
  "Install update" yang buntu), dan teks petunjuk di aplikasi
  menyebut nama file persisnya.
- **Izin `REQUEST_INSTALL_PACKAGES` tetap tidak dikembalikan**,
  jadi peringatan Play Protect tidak naik lagi ke "berbahaya
  diblokir" gara-gara izin itu. Trade-off jujurnya: install
  update sekarang butuh satu ketukan ekstra di daftar Unduhan,
  dan izin install diberikan ke aplikasi File/Unduhan, bukan
  ke NataScrape. Satu-satunya jalur install langsung dari
  dalam NataScrape adalah mengembalikan izin itu, dengan
  risiko peringatan Play Protect galak lagi — jalur itu
  sengaja tidak diambil.
- Cadangan **Unduh lewat browser** tetap ada.

## Catatan jujur

- **Install v1.7.1 ini manual sekali**: versi lama (≤v1.7.0)
  masih memakai jalur installer langsung yang buntu, jadi
  pasang v1.7.1 dari file APK ini (ketuk di File
  Saya/browser). Update **berikutnya** baru jalan lewat jalur
  folder Download di atas.
- Play Protect tetap bisa meminta scan manual saat install.
  Itu kebijakan Google untuk APK di luar Play Store dan tidak
  bisa dihilangkan dari sisi aplikasi.
- Platform/rantai cadangan/UI lain tidak berubah dari v1.7.0.
  Data yang terkirim saat cadangan pihak ketiga dipakai tetap
  **link + alamat IP HP** ke server layanan yang kepakai.
- **Belum terbukti di HP**: jalur folder Download baru lulus
  build dari komputer riset, belum dicoba di Galaxy A56.
  Tesnya: setelah v1.7.1 terpasang, tunggu rilis berikutnya
  lalu Pengaturan → Tentang → Cek update → Unduh update →
  ketuk file APK-nya di daftar Unduhan.

## File

- `NataScrape-v1.7.1.apk` — universal (semua arsitektur CPU),
  Android 8 ke atas, ±161 KB, ditandatangani keystore yang sama
  dengan versi sebelumnya jadi bisa langsung menimpa instalasi
  lama tanpa uninstall.
