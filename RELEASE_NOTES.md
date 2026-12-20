# NataScrape v1.8.1

Ganti tema langsung dari Beranda + animasi lebih halus, atas
permintaan Nata (20 Desember 2026): ganti tema jangan harus masuk
Pengaturan dulu, dan animasinya dibuat smooth dan bagus.

## Yang baru

- **Tombol tema di header Beranda**: ikon matahari/bulan outline
  bersih di kanan atas, sekali ketuk langsung berganti
  Terang <-> Gelap. Ikon menunjukkan tujuan (bulan = ke Gelap,
  matahari = ke Terang), berputar saat diganti, lalu layar
  **fade silang** ke tema baru.
- Pilihan tersimpan dan **sinkron dengan Pengaturan**: radio
  Terang/Gelap/Ikuti sistem di Pengaturan → Umum tetap ada dan
  mengikuti pilihan terakhir. Bila pilihan sekarang Ikuti sistem,
  ketukan pertama di Beranda menetapkan kebalikan dari tema
  efektif yang sedang tampil.
- **Animasi ditingkatkan** (native Android, tanpa library):
  interpolator halus konsisten di semua animasi, **crossfade**
  antar tab (halaman lama memudar keluar bersamaan yang baru
  masuk), **shared-element-like** saat buka preview (thumbnail
  membesar, dialog layar penuh tumbuh menyambung dari kartu),
  **ripple + elevasi** di kartu dan tombol utama, baris riwayat
  link/download masuk bergantian, banner clipboard muncul
  beranimasi, dan angka **statistik count-up** halus.

## Catatan jujur

- Ukuran tetap kecil apa adanya: **±174 KB**. Animasi halus tidak
  butuh file besar dan tidak ada file penggelembung.
- Platform/rantai cadangan tidak berubah dari v1.8.0. Data yang
  terkirim saat cadangan pihak ketiga dipakai tetap
  **link + alamat IP HP** ke server layanan yang kepakai.
  Tanpa izin `REQUEST_INSTALL_PACKAGES` (tetap dicabut sejak
  v1.6.3); update lewat folder Download seperti v1.7.1.
- **Belum terbukti di HP**: tombol tema dan animasi baru ini baru
  lulus build dari komputer riset, belum dicoba di Galaxy A56.
  Tesnya: ketuk ikon bulan/matahari di Beranda (tema langsung
  berganti + fade), cek radio tema di Pengaturan ikut berubah,
  pindah-pindah tab, buka preview layar penuh, lihat statistik
  riwayat count-up.

## File

- `NataScrape-v1.8.1.apk` — universal (semua arsitektur CPU),
  Android 8 ke atas, ±174 KB, ditandatangani keystore yang sama
  dengan versi sebelumnya jadi bisa langsung menimpa instalasi
  lama tanpa uninstall.
