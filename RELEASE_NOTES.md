# NataScrape v1.8.2

Perbaikan bug fatal tema/animasi dari video tes Nata (20 Desember
2026 13:58 WIB, v1.8.1 di Galaxy A56): tombol tema Beranda macet
(sekali ke Terang tidak bisa balik Gelap), radio tema Pengaturan
tampil dua-duanya terpilih dan Gelap tidak menerapkan, ghosting/
overlap saat pindah tab dan tema, tombol header Beranda jadi pil
raksasa kosong dengan ikon menyatu, dan statistik menampilkan
"6 file total 0 B".

## Sebabnya

- Crossfade antar tab membiarkan halaman lama tetap terlihat di
  atas halaman baru selama animasi: teks tumpang tindih dan
  sentuhan ketelan halaman tak terlihat, termasuk tombol tema.
- Fade alpha seluruh layar sebelum recreate tema meninggalkan
  ghost dan state transisi yang macet.
- State checked radio lama dipulihkan Android setelah recreate,
  sehingga dua radio tema tampil terpilih sekaligus.
- Tombol header memakai minWidth bawaan Button yang besar,
  sehingga jadi pil raksasa kosong.
- Statistik menghitung naik dari 0 dan riwayat lama memang belum
  mencatat ukuran file, sehingga tampil "total 0 B".

## Yang diperbaiki

- **Transisi tab bersih**: halaman lama langsung hilang, hanya
  halaman masuk yang beranimasi singkat. Tidak ada lagi dua
  halaman terlihat bersamaan dan tidak ada lapisan tak terlihat
  yang menelan sentuhan.
- **Ganti tema bersih**: pilihan tema disimpan dengan commit,
  lalu recreate langsung tanpa fade decor. Tombol bulan/matahari
  di Beranda bisa bolak-balik Terang/Gelap berkali-kali; tab dan
  link yang sedang diketik dipertahankan setelah ganti tema.
- **Radio tema tepat satu**: radio tidak lagi menyimpan state,
  pilihan dibersihkan lalu ditandai sekali sesuai tema tersimpan,
  sinkron dengan tombol tema Beranda.
- **Header rapi**: tombol roda gigi kiri, tema + riwayat kanan,
  masing-masing ikon outline tetap 44dp, tidak lagi pil raksasa.
- **Statistik jujur**: tampilan pertama langsung nilai akhir;
  riwayat lama yang ukurannya belum tercatat tampil sebagai
  "ukuran belum tercatat (riwayat lama)", bukan "total 0 B".

## Catatan jujur

- Platform/rantai cadangan tidak berubah dari v1.8.1. Data yang
  terkirim saat cadangan pihak ketiga dipakai tetap
  **link + alamat IP HP** ke server layanan yang kepakai.
  Tanpa izin `REQUEST_INSTALL_PACKAGES` (tetap dicabut sejak
  v1.6.3); update lewat folder Download seperti v1.7.1.
- **Belum terbukti di HP**: perbaikan ini baru lulus build dari
  komputer riset, belum dicoba di Galaxy A56. Tesnya: ketuk
  tombol tema Beranda bolak-balik beberapa kali, cek radio tema
  di Pengaturan tepat satu terpilih, pindah-pindah tab tanpa
  ghosting, dan lihat statistik riwayat.

## File

- `NataScrape-v1.8.2.apk` — universal (semua arsitektur CPU),
  Android 8 ke atas, ±174 KB, ditandatangani keystore yang sama
  dengan versi sebelumnya jadi bisa langsung menimpa instalasi
  lama tanpa uninstall.
