# NataScrape v1.7.0

Enam fitur sekaligus, atas permintaan Nata ("Gas semuanya",
19 Desember 2026). Keenamnya masuk; batas tiap fitur ditulis
jujur di bawah.

## Yang baru

- **Tema Terang/Gelap/Ikuti sistem**: pilihan di Pengaturan →
  Umum, default mengikuti tema HP. Semua layar dan dialog
  mengikuti palet yang dipilih.
- **Banner clipboard**: buka aplikasi dengan link platform
  didukung di clipboard, muncul banner "Link dari clipboard
  terdeteksi" dengan tombol Analisis dan tombol tutup. Tidak
  auto-analisis diam-diam, dan link yang sama tidak ditawari
  dua kali.
- **Unduh dari profil**: tempel link profil TikTok/Instagram
  lalu tekan Analisis. Muncul dialog centang postingan terbaru;
  unduh yang dipilih atau Unduh semua, antre kualitas terbaik.
  TikTok 10 video terbaru direct dari halaman embed profil;
  Instagram ±22 media lewat FastDL/InDown.
- **Jadwal unduh malam**: isi link (boleh banyak), tombol
  **Jadwalkan unduh**, pilih jam. Antrean jalan sendiri pada jam
  itu walau aplikasi ditutup, ada notifikasi saat mulai dan
  selesai, bisa dibatalkan, dan jadwal dipasang ulang setelah
  HP restart. Bila aplikasi lagi sibuk, jadwal digeser 10 menit.
- **Ekstrak audio batch**: di Riwayat Download, centang beberapa
  video hasil unduhan lalu **Ekstrak audio terpilih**: trek AAC
  diekstrak jadi M4A berurutan ke `Music/NataScrape` dengan
  progres dan ringkasan sukses/gagal.
- **Widget layar utama**: widget NataScrape berisi tombol
  **Tempel & Analisis** (membuka aplikasi dan menganalisis link
  di clipboard; banyak link masuk antrean) dan **Buka aplikasi**.
  Tambahkan lewat menu widget layar utama HP.

## Catatan jujur

- **Unduh dari profil, batasnya**: terbukti dari komputer riset
  19 Desember 2026 pada akun resmi @tiktok (embed profil: 10
  video + cover, media Range 206) dan @instagram (FastDL/InDown:
  22 media = 16 video + 6 foto, Range 206). TikTok mentok 10
  video terbaru tanpa pagination/tanggal; Instagram tanpa
  caption/tanggal/shortcode dan butuh saklar pihak ketiga nyala
  (link profil + IP terkirim ke FastDL/InDown, seperti cadangan
  IG biasa). Akun kecil/privat/dibatasi belum terbukti; jalur
  embed dan layanan pihak ketiga bisa berubah sewaktu-waktu.
  Tidak ada login, captcha bypass, atau tanda tangan API
  aplikasi yang dipakai.
- Jadwal memakai alarm hemat baterai tanpa izin exact-alarm,
  jadi mulai bisa bergeser beberapa menit dari jam pilihan.
  HP yang mati total saat jam jadwal: antrean dijalankan segera
  setelah HP menyala lagi.
- Ekstrak audio batch hanya untuk video riwayat yang trek
  audionya AAC dan filenya masih ada; selain itu gagal per item
  dengan sebab di ringkasan.
- Platform/rantai cadangan tidak berubah dari v1.6.4. Data yang
  terkirim saat cadangan pihak ketiga dipakai tetap
  **link + alamat IP HP** ke server layanan yang kepakai.
  Tanpa izin `REQUEST_INSTALL_PACKAGES` (tetap dicabut sejak
  v1.6.3); izin baru hanya `RECEIVE_BOOT_COMPLETED` untuk
  memasang ulang jadwal setelah restart.
- **Belum terbukti di HP**: enam fitur ini baru lulus build dari
  komputer riset, belum dicoba di Galaxy A56. Tesnya: ganti tema
  di Pengaturan, copy link lalu buka aplikasi (banner muncul),
  jadwalkan unduh 2 menit lagi lalu tutup aplikasi, centang dua
  video riwayat dan ekstrak audio, tambah widget di layar
  utama, dan coba satu link profil TikTok/IG.

## File

- `NataScrape-v1.7.0.apk` — universal (semua arsitektur CPU),
  Android 8 ke atas, ±161 KB, ditandatangani keystore yang sama
  dengan versi sebelumnya jadi bisa langsung menimpa instalasi
  lama tanpa uninstall.
