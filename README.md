# Manify Anime

Aplikasi Android untuk menonton anime dengan subtitle Indonesia. Antarmukanya bento grid: tiap petak berukuran sesuai pentingnya, dan warna petak anime diambil dari posternya sendiri.

Versi 0.3.0 ditulis ulang dari nol dengan Kotlin, Jetpack Compose, dan Media3. Paketnya `com.zax.manifyanime`, untuk Android 8.0 ke atas. Akun, katalog, dan video dilayani backend terpisah.

## Yang bisa dilakukan

- **Menonton:** pindah sumber sendiri kalau satu gagal, ganti kualitas tanpa jeda, lanjut dari menit terakhir, episode berikutnya otomatis, layar penuh, dan kecepatan 0,5x sampai 2x. Video ikut ke halaman lain sebagai jendela kecil, dan melayang di luar aplikasi.
- **Isyarat di pemutar:** ketuk dua kali untuk maju atau mundur 10 detik, tahan untuk 2x, geser untuk mencari menit, kecerahan, dan volume.
- **Menemukan:** pencarian, genre, jadwal seminggu, peringkat, dan anime acak dari seluruh katalog.
- **Mengingat:** koleksi, riwayat, tanda sudah ditonton, dan unduhan di `Download/ManifyAnime`. Progres yang gagal terkirim disimpan dan dikirim ulang.
- **Bersama:** nonton bareng dengan kode ruang, komentar per episode dengan balasan dan reaksi, obrolan langsung, serta banner dan avatar bergerak untuk anggota Manify Plus.
- **Teman:** tambah lewat tag, kartu profil, afinitas, pesan pribadi, stiker buatan sendiri, sebut nama dengan @, dan tanda sedang mengetik.
- **Kabar:** notifikasi episode baru dari anime yang diikuti, dan pemberitahuan saat ada versi baru.
- **Aman:** laporkan komentar atau pesan, dan blokir orang yang mengganggu.

## Struktur

| Folder | Isi |
|---|---|
| `app/src/main/java/.../data` | Model, penyimpanan lokal, sesi login, jaringan, dan sinkronisasi |
| `app/src/main/java/.../ui` | Sistem desain, susunan petak (`Bento.kt`), dan semua halaman |
| `app/src/main/java/.../play` | Pemutar video dan nonton bareng |
| `app/src/test` | Tes logika di JVM |
| `app/src/androidTest` | Tes di Android sungguhan dengan server tiruan, sekaligus mengambil screenshot |

## Build

GitHub Actions membangun setiap push ke `main` dan `bento`, menjalankan tes, lalu membuka aplikasi di Android 11, 13, 14, 15, dan 16. Build rilisnya juga memutar tiga episode sungguhan dari server sungguhan (`scripts/play.sh`). Hasil dan screenshot ada di tab Actions.

Untuk membangun sendiri, gunakan JDK 21:

```sh
./gradlew assembleDebug testDebugUnitTest
```

APK rilis dari Actions sengaja **tidak ditandatangani**. Kunci rilis hanya ada di perangkat pemilik, dan `scripts/release.sh` menandatanganinya di sana. `scripts/backup-key.js` membuat salinan kunci yang terkunci kata sandi untuk disimpan di tempat lain.

## Lisensi pihak ketiga

Huruf Sofia Sans dan Sofia Sans Extra Condensed berlisensi SIL OFL 1.1, lihat `app/src/main/assets/OFL.txt`.
