# NataScrape v1.6.4

Preview layar penuh, atas permintaan Nata setelah mencoba
preview TikTok di v1.6.3 (19 Desember 2026): preview di kartu
terasa kecil, jadi sekarang bisa digedein sampai memenuhi layar
dan foto bisa dizoom.

## Yang baru

- **Preview video di kartu lebih besar**: tinggi pemutar
  mengikuti rasio video (video portrait jadi tinggi, landscape
  jadi pendek), dibatasi 200-520dp supaya tetap wajar di kartu.
- **Tombol Layar penuh** di samping tombol Preview: video
  memenuhi layar (immersive, layar tetap menyala) dengan
  kontrol **Putar/Jeda**, **seek** (geser posisi), penunjuk
  waktu, dan tombol **Tutup**. Orientasi mengikuti video —
  portrait tetap tegak, landscape otomatis miring — dan
  kembali normal setelah ditutup. Ketuk video untuk
  menampilkan/menyembunyikan kontrol.
- **Foto layar penuh + zoom**: foto pilihan dibuka memenuhi
  layar, bisa **cubit zoom** 1-5x, **ketuk dua kali** untuk
  perbesar/kembali, dan **geser** saat sedang zoom. Ada tombol
  Tutup dan petunjuk singkat di bawah.
- Header/cookie sesi analisis tetap dibawa ke preview video
  layar penuh (CDN TikTok menolak tanpa cookie). Preview
  berhenti bersih saat ditutup, ganti pilihan/hasil, pindah
  tab, atau aplikasi di-background.

## Catatan jujur

- Pilihan HLS/komposit foto+audio/audio saja tetap tidak bisa
  di-preview (tombol Layar penuh memberi pesan yang sama);
  unduhannya tetap bisa.
- Platform/rantai cadangan/UI lain tidak berubah dari v1.6.3.
  Data yang terkirim saat cadangan pihak ketiga dipakai tetap
  **link + alamat IP HP** ke server layanan yang kepakai.
- **Belum terbukti di HP**: baru lulus build dari komputer
  riset, belum dicoba di Galaxy A56. Tesnya: analisis link
  TikTok, pencet Preview (kartu membesar), lalu Layar penuh
  (kontrol + seek + tutup jalan), dan foto carousel dicubit
  zoom.

## File

- `NataScrape-v1.6.4.apk` — universal (semua arsitektur CPU),
  Android 8 ke atas, ±145 KB, ditandatangani keystore yang sama
  dengan versi sebelumnya jadi bisa langsung menimpa instalasi
  lama tanpa uninstall.
