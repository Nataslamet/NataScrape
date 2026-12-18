# NataScrape v1.1.9

Akhiran nama file `_NataScrape`, atas permintaan Nata ("nama filenya
nnti ada NataScrape di akhirnya ya, misal Qwerty111_judul_NataScrape").

## Yang berubah

- **Format nama file sekarang `username_judul_NataScrape.ext`**
  (tanpa `@` di depan, mengikuti contoh Nata) untuk semua unduhan:
  unduhan tunggal, komposit foto + audio, dan slideshow foto
  TikTok. Contoh: `mecaa1aa_hihuuu#fotolive #fyp_NataScrape.mp4`.
- Unduh semua foto carousel/slide berurutan dengan nomor sebelum
  akhiran: `username_judul_1_NataScrape.jpg`,
  `username_judul_2_NataScrape.jpg`, dan seterusnya.
- Kalau username tidak diketahui dari jalur mana pun, nama file
  menjadi `judul_NataScrape.ext`.
- Sanitasi dan batas panjang sama seperti v1.1.8 (karakter ilegal
  dibuang, username maks 40 char, total maks 120 char), dan judul
  dipotong seperlunya supaya akhiran `_NataScrape` tidak pernah
  terpotong. Duplikat tetap otomatis diberi nomor oleh MediaStore
  (atau penomoran aplikasi di jalur folder langsung), jadi file
  lama tidak tertimpa.

## Bukti uji

- Logika penamaan diuji dari komputer riset dengan harness Java
  dari kode aslinya: contoh persis Nata (`Qwerty111_judul_NataScrape`),
  carousel `_1_NataScrape`/`_2_NataScrape`, tanpa username
  (`judul_NataScrape`), handle dari author tampilan
  "Nama (@handle)", username berawalan `@`, username/judul sangat
  panjang (hasil tepat 120 char dan akhiran utuh), dan karakter
  aneh — semua lulus.
- **Belum terbukti di HP** sampai unduhan berikutnya di Galaxy A56
  dicek nama filenya di galeri.

## Catatan jujur

- Platform, rantai cadangan, dan perilaku lain tidak berubah dari
  v1.1.8. Data yang terkirim saat cadangan dipakai tetap
  **link + alamat IP HP** ke server layanan yang kepakai; saklar di
  layar utama mematikan semuanya.

## File

- `NataScrape-v1.1.9.apk` — universal (semua arsitektur CPU),
  Android 8 ke atas, ditandatangani keystore yang sama dengan
  versi sebelumnya jadi bisa langsung menimpa instalasi lama
  tanpa uninstall.
