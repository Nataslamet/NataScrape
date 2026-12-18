# NataScrape

Downloader Android berbasis **scraping langsung di HP** — tempel/share link,
aplikasi membaca halaman platform-nya, mencari alamat file media aslinya,
lalu mengunduhnya ke galeri/pemutar musik. Tanpa iklan, tanpa login,
tanpa tracking. Scraping langsung selalu dicoba dulu; khusus TikTok,
kalau jalur langsung gagal ada **cadangan via server pihak ketiga
(TikWM)** kayak Mori — itu pilihan pemilik aplikasi, dan bisa dimatikan
lewat saklar di layar utama (lihat bagian Privasi).

Ini aplikasi orisinal yang terinspirasi fitur Mori. Bukan Mori, dan tidak
ada kode Mori di sini. Untuk YouTube, pakai NataDL (berbasis yt-dlp) —
YouTube tidak bisa di-scrape langsung tanpa pihak ketiga.

- Package: `com.nata.scraper`, versi 1.1.0 (versionCode 4)
- minSdk 26 (Android 8), targetSdk 34, APK universal (murni Java,
  tanpa native library, ukuran ±53 KB)
- UI Bahasa Indonesia, tema gelap
- Tanpa dependensi eksternal: hanya framework Android + `org.json` bawaan

## Platform yang didukung

Berdasarkan uji scraping langsung tanpa login/API key/pihak ketiga
(18 Desember 2026):

| Platform | Jalur | Catatan |
|---|---|---|
| TikTok | JSON rehydration halaman video, multi-strategi | Link pendek `vt.tiktok.com` dicoba lewat URL asli lalu URL kanonis UA mobile lebih dulu (desktop kena halaman challenge di HP), pemanasan cookie, dan varian lain sebagai cadangan; parser membaca jalur desktop `webapp.video-detail` dan jalur mobile/reflow `webapp.reflow.video.detail`; pilihan varian bitrate + standar; watermark belum terverifikasi, jadi tidak diklaim tanpa watermark |
| X/Twitter | Endpoint sindikasi embed | Varian MP4 per bitrate, foto ukuran asli |
| Facebook | Embed plugin (`hd_src`/`sd_src`) | Hanya video publik; reels/story/privat biasanya butuh login |
| Pinterest | og tags + varian pinimg | Foto sampai varian terbesar yang ada (1200x); `/originals/` hanya kalau terbukti hidup |
| Reddit | JSON publik / embed → v.redd.it | Video HLS per resolusi, foto & galeri |
| SoundCloud | api-v2 + client_id dinamis | Progressive/HLS; track Go+ mungkin hanya preview; playlist belum didukung |
| Instagram | Embed/og tags | **Beta**: sering kena login wall, error ditampilkan apa adanya |

Sengaja **tidak** didukung: YouTube, Spotify, Apple Music, Threads —
tanpa pihak ketiga tidak terbukti bisa. Link YouTube diarahkan ke NataDL.

## Fitur

1. **Input link** — kolom tempel + tombol Tempel (clipboard otomatis
   terisi kalau berisi link), tombol Analisis. Dari aplikasi lain:
   **Share → NataScrape** langsung menganalisis.
2. **Analisis** — judul, penulis, durasi, thumbnail, dan pilihan
   kualitas/format yang benar-benar ditemukan di halaman (tidak
   mengarang pilihan).
3. **Download** — progress persen + ukuran, tombol Batal, foreground
   service + notifikasi progress (ada tombol Batal di notifikasi)
   supaya download lanjut saat aplikasi di-background/layar mati.
   Izin notifikasi ditolak pun download tetap jalan.
4. **HLS** (SoundCloud, Reddit) — playlist + segmen diunduh lalu
   digabung jadi satu file, termasuk playlist varian (resolusi bisa
   dipilih untuk Reddit), init segment, byte-range, dan enkripsi
   AES-128. Metode kunci lain ditolak dengan error jelas.
5. **Penyimpanan** — video ke `Movies/NataScrape`, audio ke
   `Music/NataScrape`, foto ke `Pictures/NataScrape` (MediaStore di
   Android 10+, tanpa izin storage). Nama file aman, duplikat otomatis
   diberi nomor.
6. **Riwayat** — daftar download selesai (judul, platform, format,
   tanggal, lokasi), ketuk untuk membuka file, tombol hapus riwayat.
7. **Cadangan pihak ketiga (TikTok)** — kalau scraping langsung TikTok
   gagal, aplikasi mencoba API publik TikWM dan melabeli hasilnya
   "via server pihak ketiga (TikWM)". Saklar di layar utama bisa
   mematikannya (default nyala).
8. **Salin log** — kalau scraper patah, tombol ini menyalin log
   (platform, URL tersensor, tahap gagal, status HTTP) untuk dilaporkan.

## Cara pakai

1. Install `NataScrape-v1.1.0.apk` (izinkan "install aplikasi tidak
   dikenal" untuk aplikasi Files/browser yang dipakai membuka APK).
2. Copy link video/foto/lagu, buka NataScrape (link otomatis terisi)
   atau Share → NataScrape.
3. Tekan **Analisis**, pilih kualitas/format, tekan **Download**.
4. Boleh pindah aplikasi / matikan layar; progress ada di notifikasi.
5. Hasilnya ada di galeri (video/foto) atau pemutar musik (audio),
   folder `NataScrape`.

## Cara build

Prasyarat: JDK 17 dan Android SDK platform 34 + build-tools 34.0.0.

```bash
# Build manual (aapt2 + javac + d8 + zipalign + apksigner)
KEYSTORE_PASSWORD='password-keystore-kamu' ./build.sh

# Atau Gradle di mesin normal
KEYSTORE_PASSWORD='password-keystore-kamu' ./build.sh --gradle
```

Kalau file `natascrape-release.keystore` belum ada, build manual
membuatnya. Keystore dan password **tidak boleh** masuk repo
(sudah di-`.gitignore`); simpan baik-baik supaya APK update bisa
menimpa versi lama tanpa uninstall.

## Batasan jujur

- **Scraper bisa patah** saat platform mengubah HTML/endpoint-nya.
  Itu sifat scraping; perbaikannya lewat rilis APK baru. Tombol
  Salin log membantu melaporkan error-nya.
- **Login wall / wilayah**: sebagian konten Instagram/Facebook/X/
  SoundCloud tetap gagal tanpa akun (privat, story, batas umur,
  region lock, Go+).
- **Tes HP fisik masih terbatas**: v1.0 dites di Galaxy A56 dan link
  pendek TikTok (`vt.tiktok.com`) gagal karena TikTok memberi halaman
  challenge kecil ke aplikasi. Log v1.0.1 menunjukkan UA mobile
  sebenarnya dapat halaman penuh, tapi parser hanya membaca jalur
  JSON desktop (`webapp.video-detail`) padahal halaman mobile memakai
  jalur reflow (`webapp.reflow.video.detail`) — v1.0.2 membaca
  keduanya dan mendahulukan strategi mobile, tapi baru terbukti
  setelah link TikTok dicoba lagi di HP. Hasil gabungan segmen HLS
  (terutama video Reddit `.ts`) juga perlu dites pemutarannya di
  galeri.
- TikTok: pilihan file dilabeli apa adanya (resolusi, bitrate Mbps,
  codec, ukuran); **tidak diklaim tanpa watermark** karena belum
  terverifikasi visual. Label "diklaim tanpa watermark oleh TikWM"
  adalah klaim layanan itu, bukan jaminan aplikasi ini.
- Satu download dalam satu waktu, belum ada antrean/jadwal/playlist.

## Privasi

Tidak ada server NataScrape, tidak ada analytics/tracking, tidak ada
akun. Riwayat download disimpan lokal di aplikasi.

Satu pengecualian, atas pilihan pemilik aplikasi (18 Desember 2026,
setelah dijelaskan konsekuensinya): **cadangan pihak ketiga TikTok via
TikWM** (`www.tikwm.com/api`). Jalur ini hanya dipakai kalau scraping
langsung TikTok gagal. Saat dipakai, **link TikTok yang kamu analisis
dan alamat IP HP kamu terkirim ke server TikWM**, sama seperti Mori
mengirim link ke layanan downloader pihak ketiga. Hasilnya dilabeli
jelas di aplikasi dan log. Matikan saklar "Cadangan pihak ketiga
(TikWM)" di layar utama kalau tidak mau — aplikasi kembali murni
scraping langsung. Platform lain tidak pernah memakai pihak ketiga;
Instagram tidak punya jalur pihak ketiga di aplikasi ini karena
kandidat layanannya (SnapInsta/FastDL/InDown/Cobalt) tidak terbukti
bisa dipakai tanpa login/API key saat diuji.

## Kontributor

- **Nata** ([@Nataslamet](https://github.com/Nataslamet)) — pemilik repo,
  ide, pengujian di HP, dan keputusan fitur.
- **Muse** — asisten AI dari Meta yang membantu riset jalur scraping,
  menulis kode, membangun APK, dan menyiapkan rilis ini bareng Nata.
  Muse tidak punya akun GitHub sendiri, jadi namanya dicatat di sini
  sebagai kredit, bukan sebagai akun kontributor GitHub.

## Lisensi & atribusi

Kode NataScrape orisinal, dilisensikan **GPL-3.0** (lihat `LICENSE`).
Jalur scraping per platform dipilih berdasarkan riset mandiri
(uji langsung tanpa login/API key/pihak ketiga, Desember 2026);
Mori (coflyn/Mori, GPL-3.0) hanya referensi fitur — tidak ada kode
Mori yang disalin. Sejak v1.1.0 NataScrape punya satu jalur cadangan
pihak ketiga (TikWM untuk TikTok) meniru cara Mori, atas pilihan
pemilik aplikasi; implementasinya orisinal dan bisa dimatikan.

Unduh hanya konten yang kamu punya hak untuk menyimpannya, dan patuhi
ketentuan layanan tiap platform.
