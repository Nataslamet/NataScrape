# NataScrape v1.1.0

Jalur cadangan pihak ketiga kayak Mori, atas pilihan Nata (18 Desember
2026, setelah dijelaskan bahwa link-nya akan terlihat server pihak
ketiga), plus label pilihan TikTok yang lebih jelas.

## Yang baru

- **Cadangan TikTok via TikWM**: scraping langsung tetap dicoba dulu.
  Hanya kalau gagal, aplikasi mengirim link ke API publik TikWM
  (`www.tikwm.com/api`, tanpa API key/login) dan menampilkan hasilnya
  dengan label jelas "via server pihak ketiga (TikWM) — link dikirim
  ke server mereka", termasuk di log. Pilihan format apa adanya dari
  respons TikWM: HD dan standar yang **diklaim tanpa watermark oleh
  TikWM** (klaim layanan itu, bukan jaminan aplikasi ini), versi
  watermark, musik MP3, dan foto slide bila ada.
- **Saklar di layar utama** untuk mematikan cadangan pihak ketiga
  (default nyala sesuai pilihan Nata). Mati = murni scraping langsung
  seperti v1.0.x.
- **Label pilihan TikTok langsung diperbaiki**: sekarang menampilkan
  resolusi (mis. 720x1280), bitrate Mbps, codec (H.264/H.265), dan
  ukuran file, diurutkan kualitas tertinggi di atas — varian
  se-resolusi tidak lagi tampil duplikat membingungkan. Label mentah
  "downloadAddr" diganti "versi unduhan resmi TikTok (mungkin ada
  watermark)". Akar masalah label lama: field JSON-nya `Bitrate`,
  bukan `BitRate`, jadi bitrate tidak pernah terbaca.

## Catatan jujur

- Data yang terkirim saat cadangan dipakai: **link TikTok + alamat IP
  HP** ke server TikWM. Platform lain tidak pernah memakai pihak
  ketiga.
- **Instagram tidak punya jalur pihak ketiga** di versi ini: kandidat
  SnapInsta/FastDL/InDown tidak merespons dari komputer riset
  (koneksi ditutup) dan Cobalt butuh auth, jadi tidak dikarang.
  Instagram tetap beta scraping langsung.
- TikWM terbukti dari komputer riset untuk link contoh
  `vt.tiktok.com/ZSGxTwBxT` (respons berisi URL media HD/standar/
  musik yang range-nya 200), tapi **belum terbukti di HP** sampai
  dicoba di Galaxy A56. Kalau gagal, tekan Salin log dan laporkan —
  log mencatat layanan yang dipakai dan statusnya.
- Watermark tetap tidak diklaim mutlak tanpa watermark.

## File

- `NataScrape-v1.1.0.apk` — universal (semua arsitektur CPU),
  Android 8 ke atas, ditandatangani keystore yang sama dengan
  v1.0/v1.0.1/v1.0.2 jadi bisa langsung menimpa instalasi lama tanpa
  uninstall. Pengaturan saklar tersimpan di aplikasi.
