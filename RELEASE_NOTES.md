# NataScrape v1.0.2

Perbaikan parser TikTok. Log v1.0.1 dari Galaxy A56 menunjukkan akar
masalahnya spesifik: semua percobaan User-Agent desktop kena halaman
challenge kecil (1.462–1.485 char), tapi percobaan mobile sebenarnya
berhasil dapat halaman penuh (473.223 char) — hanya saja parser
bilang "data video tidak ada". Sebabnya: halaman desktop menaruh
data video di jalur JSON `webapp.video-detail`, sedangkan halaman
mobile (reflow) menaruhnya di `webapp.reflow.video.detail`, dan
parser v1.0.1 hanya membaca jalur desktop.

## Yang diperbaiki

- Parser TikTok membaca beberapa jalur JSON berurutan:
  `webapp.video-detail` (desktop), lalu
  `webapp.reflow.video.detail` (mobile), lalu pencarian rekursif
  terbatas untuk `itemStruct` yang ID-nya cocok dengan video yang
  dicari — jaga-jaga TikTok mengganti nama kunci lagi.
- Percobaan dianggap sukses hanya kalau `itemStruct.video` benar
  punya `playAddr`/`downloadAddr`/varian `bitrateInfo` yang bisa
  dipakai (atau gambar slide foto), dan log mencatat jalur mana
  yang ketemu.
- Urutan strategi diubah mengikuti bukti log HP: setelah URL asli
  (untuk resolve redirect link pendek), URL kanonis UA mobile
  dicoba lebih dulu, lalu pemanasan cookie + mobile; strategi
  desktop, query webapp, dan kanonis ID saja jadi cadangan. Jadi
  tidak lagi membuang percobaan desktop yang selalu kena challenge
  di HP.

## Catatan jujur

- Parser baru terbukti terhadap halaman contoh mobile dan desktop
  dari komputer riset (keduanya menghasilkan itemStruct + playAddr
  untuk video yang sama), tapi **belum terbukti di HP** sampai link
  TikTok dicoba lagi di Galaxy A56. Kalau masih gagal, tekan Salin
  log dan laporkan — log sekarang juga menyebut jalur JSON yang
  ketemu.
- Platform lain tidak berubah: X/Twitter, Facebook (video publik),
  Pinterest, Reddit, SoundCloud, Instagram (beta). YouTube, Spotify,
  Apple Music, Threads tetap tidak didukung (YouTube pakai NataDL).
- TikTok tetap tidak diklaim tanpa watermark (belum terverifikasi).

## File

- `NataScrape-v1.0.2.apk` — universal (semua arsitektur CPU),
  Android 8 ke atas, ditandatangani keystore yang sama dengan
  v1.0/v1.0.1 jadi bisa langsung menimpa instalasi lama tanpa
  uninstall.
