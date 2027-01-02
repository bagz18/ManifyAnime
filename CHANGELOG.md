# Catatan versi

## 0.6.0

**Kabar**
- Notifikasi saat anime yang kamu simpan atau tonton punya episode baru. Diperiksa beberapa jam sekali, dan bisa dimatikan di Pengaturan.
- Aplikasi memberi tahu saat ada versi baru, lengkap dengan catatan dan tombol unduhnya.

**Menonton**
- Anime yang mirip tampil di halaman nonton, di antara daftar episode dan komentar.
- Video lebih cepat mulai. Alamatnya disiapkan sebelum tombol putar ditekan, dan sumber yang mati langsung dilewati.

**Nonton bareng**
- Host memilih episode, dan semua orang di ruang ikut pindah. Saat satu episode habis, ruang lanjut bersama ke episode berikutnya.
- Saat membuat ruang, kamu memilih mulai dari episode awal atau dari episode yang sedang ditonton.

**Jadwal**
- Jadwal lengkap seminggu. Anime musim baru yang belum ada di katalog ikut tampil dengan tanda Segera.

**Obrolan dan pesan**
- Stiker: buat dari foto atau GIF, simpan dari obrolan, lalu kirim lagi kapan saja.
- Ketik @ untuk menyebut seseorang. Namanya ditandai, dan orangnya diberi tahu.
- Pesan di obrolan dan pesan pribadi bisa dilaporkan.
- Blokir orang dari kartu profilnya. Pesannya tidak sampai dan tulisannya tidak tampil untukmu. Daftarnya ada di Pengaturan.

**Profil**
- Anggota Plus bisa memasang, mengganti, dan menghapus banner komentar.
- Tim Manify melihat laporan yang masuk di halaman Laporan.

Membutuhkan backend dengan migrasi `029_safety_and_manify_releases`.

## 0.5.0

**Teman**
- Halaman Teman: tambah lewat tag, terima atau tolak permintaan, dan lihat siapa yang sedang online.
- Afinitas menunjukkan seberapa dekat kalian. Naik dari saling berbalas pesan, nonton bareng, dan anime yang sama-sama ditonton.
- Kartu profil terbuka saat foto seseorang diketuk, di komentar, obrolan, dan peringkat.

**Pesan dan obrolan**
- Pesan pribadi, dengan tanda terkirim dan dibaca. Undangan nonton bareng tampil sebagai kartu.
- Pesan masuk seketika, tanpa menunggu beberapa detik.
- Foto orang yang sedang mengetik muncul di bawah percakapan.
- Gelembung pesan muncul dengan gerakan, dan tulisanmu langsung tampil saat dikirim.

**Peringkat**
- Tiga besar naik ke panggung satu per satu, angkanya menghitung naik, dan sisanya masuk berurutan.

Afinitas dan tanda mengetik membutuhkan backend dengan migrasi `028_friend_moments`.

## 0.4.0

**Menonton**
- Video mengecil menjadi jendela di dalam aplikasi saat halamannya ditinggalkan. Jendelanya bisa digeser ke pojok lain, diketuk untuk dibesarkan, atau ditutup.
- Jendela di luar aplikasi selalu berisi videonya saja. Sebelumnya panel kualitas ikut terbawa dan menutupinya.
- Ganti kualitas tanpa jeda. Video terus berjalan selagi yang baru disiapkan di belakangnya, lalu gambarnya menajam perlahan. Suaranya tidak putus.
- Poster anime tampil di halaman nonton dan membuka halaman animenya.
- Setiap kualitas tampil satu kali. Sumbernya dipilih otomatis: kalau satu gagal, pindah ke sumber lain di kualitas yang sama dulu. Kualitas awal 480p, dan pilihan lain diingat.
- Unduhan ke `Download/ManifyAnime/Judul Anime/Episode 12 ¤ Manify Anime.mp4`, dan bisa ditonton tanpa internet dari Koleksi.

**Komentar dan obrolan**
- Komentar bisa dibalas, dihapus, dan dilaporkan.
- Enam reaksi emoji. Ketuk untuk suka, tahan untuk memilih.
- Obrolan punya balasan, reaksi, dan hapus pesan. Stiker tampil sebagai gambar, bukan kode.
- Avatar bergerak untuk anggota Plus.

**Tampilan**
- Anggota Plus bisa membuat ruang langsung di halaman Nonton bareng.
- Halaman Pengaturan baru, dibuka dari Profil: kualitas awal video, putar otomatis, tema, ukuran tampilan, gambar bergerak, unduhan, poster tersimpan, dan akun.
- Ukuran menyesuaikan layar setiap ponsel, dan bisa diatur di Pengaturan.

Reaksi komentar membutuhkan backend dengan migrasi `027_comment_reactions`. Di server tanpa itu, komentar hanya punya suka.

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
