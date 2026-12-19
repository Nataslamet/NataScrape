# NataScrape v1.6.2

Update langsung di dalam aplikasi, atas permintaan Nata: tidak
mampir Chrome lagi. Sekalian ikon Tempel diganti ikon clipboard
vektor bersih ala Mori/YTDLnis (sebelumnya emoji, kelihatan
generik).

## Yang baru

- **Unduh update di dalam aplikasi**: tombol **Unduh update**
  mengunduh APK rilis GitHub di dalam aplikasi dengan progres
  (byte + persen) dan tombol **Batalkan unduhan update**,
  disimpan di cache internal aplikasi.
- **Verifikasi sebelum install**: ukuran file, magic ZIP APK,
  package name harus `com.nata.scraper`, versi harus cocok dengan
  rilis dan lebih baru dari yang terpasang. File tidak valid
  ditolak dengan pesan jujur, tidak dibuka installer-nya.
- **Installer Android langsung dibuka** lewat content URI
  (provider internal, tidak diekspor). Bila NataScrape belum
  diizinkan install aplikasi, aplikasi menjelaskan dan membuka
  pengaturan "install aplikasi tidak dikenal" untuk NataScrape;
  setelah izin diberikan dan kembali, installer dibuka otomatis.
- **Cadangan browser**: bila unduhan di dalam aplikasi gagal,
  muncul tombol **Unduh lewat browser** seperti cara lama.
- **Ikon vektor bersih**: tombol Tempel sekarang ikon clipboard
  (papan klip + kertas) digambar vektor, bukan emoji. Ikon
  Analisis, navigasi bawah (Beranda/Riwayat/Pengaturan), header,
  dan kartu Pengaturan juga diganti ikon vektor outline yang
  konsisten, tanpa mengubah fungsi.

## Catatan jujur

- **Play Protect tetap bisa meminta scan manual** saat install
  update. Itu kebijakan Google untuk APK di luar Play Store dan
  tidak bisa dihilangkan dari sisi aplikasi. Pencet Scan /
  Install anyway; file-nya dari rilis GitHub Nataslamet/NataScrape
  dan sudah diverifikasi aplikasi sebelum installer dibuka.
- Izin baru: `REQUEST_INSTALL_PACKAGES`, hanya untuk install
  update NataScrape sendiri. Pengguna tetap harus mengizinkan
  "install aplikasi tidak dikenal" untuk NataScrape sekali saja.
- Platform/rantai cadangan tidak berubah dari v1.6.1. Data yang
  terkirim saat cadangan pihak ketiga dipakai tetap
  **link + alamat IP HP** ke server layanan yang kepakai.
- **Belum terbukti di HP**: update di dalam aplikasi dan ikon
  baru baru lulus build dari komputer riset, belum dicoba di
  Galaxy A56. Tesnya: Pengaturan -> Tentang -> Cek update ->
  Unduh update (progres jalan, installer kebuka), dan lihat
  ikon Tempel di Beranda.

## File

- `NataScrape-v1.6.2.apk` — universal (semua arsitektur CPU),
  Android 8 ke atas, ±137 KB, ditandatangani keystore yang sama
  dengan versi sebelumnya jadi bisa langsung menimpa instalasi
  lama tanpa uninstall.
