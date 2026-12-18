# NataScrape v1.1.6

Perbaikan komposit "Foto + audio (MP4 dibuat di HP)" yang stuck di
30% di Galaxy A56 (laporan Nata, 18 Desember 2026, post foto live
TikTok `vt.tiktok.com/ZSGQrVXee`).

## Akar masalah yang diperbaiki

- Progres tidak monoton: tahap gabung mulai di 40% lalu turun ke
  30% (progres audio), dan selama encode tidak ada keterangan
  tahap, jadi terlihat menggantung di satu angka.
- Frame encoder diisi byte-per-byte (1,4 juta operasi per frame)
  dan profil/level H.264 dipaksakan (baseline + level 3.1), yang
  bisa membuat encoder sebagian perangkat menolak/menggantung.
- Transcode audio bisa deadlock: menunggu buffer input encoder
  tanpa menguras output encoder.
- Tidak ada batas waktu: kalau encoder berhenti merespons, proses
  menggantung selamanya dan Batal tidak selalu terasa.

## Yang diperbaiki

- **Watchdog 20 detik** di semua loop codec: kalau tidak ada
  kemajuan, proses gagal dengan pesan jelas menyebut tahapnya,
  file sementara dibersihkan. Batal dicek berkala di semua tahap.
- **Progres monoton + nama tahap**: unduh foto 5-20%, unduh audio
  20-35%, siapkan audio 36-40%, encode 40-85% (dengan hitungan
  frame), simpan 85-98%.
- Encode disederhanakan: 2 fps (gambarnya diam), profil/level
  diserahkan ke encoder perangkat, frame diisi bulk per baris
  menghormati stride/crop, output encoder dikuras habis tiap
  putaran, bitrate menyesuaikan resolusi.
- Transcode audio: PCM disalin, output encoder dikuras sambil
  menunggu input (anti-deadlock).

## Bukti uji

- Komputer riset: regresi analisis TikWM post foto contoh tetap
  duration/size 0 + 1 foto (komposit tetap ditawarkan, MP4 hitam
  tetap disembunyikan), video biasa tetap duration 23 + size
  nyata. Encoder HP tidak bisa direproduksi di komputer riset.
- **Belum terbukti di HP** sampai post foto live yang sama dicoba
  lagi di Galaxy A56. Kalau masih gagal, sekarang harus muncul
  pesan error menyebut tahapnya (bukan stuck) — tekan Salin log
  dan laporkan.

## Catatan jujur

- Komposit tetap foto diam + audio, bukan foto live gerak asli.
- Data yang terkirim saat cadangan dipakai tidak berubah:
  **link + alamat IP HP** ke server layanan yang kepakai; saklar
  di layar utama mematikan semuanya.
- Platform dan rantai cadangan lain tidak berubah dari v1.1.5.

## File

- `NataScrape-v1.1.6.apk` — universal (semua arsitektur CPU),
  Android 8 ke atas, ditandatangani keystore yang sama dengan
  versi sebelumnya jadi bisa langsung menimpa instalasi lama
  tanpa uninstall.
