# NataScrape v1.8.6

Preview kartu sekarang mengikuti pilihan. Bug dari video tes
Nata (25 Desember 2026, story IG via FastDL): memilih radio
"Thumbnail" tidak mengganti gambar preview di kartu hasil —
tetap foto pertama, baru benar setelah ketuk manual layar
penuh.

## Yang diperbaiki

- Opsi **Thumbnail** FastDL/InDown memakai gambarnya sendiri
  sebagai preview (dulu dikecualikan parser, jadi preview
  jatuh ke foto pertama).
- Opsi **Video** story memakai cover Thumbnail sebelumnya;
  opsi **Foto** memakai gambarnya sendiri di hasil campuran
  dan thumbnail sejajar di carousel murni. Penomoran Foto
  tidak lagi melompat karena Thumbnail ikut terhitung.
- Ganti pilihan cepat aman: gambar lama diredupkan saat
  memuat, hasil unduhan basi dibuang, URL sama tidak
  diunduh berkali-kali, dan preview dibatasi 4 MB
  `image/*` supaya tidak boros kuota/memori.
- Opsi "Audio saja" mewarisi thumbnail video sumbernya.

## Catatan jujur

- Diaudit menyeluruh jalur hasil/preview (Foto, Thumbnail,
  Video, Audio, komposit, HLS) + review terpisah; temuan
  reviewer yang menyentuh perbaikan ini sudah diperbaiki.
  Tetap tidak bisa menjamin nol bug mutlak sebelum dites
  di Galaxy A56.
- Platform/rantai cadangan tidak berubah. Data yang
  terkirim saat cadangan pihak ketiga dipakai tetap
  **link + alamat IP HP** ke server layanan yang kepakai.
  Tanpa izin `REQUEST_INSTALL_PACKAGES`; update lewat
  folder Download seperti sebelumnya.

## File

- `NataScrape-v1.8.6.apk` — universal (semua arsitektur CPU),
  Android 8 ke atas, 185.877 byte (±182 KB), ditandatangani
  keystore yang sama jadi bisa langsung menimpa instalasi
  lama tanpa uninstall.
