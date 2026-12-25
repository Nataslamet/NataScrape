# NataScrape

Downloader Android berbasis **scraping langsung di HP** — tempel/share link,
aplikasi membaca halaman platform-nya, mencari alamat file media aslinya,
lalu mengunduhnya ke galeri/pemutar musik. Tanpa iklan, tanpa login,
tanpa tracking **oleh NataScrape** (cadangan pihak ketiga di bawah
adalah pengecualian yang dijelaskan terbuka). Scraping langsung
selalu dicoba dulu; kalau gagal ada
**rantai cadangan via server pihak ketiga** kayak Mori (TikTok:
TikWM → FreeAPI → Cobalt publik → SSSTik; Instagram: FastDL → InDown →
Cobalt publik; Facebook: SaveReelsFast → Cobalt → SnapSave;
X: FxTwitter → Cobalt → TVD → Tweeload → SaveTWT; Reddit: RapidSave) — itu pilihan pemilik
aplikasi, dan bisa dimatikan lewat saklar di Pengaturan (lihat
bagian Privasi).

Ini aplikasi orisinal yang terinspirasi fitur Mori. Bukan Mori, dan tidak
ada kode Mori di sini. Sejak v1.4.0 daftar jalurnya juga terinspirasi
library [coflyn/scrapr](https://github.com/coflyn/scrapr) (MIT) atas
permintaan pemilik aplikasi: endpoint publiknya dipelajari lalu
diimplementasikan ulang secara orisinal di Java, bukan menyalin kode
Node-nya. Untuk video YouTube, pakai NataDL (berbasis yt-dlp);
NataScrape hanya menyediakan YouTube **audio saja** via pihak ketiga.

- Package: `com.nata.scraper`, versi 1.9.1 (versionCode 34)
- minSdk 26 (Android 8), targetSdk 34, APK universal (murni Java,
  tanpa native library, ukuran 194.069 byte / ±190 KB)
- **Download:** [GitHub Releases](https://github.com/Nataslamet/NataScrape/releases)
  — SHA-256 + fingerprint sertifikat ada di catatan tiap rilis dan
  [SECURITY.md](SECURITY.md); privasi di [PRIVACY.md](PRIVACY.md)
- UI Bahasa Indonesia, tema Terang/Gelap/Ikuti sistem, gaya
  Material You ungu (v1.9.0): aksen dinamis mengikuti wallpaper
  di Android 12+ tanpa AndroidX, fallback ungu lembut
- Tanpa dependensi eksternal: hanya framework Android + `org.json` bawaan

## Platform yang didukung

Total **21 platform**. Berdasarkan uji dari komputer riset 18 Desember
2026 (satu link publik per metode, media hanya dicek Range/HEAD),
lalu 14 platform baru v1.4.0 dites langsung di Galaxy A56 pada malam
18 Desember 2026 dan semuanya berhasil (14/14). Jalur langsung dicoba dulu
bila ada; jalur pihak ketiga hanya jalan bila saklarnya nyala dan
hasilnya dilabeli nama layanannya:

| Platform | Jalur | Catatan |
|---|---|---|
| TikTok | JSON rehydration halaman video, multi-strategi | Link pendek `vt.tiktok.com` dicoba lewat URL asli lalu URL kanonis UA mobile lebih dulu (desktop kena halaman challenge di HP), pemanasan cookie, dan varian lain sebagai cadangan; parser membaca jalur desktop `webapp.video-detail` dan jalur mobile/reflow `webapp.reflow.video.detail`; pilihan varian bitrate + standar; watermark belum terverifikasi, jadi tidak diklaim tanpa watermark |
| X/Twitter | Endpoint sindikasi embed | Varian MP4 per bitrate, foto ukuran asli |
| Facebook | Embed plugin (`hd_src`/`sd_src`) | Hanya video publik; reels/story/privat biasanya butuh login |
| Pinterest | og tags + varian pinimg | Foto sampai varian terbesar yang ada (1200x); `/originals/` hanya kalau terbukti hidup |
| Reddit | JSON publik / embed → v.redd.it | Video HLS per resolusi, foto & galeri |
| SoundCloud | api-v2 + client_id dinamis | Progressive/HLS; track Go+ mungkin hanya preview; playlist belum didukung |
| Instagram | Embed/og tags, cadangan FastDL → InDown → Cobalt publik | **Beta** jalur langsung (sering shell login kosong); kalau gagal dan saklar nyala, dicoba lewat FastDL (`fastdl.to`), InDown (`indown.net`) — dua server yang dipakai Mori — lalu instance Cobalt publik |

| Threads | Threadster (pihak ketiga) | Butuh saklar pihak ketiga; token tautan kedaluwarsa, segera unduh |
| Spotify | Spotisaver (pihak ketiga) | Track/album/playlist; unduhan POST bertanda tangan, klaim 320kbps dari layanan belum terverifikasi; segera unduh |
| Bandcamp | Langsung `data-tralbum` + BandcampDownloader (pihak ketiga) | Langsung hanya stream preview MP3 128kbps; pihak ketiga memberi MP3 320kbps bila tersedia |
| Bilibili | API view + playurl langsung | Tanpa login kualitas bisa turun (mis. diminta 1080p, diberi 720p); label mengikuti kualitas nyata |
| Douyin | SSR `window._ROUTER_DATA` langsung | Tanpa WAF solver; bila kena WAF challenge, gagal jujur |
| RedNote/Xiaohongshu | State awal halaman + og:video langsung | Foto/video publik; link pendek xhslink dicoba juga |
| Pixiv | Ajax/oEmbed + proxy pixiv.re (pihak ketiga bila perlu) | Ajax bisa kena Cloudflare; proxy hanya dipakai bila jalur langsung gagal dan saklar nyala |
| TeraBox | Sechno (pihak ketiga) | Butuh saklar pihak ketiga; menampilkan maks. 60 file pertama |
| MediaFire, Sfile, Pixeldrain, Catbox, Google Drive | Resolver langsung | File publik; file besar/kuota/privat bisa tetap gagal; hasil file masuk folder Downloads |
| YouTube | YTMP3.gg/Convert1s (pihak ketiga) | **Audio saja MP3 128kbps**; untuk video/kualitas penuh pakai NataDL |

Sengaja **tidak** didukung: Apple Music — satu-satunya jalur dari
scrapr (AplMate) memakai bypass Turnstile, jadi tidak dipasang.
Metode lain yang butuh bypass captcha/Turnstile/headless browser
juga dilewati (mis. Spotify Spotmate/SoundLoaders/SpotiDown,
TikTok SnapTik/PinDown challenge, SoundCloud KlickAud verify,
Krakenfiles Turnstile). Bilibili.tv juga belum didukung.

## Fitur

1. **Input link** — kolom tempel + tombol Tempel, tombol Analisis.
   Sejak v1.7.0 link platform didukung di clipboard ditawari lewat
   banner "Analisis link dari clipboard" saat aplikasi dibuka
   (tidak auto-analisis, link sama tidak ditawari dua kali). Dari aplikasi lain:
   **Share → NataScrape** dari TikTok/aplikasi lain: NataScrape
   muncul di share sheet Android, link diekstrak dari teks share
   (judul + link), langsung tertempel dan dianalisis otomatis
   (banyak link masuk antrean); share berikutnya saat aplikasi
   sudah terbuka tetap masuk, dan recreate tidak menganalisis
   ulang.
2. **Analisis** — judul, penulis, durasi, thumbnail, dan pilihan
   kualitas/format yang benar-benar ditemukan di halaman (tidak
   mengarang pilihan). Tombol Analisis memberi umpan balik jelas:
   ripple saat ditekan, teks berubah jadi "Menganalisis…" plus
   spinner kecil dan nonaktif selama analisis (tombol Download /
   Unduh semua foto juga berubah jadi "Mengunduh…" saat berjalan).
3. **Download** — progress persen + ukuran, tombol Batal, foreground
   service + notifikasi progress (ada tombol Batal di notifikasi)
   supaya download lanjut saat aplikasi di-background/layar mati.
   Izin notifikasi ditolak pun download tetap jalan. Untuk
   carousel/slide foto ada tombol **Unduh semua foto (N)**: semua
   foto diunduh berurutan ke `Pictures/NataScrape` dengan nama
   berurutan (`username_judul_1_NataScrape.jpg`, `username_judul_2_NataScrape.jpg`, dst), progres per foto
   plus ringkasan sukses/gagal; satu foto gagal tidak menghentikan
   sisanya. Thumbnail di kartu hasil mengikuti foto yang dipilih,
   dan label foto menyertakan ukuran file bila terdeteksi dari
   header server.
4. **HLS** (SoundCloud, Reddit) — playlist + segmen diunduh lalu
   digabung jadi satu file, termasuk playlist varian (resolusi bisa
   dipilih untuk Reddit), init segment, byte-range, dan enkripsi
   AES-128. Metode kunci lain ditolak dengan error jelas.
5. **Penyimpanan** — video ke `Movies/NataScrape`, audio ke
   `Music/NataScrape`, foto ke `Pictures/NataScrape` (MediaStore di
   Android 10+, tanpa izin storage). Nama file diawali username
   pembuatnya dan diakhiri `_NataScrape`: `username_judul_NataScrape.ext`
   (unduh semua foto berurutan `username_judul_1_NataScrape.jpg`,
   `_2_NataScrape.jpg`, dst; username disanitasi, panjang total
   dibatasi, dan akhiran tidak pernah terpotong; kalau username tidak
   diketahui, nama file `judul_NataScrape.ext`). Duplikat otomatis
   diberi nomor.
6. **Riwayat Link + Riwayat Download** — link yang pernah dianalisis
   (berhasil/gagal) tersimpan persisten (platform, judul/username,
   waktu); ketuk untuk mengisi ulang kolom link dan langsung
   menganalisis, tombol ✕ menghapus per item, "Hapus semua"
   membersihkan. Riwayat download selesai (judul, platform, format,
   tanggal, lokasi) tetap terpisah; ketuk untuk membuka file.
7. **Cadangan pihak ketiga berantai** — kalau scraping langsung
   gagal, aplikasi mencoba layanan pihak ketiga yang terbukti
   (TikTok: TikWM → FreeAPI → Cobalt publik → SSSTik; Instagram:
   FastDL → InDown → Cobalt publik; Facebook: SaveReelsFast →
   Cobalt → SnapSave; X: FxTwitter → Cobalt → TVD → Tweeload → SaveTWT; Reddit:
   RapidSave)
   dan melabeli hasilnya dengan layanan yang dipakai. Saklar di
   Pengaturan bisa mematikannya (default nyala).
8. **Slideshow foto TikTok** — post foto/slide TikTok (termasuk
   "foto live") tidak menyediakan video gerak asli lewat jalur
   publik mana pun yang terbukti (halaman web kosong untuk post
   foto; TikWM/FreeAPI/TikTokio hanya memberi foto + audio, dan
   tombol "Render Video" server mereka pun menggabungkan foto +
   audio). Jadi untuk slide banyak foto ada pilihan **Slideshow
   foto + audio (MP4 dibuat di HP, bukan foto live ori)**: tiap
   foto tampil 3 detik digabung audio di perangkat.
9. **Antrean banyak link** — tempel beberapa link sekaligus (satu
   per baris/spasi) lalu tekan Analisis: semuanya dianalisis +
   diunduh berurutan dengan kualitas tertinggi yang tersedia per
   link (carousel foto diunduh semua), progres per link + keseluruhan,
   satu link gagal tidak menghentikan sisanya, ada tombol Batalkan
   antrean dan ringkasan akhir. Riwayat link + download tetap tercatat.
10. **Cek update** — tombol Cek update membandingkan versi terpasang
    dengan rilis terbaru GitHub `Nataslamet/NataScrape`; cek otomatis
    paling sering sekali sehari saat aplikasi dibuka dan diam saja
    bila gagal. Bila ada versi baru, muncul tombol Unduh update.
11. **Bagikan hasil** — setelah unduhan selesai ada tombol Bagikan
    hasil (satu file atau banyak file sekaligus) ke aplikasi lain.
12. **Folder simpan bisa diganti** — nama subfolder di
    Movies/Music/Pictures bisa diubah di pengaturan (default
    `NataScrape`, nama divalidasi aman).
13. **Audio saja** — hasil video Instagram/Facebook/X/Threads/Bilibili/Douyin/RedNote/Pinterest punya
    pilihan **Audio saja (M4A, diekstrak dari video di HP)**: trek
    audio diekstrak tanpa transcode. Hanya bisa bila codec-nya AAC
    dan videonya memang punya trek audio; selain itu error-nya jujur.
14. **Preview sebelum unduh + layar penuh (v1.6.4)** — tombol
    Preview pilihan ini memutar video hasil analisis di kartu hasil
    dengan tinggi mengikuti rasio video (portrait jadi tinggi,
    dibatasi 520dp; bila URL/codec-nya bisa diputar;
    HLS/komposit/audio tidak bisa di-preview, pesannya jujur).
    Tombol **Layar penuh** membuka video memenuhi layar dengan
    kontrol Putar/Jeda, seek, waktu, dan tombol Tutup; orientasi
    mengikuti video (portrait/landscape), ketuk video untuk
    tampil/sembunyi kontrol. Foto dibuka layar penuh dan bisa
    **cubit zoom** 1-5x, ketuk dua kali untuk perbesar, geser saat
    zoom (ketuk thumbnail juga bisa). Header/cookie sesi analisis
    tetap dibawa ke preview video. Preview berhenti bersih saat
    ditutup, ganti pilihan/hasil, pindah tab, atau aplikasi
    di-background. Preview gagal tidak menghalangi unduhan.
15. **Kompres video hasil unduhan** — setelah unduh video, ada tombol
    Kompres hasil ke 720p/480p: transcode H.264 di HP (progres, bisa
    dibatalkan, watchdog anti-stuck), hasil file terpisah berlabel
    `_720p`/`_480p`, file asli tidak dihapus. Video sangat panjang
    bisa berat karena sampel hasil ditampung di memori sebelum mux.
16. **Tampilan + ikon baru (v1.5.0)** — ikon adaptive baru (termasuk
    monochrome/themed icon), tombol utama gradasi ungu-biru, kartu
    lebih membulat, tetap Java native tanpa library.
17. **UI overhaul (v1.6.0)** — gaya Mori + YTDLnis: navigasi bawah
    Beranda/Riwayat/Pengaturan, grid kartu 21 platform di Beranda
    (ikon inisial generik, bukan logo resmi), tombol tempel/hapus
    di kolom tautan, Pengaturan berkategori (Umum/Unduhan/Tentang),
    riwayat pindah ke tab sendiri. Tetap Java native tanpa library.
18. **Cek update anti-stuck (v1.6.1)** — cek rilis GitHub dengan
    timeout pendek (total maks 15 detik), hasil akhir selalu tampil
    (sudah terbaru / ada versi baru + tombol Unduh update / gagal +
    sebab + tombol Coba lagi). Cadangan redirect `releases/latest`
    bila API GitHub gagal/rate limit.
19. **Update di dalam aplikasi (v1.6.2, jalur install diperbaiki
    v1.7.1)** — tombol Unduh update mengunduh APK rilis GitHub di
    dalam aplikasi (progres + batal, cache internal), memverifikasi
    ukuran/magic ZIP/package name/versi, lalu menyalinnya ke folder
    **Download** publik dan membuka daftar Unduhan/File HP: ketuk
    `NataScrape-vX.Y.Z.apk` di sana untuk install. Aplikasi
    **tidak mendeklarasikan izin `REQUEST_INSTALL_PACKAGES`**
    (dicabut v1.6.3 karena memicu Play Protect "Aplikasi
    berbahaya diblokir" di Galaxy A56). Konsekuensinya NataScrape
    tidak muncul di daftar "install aplikasi tidak dikenal",
    jadi installer yang dibuka langsung dari NataScrape buntu
    (terbukti di HP pemilik 19 Des 2026) — makanya sumber install
    digeser ke aplikasi Unduhan/File bawaan HP, yang memang ada
    di daftar itu; aktifkan izinnya untuk aplikasi File/Unduhan
    sekali bila diminta. Unduh lewat browser tetap ada sebagai
    cadangan. Play Protect tetap bisa minta scan manual; hilang
    total hanya lewat Play Store.
20. **Tema Terang/Gelap/Ikuti sistem (v1.7.0)** — pilihan di
    Pengaturan → Umum; default mengikuti tema HP, semua layar
    (Beranda/Riwayat/Pengaturan/dialog) konsisten.
21. **Banner clipboard (v1.7.0)** — buka aplikasi dengan link
    platform didukung di clipboard: muncul banner tawaran analisis
    (tombol Analisis / tutup), bukan auto-analisis diam-diam dan
    link yang sama tidak ditawari berulang.
22. **Unduh dari profil (v1.7.0)** — tempel link profil
    TikTok/Instagram lalu Analisis: muncul dialog centang postingan
    terbaru, unduh terpilih atau semua antre kualitas terbaik.
    TikTok direct lewat halaman embed profil (terbukti VM 19 Des
    2026: 10 video terbaru + cover, media Range 206; maks 10,
    tanpa pagination). Instagram direct memblokir daftar profil
    tanpa login (HTTP 429 dari VM), jadi IG profil lewat
    FastDL → InDown di belakang saklar pihak ketiga (terbukti:
    22 media, Range 206; tanpa caption/tanggal/shortcode, media
    diunduh langsung). Akun privat/kecil belum terbukti.
23. **Jadwal unduh malam (v1.7.0)** — isi link, tombol Jadwalkan
    unduh, pilih jam: antrean jalan sendiri pada jam itu
    (AlarmManager hemat baterai, bisa bergeser beberapa menit),
    notifikasi saat mulai dan selesai, bisa dibatalkan, dan jadwal
    dipasang ulang setelah HP restart. Bila aplikasi lagi sibuk,
    jadwal digeser 10 menit.
24. **Ekstrak audio batch (v1.7.0)** — di Riwayat Download centang
    beberapa video hasil unduhan, tombol Ekstrak audio terpilih:
    trek AAC diekstrak jadi M4A berurutan ke `Music/NataScrape`,
    progres + ringkasan, satu gagal tidak menghentikan sisanya.
25. **Widget layar utama (v1.7.0)** — widget NataScrape dengan
    tombol Tempel & Analisis (membuka aplikasi dan menganalisis
    link clipboard; banyak link masuk antrean) dan Buka aplikasi.
26. **Animasi premium (v1.8.0)** — transisi antar tab fade/slide,
    kartu hasil muncul membal, tombol membal saat ditekan, progres
    unduhan bergerak halus, kartu platform masuk bergantian
    (stagger), checkmark sukses digambar, shimmer saat analisis,
    dialog muncul membal. Semua native Android animation tanpa
    library, durasi pendek, hormati tema terang/gelap. Animasi
    native tidak membuat APK jadi besar — ukuran tetap ±174 KB,
    tidak ada file penggelembung.
27. **Riwayat lebih berguna (v1.8.0)** — cari judul/platform,
    filter Semua/Video/Foto/Audio/File, urutkan
    Terbaru/Terlama/Judul A-Z/Platform, thumbnail besar per file
    (ketuk baris untuk membuka file), ukuran file tercatat, dan
    statistik unduhan (total file, total ukuran, platform
    tersering) di Riwayat + Pengaturan → Unduhan. Riwayat lama
    yang ukurannya belum tercatat ditandai apa adanya di statistik.
28. **Hemat kuota (v1.8.0)** — saklar di Pengaturan → Unduhan
    (default nyala): sebelum mengunduh file di atas 50 MB yang
    ukurannya diketahui saat memakai data seluler, aplikasi
    meminta konfirmasi dulu. Berlaku untuk unduhan tunggal dan
    unduh semua foto; antrean/profil/jadwal tidak diperingatkan.
29. **Ganti tema langsung + animasi lebih halus (v1.8.1)** — tombol
    matahari/bulan outline di header Beranda: sekali ketuk langsung
    Terang <-> Gelap (ikon berputar, layar fade silang), tidak perlu
    masuk Pengaturan dulu. Bila pilihan sekarang Ikuti sistem,
    ketukan pertama menetapkan kebalikan tema efektif sekarang;
    pilihan tersimpan dan sinkron dengan radio Terang/Gelap/Ikuti
    sistem di Pengaturan. Animasi ditingkatkan: interpolator halus
    konsisten, crossfade antar tab, shared-element-like saat buka
    preview (thumbnail membesar, dialog tumbuh), ripple + elevasi
    kartu/tombol utama, baris riwayat masuk bergantian, angka
    statistik count-up. Tetap native tanpa library, ukuran apa
    adanya.
30. **Perbaikan bug tema/animasi (v1.8.2)** — dari video tes Nata
    di Galaxy A56: tombol tema Beranda macet setelah ke Terang,
    radio tema Pengaturan tampil dua terpilih, ghosting/overlap
    antar tab, tombol header jadi pil raksasa, statistik
    "6 file total 0 B". Akar masalahnya transisi crossfade yang
    membiarkan halaman lama terlihat + menelan sentuhan, fade
    decor saat recreate, state radio lama yang dipulihkan
    Android, dan minWidth bawaan tombol header. Sekarang:
    halaman lama langsung hilang, recreate tema bersih tanpa
    fade decor, radio tidak menyimpan state dan tepat satu
    terpilih, ikon header tetap 44dp rapi, tab + link terakhir
    dipertahankan setelah ganti tema, statistik riwayat lama
    tampil "ukuran belum tercatat" bukan "0 B".
31. **Salin log** — kalau scraper patah, tombol ini menyalin log
   (platform, URL tersensor, tahap gagal, status HTTP) untuk dilaporkan.
32. **Mode tanpa riwayat (v1.8.3)** — saklar di Pengaturan →
    Unduhan: saat aktif, unduhan baru tidak masuk Riwayat
    Download/statistik dan link yang dianalisis tidak masuk
    Riwayat Link; banner di Beranda menandai mode ini aktif.
    Riwayat lama tidak dihapus, file hasil unduhan tetap
    tersimpan seperti biasa, dan unduhan yang sedang jalan
    mengikuti keadaan saklar saat unduhan itu dimulai.

33. **UI Material You ungu (v1.9.0)** — gaya contoh 1 pilihan
    Nata: header logo N gradasi + judul dua warna, tombol tema/
    riwayat lingkaran, chip Tempel di dalam kolom tautan,
    tombol Analisis selebar layar, thumbnail hasil gede sudut
    bulat, pilihan kualitas jadi chip-chip kecil yang bisa
    diketuk (label + ukuran, terpilih beraksen + centang,
    preview kartu mengikuti chip) menggantikan radio list
    panjang, tab aktif jadi pil aksen. Aksen
    mengikuti wallpaper (dynamic color Android 12+ lewat
    `android.R.color.system_*`, tanpa AndroidX); di bawahnya
    fallback ungu lembut. Semua fungsi lama dipertahankan.
34. **Grid Platform berikon + kelompok IG (v1.9.1)** — judul
    "Platform", grid 4 kolom, ikon 21 platform digambar
    sendiri di Canvas menyerupai logo tiap layanan (bukan
    aset unduhan). Khusus Instagram pilihan dipisah section
    Foto & thumbnail dan Video, sumber ditulis sekali;
    TikTok/platform lain satu aliran. Keterangan watermark
    TikTok jujur per jalur (klaim TikWM/SSSTik dilabeli
    klaim, jalur langsung/FreeAPI/Cobalt belum terverifikasi).

## Cara pakai

1. Install `NataScrape-v1.8.3.apk` dari [Releases](https://github.com/Nataslamet/NataScrape/releases) (izinkan "install aplikasi tidak
   dikenal" untuk aplikasi Files/browser yang dipakai membuka APK).
2. Copy link video/foto/lagu, buka NataScrape lalu ketuk Analisis
   pada banner clipboard, atau Share → NataScrape, atau widget
   Tempel & Analisis di layar utama.
3. Tekan **Analisis**, pilih kualitas/format, tekan **Unduh Sekarang**.
4. Boleh pindah aplikasi / matikan layar; progress ada di notifikasi.
5. Hasilnya ada di galeri (video/foto) atau pemutar musik (audio),
   folder `NataScrape` (atau folder pilihanmu).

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
- **Status tes HP fisik**: v1.8.2 sudah dites di Galaxy A56
  (22 Desember 2026), termasuk tombol tema Beranda dan transisi
  tab hasil perbaikan v1.8.2. v1.8.3 (mode tanpa riwayat +
  `allowBackup=false`) baru lulus build + tes JVM dari komputer
  riset dan **menunggu tes di Galaxy A56** sebelum dirilis.
  Hasil gabungan segmen HLS (terutama video Reddit `.ts`) tetap
  layak dites pemutarannya di galeri tiap ada perubahan jalur HLS.
- TikTok post foto/foto live: video gerak asli foto live tidak
  tersedia dari jalur yang ada (halaman web post foto memberi
  statusCode 10231 tanpa data item; TikWM/FreeAPI hanya memberi
  foto diam + file audio layar hitam, yang sejak v1.1.5 tidak lagi
  ditawarkan sebagai "Video MP4"). Sebagai gantinya ada pilihan
  **Foto + audio (MP4 dibuat di HP)** — foto diam digabung audio
  jadi MP4 H.264/AAC di perangkat (MediaCodec/MediaMuxer, maks
  90 detik) — plus foto diam dan audio terpisah. Itu bukan foto
  live gerak, dan labelnya menyatakan begitu.
- TikTok: pilihan file dilabeli apa adanya (resolusi asli WxH —
  tidak pernah format "1280p" untuk portrait 720x1280 — bitrate
  Mbps, codec, ukuran); **tidak diklaim tanpa watermark** karena
  belum terverifikasi visual. TikWM tidak memberi dimensi, jadi
  pilihannya diurutkan/dilabeli dari ukuran file nyata (hdplay tidak
  selalu lebih besar dari play). Unduhan jalur langsung membawa
  cookie + User-Agent sesi analisis karena CDN TikTok memberi 403
  tanpa cookie itu (terbukti dari komputer riset); status HTTP
  unduhan dicatat di log.
- Antrean banyak link sudah ada, tapi unduhan tetap berurutan satu
  per satu; playlist SoundCloud belum didukung. Album/playlist
  Spotify dan album Bandcamp diantrekan per track.
- Jalur pihak ketiga bisa berubah/mati sewaktu-waktu dan tokennya
  kedaluwarsa; analisis lalu segera unduh.
- **Jalur update**: tanpa deklarasi `REQUEST_INSTALL_PACKAGES`,
  NataScrape tidak ada di daftar "install aplikasi tidak dikenal"
  (terbukti di Galaxy A56, 19 Des 2026), jadi sejak v1.7.1 APK
  update disalin ke folder Download untuk dibuka dari aplikasi
  Unduhan/File HP. Foto IG yang ditempeli lagu menjadi video
  **tidak masuk** (tidak diimplementasikan).
- **v1.4.0 sudah terbukti di HP**: 14 platform barunya dites di
  Galaxy A56 pada 18 Desember 2026 dan semuanya berhasil (14/14),
  termasuk Sfile, TeraBox, dan Pixeldrain. Jalur pihak ketiga tetap
  bisa berubah sewaktu-waktu, jadi hasil tes itu bukan jaminan
  selamanya.

## Privasi

Tidak ada server NataScrape, tidak ada analytics/tracking oleh
NataScrape, tidak ada akun. Riwayat download/link, jadwal, dan
pengaturan disimpan lokal di aplikasi dan sejak v1.8.3 tidak ikut
backup cloud/transfer perangkat (`allowBackup="false"`). Mode
tanpa riwayat (Pengaturan → Unduhan) menghentikan pencatatan
riwayat/statistik untuk unduhan dan link baru. Detail lengkap:
[PRIVACY.md](PRIVACY.md).

Satu pengecualian, atas pilihan pemilik aplikasi (18 Desember 2026,
setelah dijelaskan konsekuensinya): **rantai cadangan pihak ketiga**
kayak Mori. Jalur ini hanya dipakai kalau scraping langsung gagal,
dan hanya layanan yang terbukti dari komputer riset: TikWM dan
FreeAPI (sumbernya TikWM) dan SSSTik untuk TikTok, FastDL
(`fastdl.to`) dan InDown (`indown.net`) untuk Instagram, instance
Cobalt publik `co.otomir23.me` (TikTok/Instagram/Facebook/X),
SaveReelsFast dan SnapSave (Facebook), FxTwitter, TVD, Tweeload, dan SaveTWT (X),
RapidSave (Reddit), Threadster (Threads), Spotisaver (Spotify),
BandcampDownloader (Bandcamp), Sechno (TeraBox), YTMP3.gg/Convert1s
(YouTube audio), dan proxy Pixiv bila diperlukan. Beberapa platform
baru memang hanya bisa lewat pihak ketiga. Saat dipakai, **link yang kamu analisis
dan alamat IP HP kamu terkirim ke server layanan itu**. Hasilnya
dilabeli jelas di aplikasi dan log. Matikan saklar cadangan pihak
ketiga di Pengaturan kalau tidak mau — aplikasi kembali murni
scraping langsung. Instance Cobalt publik dijalankan komunitas,
bukan NataScrape; ketersediaannya tidak dijamin.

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
Mori yang disalin. Sejak v1.1.0 NataScrape punya jalur cadangan
pihak ketiga meniru cara Mori, atas pilihan pemilik aplikasi;
implementasinya orisinal dan bisa dimatikan.

Sejak v1.4.0, daftar metode tambahan terinspirasi
[coflyn/scrapr](https://github.com/coflyn/scrapr) yang berlisensi
**MIT** (© coflyn). Yang diambil hanya pengetahuan endpoint publik
dan perilaku layanannya; implementasi Java di repo ini ditulis
orisinal untuk NataScrape dan tidak menyalin kode Node scrapr.
Metode scrapr yang membutuhkan bypass captcha/Turnstile/headless
browser sengaja tidak dipasang.

Unduh hanya konten yang kamu punya hak untuk menyimpannya, dan patuhi
ketentuan layanan tiap platform.

## Metadata repo (dipasang manual saat rilis)

Deskripsi repo GitHub saat ini masih kosong; teks yang disarankan:

> Downloader Android ringan (±174 KB) berbasis scraping langsung:
> 21 platform (TikTok, Instagram, X, Facebook, Spotify, dll),
> tanpa iklan/login, cadangan pihak ketiga bisa dimatikan.

Topics yang disarankan: `android`, `downloader`, `video-downloader`,
`scraper`, `tiktok-downloader`, `instagram-downloader`, `java`,
`open-source`, `gpl-3.0`. Screenshot Beranda/Riwayat/Pengaturan
juga belum ada di repo dan layak ditambah saat rilis v1.8.3.
