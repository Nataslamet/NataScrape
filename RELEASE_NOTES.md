# NataScrape v1.1.4

Perbaikan foto Instagram carousel, dari laporan video layar Nata
(18 Desember 2026): post foto teranalisis jadi 6 pilihan foto, tapi
hanya bisa diunduh satu per satu, thumbnail-nya sama untuk semua,
dan tampilan sempat berbayang saat analisis ulang berjalan.

## Yang baru

- **Tombol "Unduh semua foto (N)"** untuk hasil carousel/slide
  (Instagram, TikTok, X, Cobalt picker). Semua foto diunduh
  berurutan ke `Pictures/NataScrape` dengan nama berurutan
  (`judul_1.jpg`, `judul_2.jpg`, dst), progres per foto
  ("Foto 3 dari 6 • 0.5 MB / 1.1 MB") plus persen keseluruhan, dan
  ringkasan sukses/gagal di akhir. Satu foto gagal tidak
  menghentikan sisanya; tombol Batal menghentikan semuanya.
  Pilihan unduh satu foto tetap ada.
- **Thumbnail mengikuti foto yang dipilih.** Respons FastDL/InDown
  ternyata berisi satu thumbnail per foto (terbukti dari komputer
  riset: post carousel 6 foto = 6 thumbnail unik berurutan), jadi
  sekarang thumbnail di kartu hasil berganti sesuai pilihan.
  Cobalt picker, TikWM, dan FxTwitter juga memakai thumbnail per
  foto bila tersedia.
- **Label foto menyertakan ukuran file** bila terdeteksi dari
  header server (cek Range tanpa mengunduh isi), mis.
  "Foto 1 (dari FastDL) • 1.1 MB". Yang tidak terdeteksi dibiarkan
  tanpa angka.
- **Glitch tampilan diperbaiki.** Selama analisis/unduhan berjalan,
  pilihan radio dikunci (sebelumnya bisa diganti di tengah analisis
  ulang saat hasil lama masih tampil, membuat teks berbayang);
  status analisis ulang sekarang berbunyi "Menganalisis ulang
  link…" dan hilang begitu hasil baru tampil; daftar pilihan
  dibersihkan total sebelum dibangun ulang.

## Bukti uji

- Dari komputer riset (18 Desember 2026), FastDL dan InDown untuk
  post contoh `Dg-xKOaH7wD` sama-sama mengembalikan 6 foto dengan
  6 thumbnail unik; cek range foto 1/2/3/6 menjawab 206
  `image/jpeg` dengan total ukuran sekitar 1,1–1,2 MB per foto.
- **Belum terbukti di HP** sampai post yang sama dicoba lagi di
  Galaxy A56 (unduh semua + ganti pilihan foto). Kalau masih
  glitch/gagal, tekan Salin log dan laporkan.

## Catatan jujur

- Data yang terkirim saat cadangan dipakai tidak berubah:
  **link + alamat IP HP** ke server layanan yang kepakai; saklar di
  layar utama mematikan semuanya.
- Platform dan rantai cadangan lain tidak berubah dari v1.1.3.

## File

- `NataScrape-v1.1.4.apk` — universal (semua arsitektur CPU),
  Android 8 ke atas, ditandatangani keystore yang sama dengan
  versi sebelumnya jadi bisa langsung menimpa instalasi lama
  tanpa uninstall.
