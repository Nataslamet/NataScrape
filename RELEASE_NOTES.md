# NataScrape v1.1.5

Perbaikan foto live TikTok, dari laporan Nata (18 Desember 2026):
post foto live `@mecaa1aa/photo/7706717429212204306` via TikWM
menawarkan "Video MP4 HD" yang hasilnya suara saja layar hitam
(tidak bisa dibuka di WhatsApp) dan "Foto 1" yang foto diam biasa.

## Akar masalah (terbukti dari komputer riset)

- Halaman web TikTok untuk post foto ini tidak berisi data item
  sama sekali: mobile/desktop sama-sama `statusCode 10231` tanpa
  `itemStruct`/`imagePost`/`playAddr`. Video gerak foto live memang
  tidak disajikan jalur web.
- TikWM untuk post ini: `duration 0`, `size`/`hd_size`/`wm_size`
  semua 0, `images` 1 foto, dan `play`/`hdplay`/`wmplay` menunjuk
  file yang sama persis dengan `music` (audio MP4 724.785 byte).
  FreeAPI sama (videoUrl = musicUrl), Cobalt error untuk link ini.
  Jadi tidak ada jalur yang memberi video gerak aslinya.

## Yang diperbaiki

- **Pilihan MP4 hitam disembunyikan.** Post foto terdeteksi di
  TikWM (duration/size 0 + images), FreeAPI (videoUrl = musicUrl),
  dan jalur langsung (`imagePost` terisi: playAddr/downloadAddr
  tidak ditawarkan, varian bitrate tanpa dimensi nyata dilewati).
- **Pilihan "Foto + audio (MP4 dibuat di HP, bukan foto live
  gerak)"**: foto diam digabung audio jadi MP4 H.264 baseline +
  AAC memakai MediaCodec/MediaMuxer di perangkat (5 fps, sisi
  panjang maks 1280, durasi mengikuti audio maks 90 detik; audio
  non-AAC di-transcode ke AAC). MP4-nya berisi gambar + suara,
  bisa dibuka Galeri/WhatsApp.
- Label dibedakan jujur: **Foto live (video gerak)** hanya untuk
  varian berdimensi nyata dari data langsung, **Foto diam**,
  **Audio**. Foto diam tidak diklaim sebagai foto live, dan catatan
  di kartu hasil menyatakan video gerak aslinya tidak tersedia.

## Bukti uji

- Komputer riset (18 Desember 2026): bedah halaman mobile/desktop
  post contoh (statusCode 10231, tanpa itemStruct), TikWM/FreeAPI/
  Cobalt untuk link yang sama, range media 206. Regresi: TikTok
  video biasa tetap duration 23 + size video nyata (pilihan video
  tidak ikut tersembunyi), carousel foto IG contoh tetap 6 foto
  via FastDL.
- **Belum terbukti di HP** sampai post foto live yang sama dicoba
  lagi di Galaxy A56 (termasuk membuka MP4 hasil gabungan di
  WhatsApp). Kalau gagal, tekan Salin log dan laporkan.

## Catatan jujur

- Foto live gerak asli tetap tidak bisa didapat dari jalur mana
  pun yang ada; yang dibuat aplikasi adalah MP4 foto diam + audio.
- Data yang terkirim saat cadangan dipakai tidak berubah:
  **link + alamat IP HP** ke server layanan yang kepakai; saklar di
  layar utama mematikan semuanya.
- Platform dan rantai cadangan lain tidak berubah dari v1.1.4.

## File

- `NataScrape-v1.1.5.apk` — universal (semua arsitektur CPU),
  Android 8 ke atas, ditandatangani keystore yang sama dengan
  versi sebelumnya jadi bisa langsung menimpa instalasi lama
  tanpa uninstall.
