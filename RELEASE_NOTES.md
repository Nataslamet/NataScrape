# NataScrape v1.5.0

Semua saran sekaligus, atas permintaan Nata ("semuanya garap aja") —
dengan satu pengecualian jujur di bawah.

## Yang baru

- **Preview sebelum unduh**: tombol "Preview pilihan ini" di kartu
  hasil memutar video hasil analisis di dalam aplikasi
  (VideoView + kontrol putar, header Referer/UA/cookie sesi ikut);
  foto pilihan tampil besar dalam dialog (ketuk thumbnail juga
  bisa). HLS/komposit/audio-saja tidak bisa di-preview dan
  pesannya jelas; preview gagal tidak menghalangi unduhan.
- **Kompres video hasil unduhan**: tombol "Kompres hasil ke 720p"
  dan "Kompres hasil ke 480p" muncul setelah unduh satu video.
  Transcode H.264 di HP (sisi pendek maks 720/480, tanpa upscale),
  audio AAC disalin / non-AAC di-transcode ke AAC, progres +
  tombol Batal + watchdog 20 detik anti-stuck. Hasil file
  terpisah berlabel `_720p`/`_480p`; file asli tidak dihapus.
- **Tampilan + ikon baru**: ikon adaptive baru (lensa ungu-biru +
  panah download, termasuk monochrome/themed icon), tombol utama
  gradasi ungu-biru, kartu lebih membulat, subjudul diperbarui
  jadi 21 platform. Tetap Java native tanpa library.
- **README dikoreksi**: 21 platform, 14/14 platform baru v1.4.0
  terbukti di Galaxy A56 (18 Desember 2026 malam).

## Catatan jujur

- **Foto IG + lagu jadi video TIDAK masuk rilis ini.** Bagian itu
  tidak bisa dilanjutkan kali ini, jadi tidak ada klaim fitur
  tersebut di v1.5.0. Fitur lain tetap jalan.
- Kompres menampung sampel hasil di memori sebelum mux: video
  sangat panjang bisa berat/gagal di HP; file asli tetap aman.
- Preview bergantung server/codec: sebagian URL bisa menolak
  diputar walau unduhannya jalan.
- **Belum terbukti di HP**: preview, kompres, dan tampilan baru
  baru lulus build + harness logika kompres (4/4) dari komputer
  riset, belum dicoba di Galaxy A56.
- Platform/rantai cadangan tidak berubah dari v1.4.0. Data yang
  terkirim saat cadangan dipakai tetap **link + alamat IP HP**
  ke server layanan yang kepakai; saklar di layar utama
  mematikan semuanya.

## File

- `NataScrape-v1.5.0.apk` — universal (semua arsitektur CPU),
  Android 8 ke atas, ±125 KB, ditandatangani keystore yang sama
  dengan versi sebelumnya jadi bisa langsung menimpa instalasi
  lama tanpa uninstall.
