# NataScrape v1.6.0

UI overhaul gaya Mori + YTDLnis, atas permintaan Nata. Gayanya
ditiru, aset/kode mereka tidak disalin. Tetap Java native tanpa
library, ikon platform inisial generik (bukan logo resmi).

## Yang baru

- **Navigasi bawah** Beranda / Riwayat / Pengaturan ala YTDLnis.
- **Beranda ala Mori**: header roda gigi + riwayat, judul + subjudul
  "Simpan apa saja, dari mana saja.", kolom "Tautan media" dengan
  tombol hapus, tombol Tempel + Analisis besar, lalu **grid kartu
  21 platform** 2 kolom (ketuk kartu = petunjuk tempel link).
  Kartu hasil tetap lengkap: thumbnail, pilihan kualitas, preview,
  Download, unduh semua foto, bagikan, kompres 720p/480p, salin log.
- **Riwayat** pindah ke tab sendiri: Riwayat Link + Riwayat
  Download, ketuk link langsung analisis ulang di Beranda.
- **Pengaturan berkategori ala Mori**: Umum (saklar server pihak
  ketiga), Unduhan (folder simpan), Tentang & Bantuan (kredit
  pembuat, link GitHub, cek update, versi).
- Semua fungsi lama tetap: antrean banyak link, share intent dari
  TikTok/aplikasi lain (langsung ke Beranda + analisis otomatis),
  preview, kompres, audio saja, nama file
  `username_judul_NataScrape`, cek update, folder simpan, riwayat.

## Catatan jujur

- Platform/rantai cadangan tidak berubah dari v1.5.0. Data yang
  terkirim saat cadangan dipakai tetap **link + alamat IP HP** ke
  server layanan yang kepakai; saklarnya sekarang di Pengaturan
  -> Umum.
- **Belum terbukti di HP**: UI baru baru lulus build dari komputer
  riset, belum dicoba di Galaxy A56.

## File

- `NataScrape-v1.6.0.apk` — universal (semua arsitektur CPU),
  Android 8 ke atas, ±129 KB, ditandatangani keystore yang sama
  dengan versi sebelumnya jadi bisa langsung menimpa instalasi
  lama tanpa uninstall.
