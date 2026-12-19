# NataScrape v1.6.1

Perbaikan cek update yang stuck, dari laporan Nata (19 Desember
2026, masih v1.5.0): pencet **Cek update**, toast "Mengecek
update..." tidak lanjut dan tidak ada hasil. Jadi: **bisa update
lewat aplikasi** — tombolnya memang ada, tapi ceknya kelamaan.

## Sebabnya

Jalur cek lama memakai HTTP umum aplikasi dengan timeout 20 detik
connect + 40 detik read per hop, lalu cadangan redirect 15+15
detik. Di jaringan lambat hasilnya bisa semenit lebih, toast-nya
keburu hilang, dan tidak ada kabar hasil akhir.

## Yang diperbaiki

- Cek update sekarang punya koneksi sendiri yang pendek: API
  GitHub maks ~5+5 detik, cadangan redirect `releases/latest`
  maks ~5+5 detik, **total dibatasi 15 detik**.
- Hasil akhir **selalu tampil** di Pengaturan → Tentang: "Sudah
  versi terbaru", atau "Ada versi baru: NataScrape vX.Y.Z" +
  tombol **Unduh update**, atau "Gagal cek update (sebab)" +
  tombol **Coba lagi**.
- Selama mengecek, tombol berubah jadi "Mengecek…" dan nonaktif,
  jadi jelas prosesnya jalan dan tidak bisa ditumpuk.
- Bila API GitHub gagal/kena rate limit (403), cadangan redirect
  tetap jalan dan URL APK mengikuti pola rilis
  `NataScrape-vX.Y.Z.apk`. Tombol Unduh update membuka browser
  untuk mengunduh APK rilis itu.
- Cek otomatis harian juga memakai timeout pendek yang sama,
  jadi tidak diam-diam stuck di belakang.

## Catatan jujur

- Platform/rantai cadangan dan UI tidak berubah dari v1.6.0.
  Data yang terkirim saat cadangan pihak ketiga dipakai tetap
  **link + alamat IP HP** ke server layanan yang kepakai.
- **Belum terbukti di HP**: baru lulus build + uji endpoint API
  dan redirect GitHub dari komputer riset (19 Desember 2026,
  API HTTP 200 tag v1.6.0, redirect 302 ke tag yang sama).
  Coba pencet Cek update di Galaxy A56: hasilnya harus muncul
  paling lama ~15 detik.

## File

- `NataScrape-v1.6.1.apk` — universal (semua arsitektur CPU),
  Android 8 ke atas, ditandatangani keystore yang sama dengan
  versi sebelumnya jadi bisa langsung menimpa instalasi lama
  tanpa uninstall.
