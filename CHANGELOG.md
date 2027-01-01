# Catatan versi

## 0.3.1

- Video dari sebagian sumber tidak bisa diputar. Aplikasi mengaku sebagai Chrome di Windows, sesuai saran server, dan situs sumber menolaknya. Sekarang ponsel memakai identitasnya sendiri, dan saran server baru dicoba kalau sumbernya menolak.
- Sumber yang menolak langsung dilewati, tanpa menunggu tiga kali percobaan.
- Pesan gagal menyertakan kode, supaya penyebabnya mudah dicari.
- Pencarian dan komentar kadang macet di tampilan memuat walau server sudah menjawab.
- Tes otomatis kini memutar episode sungguhan dari server sungguhan.

## 0.3.0

Ditulis ulang dari nol. Dipasang langsung di atas 0.2.0: koleksi, riwayat, tanda sudah ditonton, tema, dan login ikut terbawa.

**Tampilan**
- Bento grid dengan warna dan lipatan pita dari logo, tema terang dan gelap, serta dua kolom di tablet.
- Warna petak anime dibaca dari posternya, selalu cukup gelap untuk teks putih.
- Poster terbang ke halaman anime dan kembali ke petaknya.

**Pemutar**
- Pindah sumber sendiri kalau satu gagal, dan lanjut sendiri setelah koneksi kembali.
- Layar penuh, layar mengambang, kunci layar, kecepatan, ukuran berkas di pilihan kualitas, dan tombol lewati 1:25.
- Ketuk dua kali, tahan, dan geser untuk mengatur menit, kecerahan, dan volume.
- Episode berikutnya otomatis, dan beranda menawarkan episode yang tepat untuk dilanjutkan.

**Lainnya**
- Kembali ke halaman sebelumnya tanpa memuat ulang, di posisi yang sama.
- Progres yang gagal terkirim ke akun disimpan lalu dikirim ulang.
- Banner komentar bergerak untuk anggota Manify Plus. Bisa dimatikan di Profil.
- Tamu ditanya dulu sebelum kunci dipakai.
- Anggota ruang nonton bareng bisa menjeda sendiri, lalu menyusul posisi host.

**Belum bisa diuji otomatis**
- Login dengan akun Google sungguhan.
- Banner di komentar episode memakai kolom yang sama dengan obrolan (`comment_bg`, `comment_bg_pos`, `is_premium`). Saat versi ini dibuat belum ada komentar di server untuk memastikannya.
- Nonton bareng dengan dua ponsel sungguhan.

## 0.2.0

Versi native pertama dengan Kotlin dan Android Views. Sumbernya ada di riwayat commit cabang `main`.
