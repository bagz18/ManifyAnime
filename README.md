# Manify Anime

Aplikasi Android native dengan Kotlin dan Java. Versi 0.2.0 menggunakan paket `com.zax.manifyanime`, mendukung Android 8.0 ke atas, dan menargetkan API 35.

Kode aplikasi ada di `app/src/`. Layanan akun, katalog, dan streaming memakai backend terpisah. Lihat `AUDIT.md` untuk catatan pengujian dan batasannya.

## Build dengan Termux

Ekstrak proyek ke direktori baru di bawah `$HOME` Termux. Buka direktori yang berisi `build.sh`. Siapkan koneksi internet untuk mengunduh dependensi.

```sh
pkg update
pkg install curl unzip nodejs
bash bootstrap.sh
bash build.sh
bash verify.sh
bash tests/run.sh
```

Hasil build tersimpan di `output/Manify-Anime.apk`. Skrip verifikasi memeriksa paket, aset, izin, dan tanda tangan APK. Pengujian interaksi tetap memerlukan perangkat Android.

Build pertama membuat kunci lokal di `signing/`. Simpan cadangannya secara privat. Pembaruan instalasi lama membutuhkan kunci penandatanganan yang sama. Arsip ini tidak memuat kunci rilis.

Lisensi font Plus Jakarta Sans tersedia di `app/assets/OFL.txt`.
