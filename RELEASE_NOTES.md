# NataScrape v1.1.3

Instagram dapat dua server cadangan yang dipakai Mori: FastDL dan
InDown, atas permintaan Nata ("tambahin aja 2 server itu ke apk gw").

## Yang baru

- **Rantai cadangan Instagram sekarang FastDL → InDown → Cobalt
  publik.** Scraping langsung tetap dicoba dulu; kalau gagal dan
  saklar pihak ketiga nyala, aplikasi mencoba FastDL (`fastdl.to`),
  lalu InDown (`indown.net`) — dua server yang sama dengan yang
  dipakai Mori — dan terakhir instance Cobalt publik. Hasilnya
  dilabeli jelas layanan yang dipakai, di UI dan log.
- Cara kerjanya meniru form publik situs mereka sendiri: aplikasi
  membuka halaman form untuk mengambil token form
  (`k_exp`/`k_token`), lalu mengirim POST form AJAX
  (`/api/ajaxSearch`) dengan link Instagram-nya. Tanpa login, tanpa
  API key. Implementasi orisinal, tidak ada kode Mori yang disalin.
- Log per layanan detail: status HTTP halaman form, status HTTP
  ajaxSearch, dan potongan pesan error (tanpa URL media) supaya
  kegagalan di HP bisa didiagnosis.

## Bukti uji

- Dari komputer riset (18 Desember 2026), kedua layanan terbukti
  untuk dua reel contoh (`DhDZ4JSzXCV` dan `Dd1GJ6QybLi`): respons
  `status ok` berisi tautan Download Video/Image, dan URL medianya
  dicek range **206 `video/mp4`** (1,9 MB dan 4,6 MB). Uji awal
  sempat kena putus koneksi sekali, percobaan ulang berhasil —
  makanya rantainya berlapis tiga.
- **Belum terbukti di HP** sampai reel yang sama dicoba lagi di
  Galaxy A56. Kalau gagal, tekan Salin log dan laporkan.

## Catatan jujur

- Data yang terkirim saat cadangan dipakai: **link Instagram +
  alamat IP HP** ke server FastDL/InDown/Cobalt sesuai yang kepakai.
  Saklar di layar utama mematikan semuanya.
- Platform dan rantai lain tidak berubah dari v1.1.2.

## File

- `NataScrape-v1.1.3.apk` — universal (semua arsitektur CPU),
  Android 8 ke atas, ditandatangani keystore yang sama dengan
  versi sebelumnya jadi bisa langsung menimpa instalasi lama
  tanpa uninstall.
