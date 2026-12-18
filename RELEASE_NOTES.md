# NataScrape v1.1.8

Nama file hasil unduhan sekarang diawali username pembuatnya, atas
permintaan Nata ("biar nama awalan filenya tuh dri username bisa?"),
plus Riwayat Link dan umpan balik tombol Analisis yang jelas.

## Yang baru

- **Format nama file `@username_judul.ext`** untuk semua unduhan:
  unduhan tunggal, unduh semua foto carousel/slide (berurutan
  `@username_judul_1.jpg`, `@username_judul_2.jpg`, dst), komposit
  foto + audio, dan slideshow foto TikTok. Contoh:
  `@mecaa1aa_hihuuu#fotolive #fyp.mp4`.
- Username diambil dari metadata hasil analisis per platform:
  TikTok `uniqueId`/`unique_id` (jalur langsung + TikWM), X
  `screen_name` (sindikasi + FxTwitter), Reddit author, SoundCloud
  permalink, Facebook SaveReelsFast author, dan untuk
  Instagram/Facebook/Pinterest/Cobalt diekstrak dari og:title
  ("Nama (@username)"), JSON halaman, atau pola filename Cobalt
  (`platform_username_...`) bila tersedia.
- Sanitasi: karakter ilegal nama file dibuang, spasi di username
  jadi `_`, awalan `@`/`u/` dinormalisasi, username maks 40 char dan
  panjang total nama dibatasi 120 char. Karakter `@` di awal aman
  untuk MediaStore/nama file Android. Duplikat tetap otomatis
  diberi nomor oleh MediaStore (atau penomoran aplikasi di jalur
  folder langsung), jadi file lama tidak tertimpa.
- Kalau username tidak diketahui dari jalur mana pun, nama file
  kembali ke format lama (judul saja).
- **Riwayat Link**: link yang pernah dianalisis (berhasil atau
  gagal) tersimpan persisten di aplikasi, tampil dengan platform,
  judul/username, dan waktu. Ketuk item untuk mengisi ulang kolom
  link dan langsung menganalisis; tombol ✕ menghapus per item,
  "Hapus semua" membersihkan. Link yang sama tidak diduplikat
  (dipindah ke atas dengan metadata terbaru, maks 100 entri).
  Riwayat Download yang sudah ada tetap terpisah dan tidak berubah.
- **Umpan balik tombol**: semua tombol sekarang punya ripple +
  warna pressed/disabled. Selama analisis, tombol Analisis berubah
  teks jadi "Menganalisis…" dengan spinner kecil dan nonaktif,
  kembali normal setelah selesai/gagal; tombol Download / Unduh
  semua foto berubah jadi "Mengunduh…" selama unduhan berjalan.

## Bukti uji

- Logika penamaan/sanitasi diuji dari komputer riset dengan harness
  Java dari kode aslinya: username normal, author tampilan
  "Nama (@handle)", nama dengan spasi, `u/username`, karakter aneh,
  username/judul sangat panjang, dan username kosong (kembali ke
  judul saja) — semua menghasilkan nama aman berformat
  `@username_judul`.
- **Belum terbukti di HP** sampai unduhan berikutnya di Galaxy A56
  dicek nama filenya di galeri.

## Catatan jujur

- Untuk sebagian jalur (mis. Instagram via FastDL/InDown yang
  responsnya tidak memuat username), awalan username hanya muncul
  kalau username ketemu dari og:title/JSON halaman; kalau tidak,
  nama file judul saja seperti sebelumnya.
- Platform, rantai cadangan, dan perilaku lain tidak berubah dari
  v1.1.7. Data yang terkirim saat cadangan dipakai tetap
  **link + alamat IP HP** ke server layanan yang kepakai; saklar di
  layar utama mematikan semuanya.

## File

- `NataScrape-v1.1.8.apk` — universal (semua arsitektur CPU),
  Android 8 ke atas, ditandatangani keystore yang sama dengan
  versi sebelumnya jadi bisa langsung menimpa instalasi lama
  tanpa uninstall.
