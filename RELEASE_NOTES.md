# NataScrape v1.1.1

Rantai cadangan pihak ketiga diperluas (Nata: "cuma dari TikWM kah?
gada yg lain?"), perbaikan unduhan TikTok jalur langsung, dan label
kualitas yang jujur.

## Yang baru

- **Bukan cuma TikWM lagi.** Scraping langsung tetap dicoba dulu;
  kalau gagal dan saklar pihak ketiga nyala, rantainya:
  - TikTok: **TikWM → FreeAPI → Cobalt publik** (`co.otomir23.me`,
    instance komunitas Cobalt). FreeAPI sumbernya sendiri mengaku
    TikWM, jadi dia cadangan kalau TikWM langsung tidak terjangkau.
  - Instagram: **Cobalt publik**. Reel contoh yang gagal di jalur
    langsung (halaman/embed Instagram shell kosong tanpa media)
    terbukti mengembalikan URL media yang bisa diunduh lewat sini.
  - Facebook: **SaveReelsFast → Cobalt publik**.
  - X/Twitter: **FxTwitter → Cobalt publik**.
  Hasil selalu dilabeli layanan yang dipakai, di UI dan log.
- **Unduhan TikTok jalur langsung diperbaiki.** Akar masalahnya:
  CDN TikTok memberi HTTP 403 untuk unduhan file tanpa cookie sesi
  analisis (terbukti: tanpa cookie 403 di semua User-Agent, dengan
  cookie analisis 206). Sekarang cookie + User-Agent sesi analisis
  yang sukses ikut dibawa ke unduhan, dan status HTTP unduhan
  dicatat di log.
- **Label kualitas jujur.** Tidak ada lagi format "1280p" untuk
  video portrait 720x1280 — resolusi selalu WxH asli. TikWM tidak
  memberi dimensi, jadi pilihannya diurutkan dan dilabeli dari
  ukuran file nyata; hdplay tidak selalu lebih besar dari play
  (contoh uji: HD 1,92 MB, standar 1,96 MB), jadi yang terbesar
  tampil di atas.

## Catatan jujur

- Data yang terkirim saat cadangan dipakai: **link + alamat IP HP**
  ke server layanan yang dipakai (TikWM/FreeAPI/Cobalt publik/
  SaveReelsFast/FxTwitter sesuai platform). Saklar di layar utama
  mematikan semuanya.
- Instance Cobalt publik dijalankan komunitas, bukan NataScrape;
  ketersediaannya tidak dijamin dan bisa berubah/berhenti.
- Layanan yang dicoba tapi tidak terbukti dan tidak dipakai:
  TiklyDown, Douyin.wtf, TikMate, LoveTik, SSSTik/SnapTik,
  SnapInsta/SaveIG/InDown/FastDL, SaveReelsFast untuk TikTok
  (URL medianya 403), vx/ddinstagram.
- Semua jalur baru terbukti dari komputer riset (URL media dicek
  range 200/206), **belum terbukti di HP** sampai dicoba di
  Galaxy A56. Kalau gagal, tekan Salin log dan laporkan.
- Watermark tetap tidak diklaim mutlak tanpa watermark.

## File

- `NataScrape-v1.1.1.apk` — universal (semua arsitektur CPU),
  Android 8 ke atas, ditandatangani keystore yang sama dengan
  versi sebelumnya jadi bisa langsung menimpa instalasi lama
  tanpa uninstall.
