# Manify Anime 0.2.0 · catatan perubahan dan audit

31 Desember 2026 WIB · com.zax.manifyanime · versionCode 2 · Android 8.0 atau lebih baru

## 1. Sistem dan alat build

Versi 0.1.0, sumber dan pratinjau WebView diarsipkan di versions/0.1.0. Halaman aplikasi baru menggunakan Kotlin dan Android Views. Bridge.java menangani HTTPS, OAuth, sesi dan pengambilan data media. Pembacaan sekali jalan dari penyimpanan WebView lama terbatas pada bookmark, penanda episode dan tema. Konten halaman utama tidak dimuat dari WebView. Gradle dan Rust tidak diperlukan untuk build Termux ini.

Gunakan ./bootstrap.sh untuk dependensi Termux aarch64, kemudian ./build.sh, ./verify.sh dan ./tests/run.sh. Pertahankan signing/manify.p12 dan signing/pass secara privat. Arsip sumber sengaja tidak berisi kunci. Build ulang tanpa pasangan berkas tersebut akan menggunakan sertifikat berbeda. SDK 35, JDK 17, Kotlin 2.5, D8, AAPT, zipalign dan apksigner digunakan. Peringatan Jansi terkait warna terminal, API Android yang deprecated serta kompatibilitas mode bahasa Kotlin 2.2 dicatat dalam log kompilasi.

## 2. Material, beranda dan navbar

Warna kertas dan tinta, aksen merah bata, huruf Plus Jakarta Sans, kartu sorotan di sebelah kalender dan Nonton Bareng. Gambar berasal dari backend saat aplikasi dijalankan. Tersedia tema gelap. Beranda memuat spotlight, lanjut menonton bila ada riwayat, anime baru diperbarui, genre, anime tamat, peringkat Level dan Donatur, chat global serta anime populer. Grid berisi minimal tiga poster per baris penuh. Spotlight menjadi elemen terpisah.

Wadah native menerapkan inset bilah sistem, area kamera, gestur wajib dan keyboard sebelum mengukur isi serta navigasi. Android lama menggunakan fitsSystemWindows. Navbar disembunyikan pada halaman pemutar dan edit. Lulus pengujian JVM terhadap fungsi Layout yang dikompilasi pada lebar 280–1080 dp, 18 kombinasi inset, serta 5 kasus logika waktu dan melanjutkan video. Ini pengujian matematika layout, bukan tangkapan layar dari Android. Periksa langsung di ponsel dengan mode tiga tombol dan gestur.

## 3. Alur tontonan

Beranda → detail anime dan daftar episode → halaman stream dan komentar. Daftar episode memiliki urutan naik atau turun, kelompok 30 episode dan penanda manual. VideoView native memakai sumber HTTPS, seek, jeda, layar penuh, pilihan kualitas dan percobaan sumber berikutnya bila gagal. Hasil bergantung pada format, codec dan ketersediaan penyedia. Aplikasi memakai aturan kunci tamu server. Progres dipertahankan lokal dan dikirim saat login pada interval putar serta ketika berhenti. Riwayat akun digabung berdasarkan episode dan waktu perubahan. Sinkronisasi gagal perlu diperiksa saat jaringan kembali. Belum ada antrean persisten untuk mengirim ulang progres gagal.

## 4. Akun dan sosial

Login memakai browser eksternal dan pengembalian ke com.zax.manifyanime://auth-callback. Kode sekali pakai diperiksa bersama verifier. Token sesi dilindungi Android Keystore. Profil memuat avatar, nama tampilan, @username, email Google hanya baca, tanggal lahir, anime unik, akumulasi progres dan EXP level berjalan. Angka durasi berasal dari jumlah progres tersimpan, tidak mengukur seluruh sesi menonton ulang. Email tidak dikirim dalam perubahan profil.

Komentar dipisah per episode dan mendukung spoiler serta suka. Chat global diperbarui berkala di halaman chat. Nonton Bareng mendukung daftar ruang, gabung lewat kode, kontrol host, sinkronisasi berkala dan keluar. Pembuatan ruang mengikuti hak Manify Plus di server. Peringkat Donatur dihitung berdasarkan referensi pembelian Plus yang berbeda. Sponsor berbayar dan bukti pembelian pribadi yang dicatat admin masuk hitungan. Hadiah yang diterima, pembayaran tertunda, pembelian kredit dan pemberian gratis staf tidak dihitung. Transaksi pribadi sebelum fitur ini yang tidak memiliki bukti di database memerlukan rekonsiliasi admin. Jangan memasukkan nomor rekening, email atau data sensitif sebagai referensi.

## 5. Audit backend

Pada salinan terpisah, TypeScript berhasil dikompilasi dan 91 tes lulus tanpa kegagalan atau tes dilewati. Cakupan tambahan meliputi pertukaran kode aplikasi lama dan baru, otorisasi media tamu, pertukaran media terenkripsi dengan data contoh dan pencegahan penghitungan transaksi ganda. Proses uji memakai skema terpisah dan akun fiktif. Pengujian HTTP untuk beranda, genre, kedua leaderboard, chat global, Watch Party, riwayat, jadwal dan profil berhasil. Perubahan nama, username dan tanggal lahir dibaca ulang dan email tetap sama. Tidak ada pembayaran, chat, komentar atau akun nyata yang dibuat untuk pengujian.

## 6. Batas verifikasi

Belum diuji langsung pada Android atau emulator. Login dengan akun Google pengguna, seluruh tampilan, keyboard, migrasi data lokal, video penyedia nyata, berpindah kualitas, pemutaran setelah berpindah aplikasi dan sinkronisasi dua perangkat perlu validasi perangkat. Pratinjau versi 0.1.0 tidak merepresentasikan versi ini. APK tidak didistribusikan lewat pembaruan publik.

## 7. Hasil akhir rilis

Kompilasi awal mendeteksi benturan nama properti Kotlin dengan View dan Activity. Nama tersebut diperbaiki. Peringatan metadata D8 diatasi dengan target bahasa dan metadata Kotlin 2.2 serta stdlib 2.2.21. Pengujian integrasi stream awal membaca hanya quality meski contoh sumber cadangan memakai resolution. Fixture diselaraskan dengan format penyedia dan pemeriksaan sekarang mengikuti urutan resolution lalu quality seperti aplikasi. Urutan 720p kemudian 360p lulus dengan data sintetis. Interoperabilitas Node dan JVM juga lulus menggunakan payload contoh.

Proses backend aktif telah diperbarui setelah tes. Respons publik untuk genre, kedua leaderboard, beranda, chat global, jadwal dan ruang nonton berhasil diakses dari Termux. Hanya proses backend yang di-restart.

APK 889422 byte. Integritas ZIP, zipalign, kelas native, aset, nama paket, versionCode 2 dan tanda tangan APK v2/v3 berhasil diperiksa. Sertifikat sama dengan v0.1.0. Hanya izin INTERNET yang diminta. Nilai SHA-256 APK adalah 462710e5e52461083be3d8531ce5a5d1f5801392de6edd5d4c03f9e1d4b3abb1.

File baru di Download bernama Manify-Anime-0.2.0.apk. File Manify-Anime.apk tanpa versi di Download tetap merupakan rilis 0.1.0. Pasang versi baru sebagai pembaruan tanpa mencopot aplikasi lama agar data lokal tetap tersedia untuk migrasi.
