# NataScrape v1.0.1

Perbaikan TikTok link pendek. Di v1.0, link `vt.tiktok.com` gagal di
Galaxy A56: TikTok memberi aplikasi halaman challenge kecil (1.462
char), bukan halaman video penuh berisi data video — padahal videonya
publik dan URL yang sama dari komputer mengembalikan halaman penuh.

## Yang diperbaiki

- TikTok sekarang multi-strategi: URL asli, URL kanonis tanpa query
  pelacak, User-Agent mobile, pemanasan cookie dari beranda TikTok,
  varian query webapp, dan URL kanonis dari ID video — dicoba
  berurutan sampai halaman berisi data video didapat.
- Header request halaman dibuat seperti browser sungguhan (Accept,
  Accept-Language Indonesia, Sec-Fetch, Sec-CH-UA); request API/JSON
  platform lain memakai header terpisah supaya tidak ikut berubah.
- Log per percobaan (strategi, HTTP, ukuran halaman, URL akhir
  tersensor) supaya laporan error berikutnya menunjukkan persis
  strategi mana yang mentok.
- Pesan error akhir tidak lagi menyalahkan link privat kalau yang
  terjadi adalah halaman challenge; ada saran coba lagi / tempel URL
  panjang dari browser.

## Catatan jujur

- Perbaikan ini terverifikasi build + tanda tangan dan tiap strategi
  terbukti mengembalikan halaman penuh dari komputer riset, tapi
  **belum terbukti di HP** sampai link TikTok yang sama dicoba lagi
  di Galaxy A56. Kalau masih gagal, tekan Salin log dan laporkan.
- Platform lain tidak berubah: X/Twitter, Facebook (video publik),
  Pinterest, Reddit, SoundCloud, Instagram (beta). YouTube, Spotify,
  Apple Music, Threads tetap tidak didukung (YouTube pakai NataDL).
- TikTok tetap tidak diklaim tanpa watermark (belum terverifikasi).

## File

- `NataScrape-v1.0.1.apk` — universal (semua arsitektur CPU),
  Android 8 ke atas, ditandatangani keystore yang sama dengan v1.0
  jadi bisa langsung menimpa instalasi lama tanpa uninstall.
