# NataScrape v1.1.2

Perbaikan header Cobalt publik. Di v1.1.1, jalur cadangan Instagram
gagal di HP dengan error `error.api.header.accept` (HTTP 400).

## Yang diperbaiki

- **Header `Accept` untuk Cobalt sekarang persis
  `application/json`.** Sebelumnya aplikasi mengirim Accept gabungan
  (`application/json, text/plain, */*`) seperti request API lain, dan
  Cobalt menolaknya mentah-mentah. `Content-Type` tetap
  `application/json`.
- Diverifikasi ulang dari komputer riset dengan header persis
  aplikasi: dua reel Instagram contoh (`DhDZ4JSzXCV` dan
  `Dd1GJ6QybLi`, yang kedua adalah yang gagal di HP) sama-sama
  membalas status `redirect` dengan URL media yang range-nya 206
  `video/mp4`, dan contoh TikTok membalas `tunnel` range 206 —
  tidak regresi. Dengan header lama, ketiganya HTTP 400
  `error.api.header.accept`, persis seperti log di HP.

## Catatan jujur

- Perbaikan ini terbukti dari komputer riset, **belum terbukti di
  HP** sampai reel yang sama dicoba lagi di Galaxy A56. Kalau masih
  gagal, tekan Salin log dan laporkan.
- Instance Cobalt publik (`co.otomir23.me`) dijalankan komunitas,
  bukan NataScrape; ketersediaannya tidak dijamin. Saat cadangan
  dipakai, link + alamat IP HP terkirim ke server layanan itu;
  saklar di layar utama bisa mematikannya.
- Platform dan rantai cadangan lain tidak berubah dari v1.1.1.

## File

- `NataScrape-v1.1.2.apk` — universal (semua arsitektur CPU),
  Android 8 ke atas, ditandatangani keystore yang sama dengan
  versi sebelumnya jadi bisa langsung menimpa instalasi lama
  tanpa uninstall.
