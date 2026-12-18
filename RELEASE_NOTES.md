# NataScrape v1.1.7

Slideshow foto TikTok jadi MP4, setelah riset foto live ori
(18 Desember 2026). Nata tes link foto live di Mori hasilnya video
3 detik, di NataScrape jadi foto biasa; dia minta yang ori.

## Riset gerak asli (terbukti dari komputer riset)

- **TikWM / FreeAPI**: post foto memberi duration/size video 0,
  foto-foto, dan file audio (MP4 layar hitam) — bukan gerak asli.
- **TikTokio (`tiktokio.to`)**: memberi Download Photo + MP3 dan
  tombol **Render Video**; dari JS publik situsnya, render itu
  mengirim foto + audio ke server convert mereka untuk digabung
  jadi MP4. Jadi video 3 detik ala Mori adalah hasil render
  foto + audio, bukan video gerak asli dari TikTok.
- **TikDownloader (`tikdownloader.io`)**: 403 Cloudflare dari
  komputer riset.
- **Halaman web TikTok** post foto: kosong tanpa data item.
- **API mobile TikTok** (aweme detail): balas kosong tanpa
  signature aplikasi; bukan jalur publik, tidak dipakai.
- Kesimpulan jujur: **video gerak foto live asli tidak tersedia**
  dari jalur publik mana pun yang terbukti.

## Yang baru

- **Pilihan "Slideshow N foto + audio (MP4 dibuat di HP, bukan
  foto live ori)"** untuk post slide TikTok banyak foto: semua
  foto diunduh, tiap foto tampil 3 detik (letterbox ke ukuran
  foto pertama), digabung audio (dipotong mengikuti slideshow,
  total maks 90 detik) memakai encoder anti-stuck v1.1.6
  (watchdog 20 detik, progres per tahap, Batal berfungsi).
  Untuk 1 foto, komposit foto + audio v1.1.6 tetap.
- Label dan catatan hasil menyatakan jelas ini slideshow buatan,
  bukan foto live ori.

## Bukti uji

- Komputer riset: TikTokio untuk dua link foto live contoh
  mengembalikan foto + MP3 + Render Video; TikTok video biasa
  tetap duration 23 + size video nyata (pilihan video tidak
  tersembunyi).
- **Belum terbukti di HP** sampai link slideshow yang sama dicoba
  lagi di Galaxy A56. Kalau gagal, tekan Salin log dan laporkan.

## File

- `NataScrape-v1.1.7.apk` — universal, Android 8 ke atas,
  keystore yang sama dengan versi sebelumnya jadi bisa langsung
  menimpa instalasi lama tanpa uninstall.
