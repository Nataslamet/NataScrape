# NataScrape v1.4.0

Jalur tambahan dari repo coflyn/scrapr (MIT), atas permintaan Nata:
"tambahin itu ke apk gw". Endpoint publiknya dipelajari lalu
diimplementasikan ulang secara orisinal di Java — bukan menyalin
kode Node-nya. Hanya metode yang terbukti dari komputer riset
18 Desember 2026 yang dipasang.

## Yang baru

- **Platform baru**: Threads (Threadster), Spotify (Spotisaver),
  Bandcamp (langsung 128kbps + BandcampDownloader 320kbps),
  Bilibili (langsung), Douyin (langsung), RedNote/Xiaohongshu
  (langsung), Pixiv (ajax/oEmbed + proxy bila perlu), TeraBox
  (Sechno), dan resolver file host MediaFire, Sfile, Pixeldrain,
  Catbox, Google Drive.
- **YouTube audio saja** via YTMP3.gg/Convert1s (MP3 128kbps).
  Untuk video YouTube tetap pakai NataDL.
- **Server ekor rantai lama**: TikTok SSSTik, Facebook SnapSave,
  X TVD/Tweeload/SaveTWT, Reddit RapidSave — dicoba setelah server lama gagal.
- Antrean, nama file `username_judul_NataScrape`, saklar pihak
  ketiga, label nama server, dan pilihan audio saja berlaku
  konsisten untuk platform baru. Album/playlist Spotify dan album
  Bandcamp diantrekan per track; file host masuk folder Downloads.

## Catatan jujur

- Platform yang hanya bisa lewat pihak ketiga (Threads, Spotify,
  TeraBox, YouTube audio, Bandcamp 320kbps, ekor rantai) mengirim
  **link + alamat IP HP** ke server layanan itu. Matikan saklar
  cadangan pihak ketiga kalau tidak mau; platform itu akan menolak
  dengan pesan jelas.
- **Apple Music tidak dipasang**: jalurnya (AplMate) memakai bypass
  Turnstile. Metode bypass captcha/Turnstile/headless lain juga
  dilewati (Spotify Spotmate/SoundLoaders/SpotiDown, SnapTik/
  PinDown challenge, KlickAud verify, Krakenfiles Turnstile, Douyin WAF solver).
- Bandcamp langsung hanya preview MP3 128kbps. Bilibili tanpa login
  bisa turun kualitas; label mengikuti kualitas nyata. Spotify
  klaim 320kbps dari layanan belum terverifikasi. Token beberapa
  layanan kedaluwarsa — analisis lalu segera unduh.
- **Belum terbukti di HP**: semua jalur baru baru terbukti dari
  komputer riset, belum dicoba di Galaxy A56.

## File

- `NataScrape-v1.4.0.apk` — universal (semua arsitektur CPU),
  Android 8 ke atas, ditandatangani keystore yang sama dengan
  versi sebelumnya jadi bisa langsung menimpa instalasi lama
  tanpa uninstall.
