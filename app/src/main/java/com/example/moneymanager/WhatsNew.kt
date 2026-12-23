package com.example.moneymanager

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig

/**
 * Catatan rilis per versionCode. Tambahkan satu entri setiap kali merilis versi baru (versionCode harus naik).
 * Pop up hanya menampilkan catatan versi yang sedang dipasang.
 */
private val RELEASE_NOTES: Map<Int, Pair<String, List<String>>> = sortedMapOf(
    3 to ("1.1.0" to listOf(
        "Belanja pasangan: tiap barang punya harga, kategori, dan subkategori (boleh diketik sendiri). Saat dicentang, otomatis masuk ke pengeluaran Kas Bersama.",
        "Scan nota: foto nota dibaca Klepon dan mengisi form pengeluaran, di pengeluaran pribadi maupun pasangan.",
        "Tema Thumbelina memakai latar foto bunga.",
    )),
    4 to ("1.1.1" to listOf(
        "Pembaruan di dalam aplikasi: unduh dan pasang versi baru langsung dari dialog pembaruan, dengan pemeriksaan keaslian file.",
    )),
    5 to ("1.1.2" to listOf(
        "Catatan pembaruan: setelah aplikasi diperbarui, daftar yang baru tampil sekali seperti ini.",
        "Unduhan pembaruan selalu mengambil berkas versi yang benar.",
    )),
    6 to ("1.1.3" to listOf(
        "Scan nota bisa langsung memotret dengan kamera, selain dari galeri.",
        "Tampilan dialog pembaruan dan progres unduhan kini selaras dengan aplikasi.",
        "Widget Catat Cepat warnanya sama dengan aplikasi di semua tema.",
    )),
    7 to ("1.1.4" to listOf(
        "Aset kripto baru: Quant (QNT) bisa dipilih di portofolio.",
    )),
    8 to ("1.1.5" to listOf(
        "Quant (QNT) kini punya ikon sendiri di portofolio.",
    )),
    9 to ("1.1.6" to listOf(
        "Pembaruan lebih aman: file pembaruan diperiksa tanda tangannya terhadap sertifikat DRACK sebelum dipasang.",
    )),
    10 to ("1.1.7" to listOf(
        "Tema Thumbelina: teks di atas foto bunga kini punya lapisan kaca sehingga mudah dibaca.",
    )),
    11 to ("1.1.8" to listOf(
        "Warna kartu rekening bisa dipilih sendiri: Ubah Rekening → Warna kartu.",
        "Tema berlatar kini punya lapisan kaca di belakang teks lepas (header, pita harga, tombol atas, filter), jadi lebih mudah dibaca.",
        "Latar Thumbelina sedikit diredupkan dan dibuat buram.",
    )),
    12 to ("1.1.9" to listOf(
        "Total investasi dan kartu Crypto & ETF kini menampilkan untung/rugi berjalan (Rp dan persen) dari aset yang Anda masukkan.",
    )),
    13 to ("1.1.10" to listOf(
        "Judul bagian, label Pengaturan, serta header Analisis dan Pengingat kini punya lapisan kaca di tema berlatar, jadi tulisan terbaca di semua tema.",
    )),
    14 to ("1.1.11" to listOf(
        "Ruang Pasangan: kartu obrolan diganti chat sungguhan dengan pasangan, lengkap dengan notifikasi pesan baru.",
        "Tugas Pasangan: buat tugas bersama, tentukan siapa yang mengerjakan, tenggat, dan pengingat.",
        "Tema Thumbelina dan Thumbelina Malam kini berpindah lewat tombol terang/gelap.",
        "Kartu tidak lagi miring saat ditekan.",
        "Perbaikan: scan nota lewat kamera tidak lagi menutup aplikasi.",
    )),
    15 to ("1.1.12" to listOf(
        "Menghapus rekening kini meminta konfirmasi dulu.",
        "Tenggat target impian dipilih langsung lewat tanggal.",
        "Logo bank dan e-wallet bertambah: bank bjb, OVO, iSaku, Sakuku, dan Mirae Asset.",
        "Lapisan kaca di layar Aset dan Pengingat Pembayaran pada tema berlatar.",
    )),
    16 to ("1.1.13" to listOf(
        "Warna kartu rekening bisa diracik sendiri lewat slider warna, saturasi, dan kecerahan.",
        "Perbaikan: hasil foto nota dari kamera tidak lagi hilang tanpa proses.",
    )),
    17 to ("1.1.14" to listOf(
        "Racik warna kartu kini punya slider berwarna dan pratinjau, jadi hasilnya langsung terlihat.",
        "Warna kartu yang dipilih tampil apa adanya, tidak digelapkan di mode gelap.",
        "Thumbelina Malam: hanya latar yang gelap, kartu dan warna lain tetap seperti Thumbelina.",
    )),
    18 to ("1.1.15" to listOf(
        "Ruang Pasangan: transaksi dan belanjaan baru yang dicatat salah satu pasangan kini muncul di obrolan, jadi pasangan langsung tahu.",
    )),
    19 to ("1.1.16" to listOf(
        "Obrolan pasangan kini terenkripsi ujung-ke-ujung. Satu orang membuat kode obrolan, lalu memberikannya ke pasangan; server tidak bisa membaca isi pesan.",
        "Kirim stiker lucu di obrolan: 12 stiker karakter DRACK, ikut terenkripsi.",
        "Catatan transaksi dan belanjaan pasangan di obrolan juga terenkripsi.",
    )),
    20 to ("1.1.17" to listOf(
        "Catat transaksi dengan suara, di form pribadi maupun Ruang Pasangan. Ucapkan \"beli kopi 25 ribu\"; nominal, jenis, dan kategori terisi otomatis.",
        "Kategori hasil tebakan suara bisa diganti sebelum disimpan.",
    )),
    21 to ("1.1.18" to listOf(
        "Isian transaksi tidak lagi hilang saat kamera atau suara dibuka lalu aplikasi dimuat ulang oleh sistem.",
        "Tombol Simpan yang mati kini menjelaskan apa yang kurang.",
        "Terjemahan untuk fitur foto nota dilengkapi, dan teks bantu dibuat lebih kontras.",
    )),
    22 to ("1.1.19" to listOf(
        "Widget Investasi kini menampilkan total nilai dan total untung/rugi, dan daftar asetnya bisa di-scroll.",
        "Logo aset di widget dibuat bulat dan seragam.",
    )),
    23 to ("1.1.20" to listOf(
        "Obrolan pasangan kini terenkripsi otomatis: kunci dibagikan antar HP pasangan, tidak perlu lagi mengetik kode obrolan.",
        "Ada kode keamanan pendek untuk dibandingkan dengan HP pasangan; kode manual tetap tersedia sebagai cadangan.",
    )),
    24 to ("1.1.21" to listOf(
        "Kolom ketik di obrolan Ruang Pasangan tidak lagi tertutup bilah menu bawah.",
    )),
    25 to ("1.1.22" to listOf(
        "Memilih rekening di form catat transaksi kini lewat satu baris dropdown, lebih ringkas. Tombol rekening baru ada di dalam menu.",
    )),
    26 to ("1.1.23" to listOf(
        "Kartu ringkasan bulan di Beranda lebih ramping.",
        "Pilih kategori lebih mudah: tampil 6 kategori teratas, sisanya lewat \"Lihat semua\", plus kolom cari.",
        "Tanggal (ketuk untuk pilih) dan sakelar Berulang kini berdampingan dalam satu baris.",
        "Kartu rekening bank dan dompet digital kini berwarna sesuai merek (BCA biru, GoPay hijau tosca, dst). Warna pilihan sendiri tetap diutamakan.",
        "Ikon kategori bawaan (Makan, Transport, Belanja, Tagihan, Hiburan, Kesehatan, Gaji, Bonus, Lainnya) kini gambar sendiri.",
        "Tampilan lebih bersih ala Apple: kartu datar tanpa kilau, latar abu lembut, judul lebih besar.",
    )),
    27 to ("1.1.24" to listOf(
        "Ruang Pasangan tampil bersih: tab kapsul hitam, tombol aksi kapsul, saldo lebih besar, progres target tipis.",
        "Gelembung obrolan dan tombol kirim ikut gaya bersih.",
        "Angka pemasukan, pengeluaran, dan selisih di Analisis tidak lagi terpotong.",
    )),
    28 to ("1.1.25" to listOf(
        "Obrolan pasangan: kalau pesan pasangan terkunci (kode obrolan berbeda), ketuk pesan terkunci atau \"Kode keamanan\", lalu tempel kode cadangan dari HP pasangan.",
    )),
    29 to ("1.1.26" to listOf(
        "Obrolan pasangan: kunci dari HP kini otomatis dipakai peramban (drack.site), jadi pesan tidak lagi terkunci di web.",
    )),
    30 to ("1.1.27" to listOf(
        "Baru (opsional): tawaran catat otomatis dari notifikasi m-banking dan e-wallet. Aktifkan di Pengaturan; tidak ada yang tersimpan sebelum Anda menekan Simpan.",
    )),
    31 to ("1.1.28" to listOf(
        "Obrolan pasangan kini punya tanda status pesan: jam = mengirim, satu centang = terkirim, dua centang hijau = dibaca pasangan. Tanda \"dibaca\" butuh pembaruan server (migrasi 0016).",
    )),
    32 to ("1.1.29" to listOf(
        "Tema disederhanakan: tersisa tema Lucu dan Thumbelina, ditambah Tema Kustom (Pro) yang warnanya bisa Anda pilih sendiri dengan pemilih warna.",
        "Semua tombol geser kini bergaya Liquid Glass. Pengguna baru melihat layar sambutan dan masuk akun lebih dulu.",
    )),
    33 to ("1.1.30" to listOf(
        "Bilah navigasi bawah bergaya Liquid Glass: kapsul kaca dengan lensa yang bergeser dan membiaskan ikon, aksen emas. Bisa dikembalikan ke gaya Bawaan di Pengaturan.",
    )),
    34 to ("1.1.31" to listOf(
        "Liquid Glass di seluruh aplikasi: kartu kini berkaca dengan tepi terang dan latar pastel lembut. Lensa di bilah navigasi kini ikut bergeser saat pindah tab. Widget juga bergaya kaca.",
    )),
    35 to ("1.1.32" to listOf(
        "Kartu menu (Analisis, Utang & Piutang, dan lainnya) kini ikut mode gelap.",
    )),
    36 to ("1.1.33" to listOf(
        "Tombol Kembali dari Ruang Pasangan kini selalu ke Beranda. Kartu Pasangan di menu punya gambar baru yang lebih ramah.",
    )),
    37 to ("1.1.34" to listOf(
        "Ekspor lebih andal: bila gagal kini muncul pesan jelas, dan bila tidak bisa masuk ke Unduhan, file langsung ditawarkan lewat Bagikan.",
    )),
    38 to ("1.1.35" to listOf(
        "Liquid Glass kini juga di chip, tab, tombol aksi, tombol bulan, dan kartu menu.",
    )),
    39 to ("1.1.36" to listOf(
        "Tema baru Alam Live: langit, matahari/bulan, awan, hujan, salju, dan kabut mengikuti jam serta cuaca di lokasimu.",
        "Tema baru Liquid Glass Penuh: kartu dan tombol berupa kaca bening dengan pembiasan seperti bilah navigasi.",
        "Menu lebih ringkas: Akun dibuka dari pojok kanan atas, Pasangan pindah ke layar Akun.",
        "Kartu akun kini bergaya kartu bank sesuai banknya (BCA, Mandiri, BRI, SeaBank, dan lainnya) lengkap dengan chip dan 4 digit terakhir.",
        "Tema Alam kini bergaya pixel art dengan sawah, sungai berkilau, burung, dan kunang-kunang di malam hari.",
        "Perbaikan: akun yang sudah masuk tidak lagi sesekali terbuka ke halaman mulai saat aplikasi dibuka.",
    )),
    40 to ("1.1.37" to listOf(
        "Pasangan kembali ada di Menu (tetap bisa dibuka juga dari layar Akun).",
        "Tema Alam dan Liquid Glass Penuh: kaca kini lebih buram sehingga tulisan di kartu dan menu jelas terbaca.",
        "Tema Liquid Glass Penuh kini memakai wallpaper gelombang warna, jadi kaca dan pembiasannya terlihat jelas.",
        "Kartu akun bank kini selalu bergaya kartu banknya, termasuk rekening yang dulu diberi warna sendiri.",
        "Tema Thumbelina: kartu Total Nilai Aset kini pink polos seperti di website.",
        "Perbaikan: widget di tema Alam dan Liquid Glass Penuh tidak lagi tembus pandang tanpa latar.",
    )),
    41 to ("1.1.38" to listOf(
        "Tema Thumbelina: tombol Pengeluaran, Pemasukan, Transfer, dan Analisis kini satu warna, di mode terang maupun gelap.",
    )),
    42 to ("1.1.39" to listOf(
        "Tema Alam: animasi latar lebih mulus dan ringan, tidak lagi tersendat atau melompat sesekali.",
    )),
    43 to ("1.1.40" to listOf(
        "Menu pilih rekening kini bergaya kaca: sudut lebih membulat dan pilihan tersorot jelas.",
    )),
    44 to ("1.1.41" to listOf(
        "Switch Pribadi | Pasangan di atas Beranda: pindah ke Ruang Pasangan dan kembali cukup satu ketukan.",
        "Kartu Dompet DeFi kini ada di Rekening & Kantong, di samping aset lainnya.",
    )),
    45 to ("1.1.42" to listOf(
        "Tombol mode gelap/terang kini bergaya Liquid Glass: bulat, kaca bening, ikon bulan dan matahari.",
    )),
    46 to ("1.1.43" to listOf(
        "Tema Alam Live kini bergaya pixel art: kota, bukit, sawah, sungai, dan pohon sakura, sama seperti di situs web.",
    )),
    47 to ("1.1.44" to listOf(
        "Ruang Pasangan punya bilah bawah sendiri: Beranda, Uang, Akun, Obrolan, dan Menu (Target, Belanja, Tugas, Kesehatan).",
        "Tab Akun: dompet bersama dengan saldo per dompet; transaksi bersama memilih dompet yang dipotong.",
        "DeFi dan Pasangan dihapus dari menu (pakai switch di Beranda dan kartu DeFi di Aset).",
        "Tema Alam Live lebih mulus saat digulir; perbaikan error Cloud Sync Pending.",
    )),
    48 to ("1.1.45" to listOf(
        "Pribadi/Pasangan pindah ke header Beranda; bilah bawah punya tab Utang & Piutang (menu Analisis dan Pengingat dihapus).",
        "Ruang Pasangan: kartu Total nilai aset bersama (rekening + investasi), header lebih ramping, latar tema tidak lagi dua warna.",
        "Tombol siang/malam kini tetap di tema pilihan Anda (Alam Live dan tema lain).",
        "Analisis: ketuk kategori untuk melihat transaksi dan waktunya. Daftar: pesan jelas bila email sudah terdaftar.",
    )),
    49 to ("1.1.46" to listOf(
        "DeFi Wallet: Bitcoin (SegWit) dan TRON native, bisa terima dan kirim; tampilan liquid glass mengikuti tema.",
        "Alamat Bitcoin, TRON, dan XRP muncul di dasbor pantau web.",
        "Ruang Pasangan memakai bilah atas yang sama dengan Beranda; bilah bawah tampil juga di Utang & Piutang.",
        "Widget layar utama kini mengikuti mode terang/gelap aplikasi, bukan mode sistem HP.",
    )),
    50 to ("1.1.47" to listOf(
        "Keamanan kirim TRX: isi transaksi dari server diperiksa ketat dan ditolak bila ada yang berbeda dari yang Anda setujui.",
        "Kuota Klepon AI dihitung di server; sinkron alamat Bitcoin dan TRON ke web diperbaiki.",
    )),
    51 to ("1.1.48" to listOf(
        "Tanya Klepon: tombol bulat di layar Analisis untuk mengobrol dengan Klepon AI tentang keuangan bulan ini.",
        "Template kartu bank: pilih produk kartu (mis. Mandiri Gold, BRI Simpedes) di pengaturan rekening.",
        "Chat pasangan lebih mudah dibaca, ada tombol Rp untuk membagikan transaksi, dan tanda \"dibaca\" diperbaiki.",
        "Couple Space: rincian rekening bersama seperti di Personal, panel transparan di tema Thumbelina, panah kembali dihapus.",
        "Batas keamanan biaya jaringan untuk BTC, EVM, dan Kaspa.",
    )),
    52 to ("1.1.49" to listOf(
        "DeFi Wallet: kirim dan terima USDT (TRC-20) di jaringan TRON, lengkap dengan saldo, perkiraan biaya TRX, dan pemeriksaan ketat isi transaksi sebelum ditandatangani.",
        "Tombol aksi di Beranda memakai bentuk yang sama di semua tema; tombol header bergaya kaca.",
        "Sheet Tanya Klepon bisa ditarik ke atas; filter di layar Utang lebih mudah dibaca.",
    )),
    53 to ("1.1.50" to listOf(
        "Scan nota: foto dari kamera kini diproses (tidak lagi terhenti karena kunci aplikasi), dan jam transaksi memakai jam saat memindai.",
        "Tanggal hasil scan nota hanya dipakai bila wajar (maks. 31 hari lalu), supaya transaksi tidak hilang ke bulan lain.",
        "Angka Total masuk/keluar di Mutasi lebih jelas; sheet seperti Ubah Transaksi lebih mudah dibaca di tema kaca.",
    )),
    54 to ("1.1.51" to listOf(
        "Scan nota dari kamera tidak lagi menampilkan \"Masuk untuk memakai scan nota\" saat sesi login masih dipulihkan setelah kembali dari kamera.",
    )),
    55 to ("1.1.52" to listOf(
        "Scan nota kini memilih kategori otomatis dari isi nota (toko dan barang), bukan hanya dari kategori umum.",
        "Tema Thumbelina: judul Ruang Pasangan, kolom ketik obrolan, tab jenis transaksi, dan tombol scan lebih mudah dibaca; kartu kaca tidak lagi terpotong saat digulir.",
    )),
    56 to ("1.1.53" to listOf(
        "Catat transaksi dirombak: nominal besar dengan tombol angka sendiri, kategori berupa chip dengan subkategori di bawahnya, rekening dan tanggal ringkas, plus Simpan & lagi.",
        "Streak pencatatan: lencana api di samping ikon sembunyikan saldo menghitung hari berturut-turut; mulai 7 hari apinya beranimasi, sampai tonggak 100 hari.",
        "Tema Thumbelina terang dan malam lebih terbaca: warna masuk/keluar, tombol, tab, dan nama dompet. Judul Ruang Pasangan dihapus dari Couple Space.",
    )),
    57 to ("1.1.54" to listOf(
        "Pencatat otomatis dari notifikasi bank dan e-wallet kini tampil sebagai pulau (island): ketuk untuk membuka, lalu Tambah dan bisa Urungkan dengan progres anggaran.",
        "Semua notifikasi aplikasi (tawaran catat, tagihan, pengingat, pasangan) kini berbentuk pil hitam island yang melayang di atas layar.",
    )),
    58 to ("1.1.55" to listOf(
        "Ubah transaksi kini memakai layar Catat transaksi yang baru, sudah terisi data transaksinya.",
        "Tombol Back di ruang pasangan mundur satu layar, tidak lagi langsung ke ruang pribadi.",
        "Lencana streak (api) kini selalu tampil di samping ikon sembunyikan saldo, juga saat streak masih 0.",
        "Perbaikan di Android 7: aplikasi tidak lagi tertutup sendiri saat memuat tanggal, logo rekening tampil, dan pembaruan dari dalam aplikasi bisa dipasang.",
    )),
    59 to ("1.1.56" to listOf(
        "Tombol panah bulan dan beberapa tombol ikon kecil kini lebih mudah diketuk dan dibaca TalkBack; teks sangat kecil dinaikkan agar terbaca.",
        "Tanggal transaksi tidak lagi terpotong di daftar; kartu Total Aset di tema berwarna tidak lagi bertumpuk dengan lencana streak.",
        "Mutasi lebih rapi: pilihan Bulan Ini/Semua Database pindah di bawah judul. Hapus dari layar Ubah transaksi kini langsung dengan tombol Urungkan.",
        "Transaksi berulang bulanan tidak lagi bergeser tanggalnya (31 Jan tetap kembali ke tanggal 31 di bulan yang punya), dan tombol Catat di notifikasi tidak terkirim ulang.",
    )),
    60 to ("1.1.57" to listOf(
        "Database di HP kini dienkripsi (SQLCipher), kuncinya dijaga Android Keystore. Data lama dipindahkan otomatis saat pertama dibuka; file lama baru dihapus setelah salinan terenkripsinya terbukti identik.",
        "Cadangan file kini selalu terenkripsi dengan kata sandi (.drack). File .json lama tetap bisa dipulihkan.",
        "Saldo tidak lagi tampil di layar aplikasi terbaru saat kunci PIN aktif, dan log di versi rilis tidak lagi memuat data pengingat.",
    )),
    61 to ("1.1.58" to listOf(
        "Cadangan Cloud kini otomatis tiap 4 jam di latar belakang saat ada internet, dan dilewati bila data tidak berubah. Tombol Backup sekarang tetap ada.",
    )),
    62 to ("1.1.59" to listOf(
        "Saat daftar akun gagal karena server tidak bisa mengirim email kode verifikasi, aplikasi kini menjelaskannya dengan jelas dan tidak lagi salah menyebut masalah koneksi internet.",
        "Unduh Laporan PDF bulanan tidak lagi gagal saat laporannya lebih dari satu halaman.",
    )),
    63 to ("1.1.60" to listOf(
        "Gerak bergaya perbankan: total aset, ringkasan bulan, dan saldo rekening menghitung ke nilai barunya, berkilat hijau saat naik dan merah saat turun.",
        "Simpan transaksi kini berkonfirmasi lingkaran dan centang tergambar dengan getar singkat; hapus transaksi lebih tenang (geser dan memudar). Ikuti Pengaturan Animasi.",
        "Tab Pengeluaran/Pemasukan/Transfer berindikator geser, nominal pemasukan berwarna hijau, ganti bulan bergeser searah, dan isian daftar yang salah bergetar singkat.",
    )),
    64 to ("1.1.61" to listOf(
        "Lencana streak kini tampil juga di kartu Total Nilai Aset tema bawaan.",
        "Beranda lebih ringkas: pintasan Pengeluaran, Pemasukan, Transfer, dan Analisis jadi satu baris tombol bulat, dan kartu bulan lebih pendek.",
        "Layar masuk bergaya kaca; total di header Aset tidak lagi terpotong; subtotal investasi lebih rapi; centang ganda di notifikasi simpan dihapus.",
        "Gelombang animasi yang berjalan terus kini berhenti sendiri.",
    )),
    65 to ("1.1.62" to listOf(
        "Tampilan bawaan mode terang lebih bersih: latar polos, kartu putih bersudut lembut tanpa garis tepi.",
        "Layar Catat punya tombol nominal cepat (+10rb, +50rb, +100rb, +500rb) yang menambah ke jumlah.",
    )),
    66 to ("1.1.63" to listOf(
        "Pintasan Pengeluaran, Pemasukan, Transfer, dan Analisis di Beranda kembali ke tombol kapsul 2x2 (di 1.1.62 masih tombol bulat).",
    )),
    67 to ("1.1.64" to listOf(
        "Layar Catat: geser untuk simpan, dan nominal cepat sekarang mengikuti bahasa serta lebih mudah diketuk.",
        "Tema Alam Live lebih ringan saat digulir.",
        "Aksesibilitas: area sentuh lebih besar (ikon mata saldo, panah bulan, nominal cepat), tombol keypad dan tab dibaca benar, teks redup lebih terbaca.",
    )),
    68 to ("1.1.65" to listOf(
        "Kartu kredit: catat limit, pemakaian, dan tanggal jatuh tempo. Liabilitas dan sisa limit tampil di tab Rekening dalam kartu bertumpuk bergaya kartu aset.",
        "Cicilan bulanan di tiap kartu kredit: tenor, tagihan ke-N, dan sisa nominal.",
    )),
    69 to ("1.1.66" to listOf(
        "Layar Catat: nominal besar seperti Rp500.000.000.000 kini mengecil agar muat satu baris.",
        "Beranda berdua: judul Belanja dan Transaksi terbaru tidak lagi menempel ke kartunya.",
    )),
    70 to ("1.1.67" to listOf(
        "Tema baru Titik Matriks, versi gelap dan terang (gratis, di Pengaturan > Tema > Minimal): latar berpola titik, aksen merah, dan semua angka bergaya titik.",
    )),
    71 to ("1.1.68" to listOf(
        "Tombol terang dan gelap kini beranimasi gerhana: matahari tertutup, bercincin emas sesaat, lalu berubah jadi bulan sabit.",
    )),
    72 to ("1.1.69" to listOf(
        "Tampilan baru Bersih: huruf Plus Jakarta Sans, palet Netral, pilihan Mint Mentega dan Material You (Android 12+), serta efek kaca yang bisa dimatikan.",
        "Pengaturan kini dikelompokkan per kategori, Beranda lebih ringkas, dan mode ringan otomatis untuk HP yang lebih lambat.",
        "Streak kini ditemani Drako: mulai dari telur, retak, menetas, lalu tumbuh jadi naga muda dan naga dewasa selama kamu rutin mencatat. Ketuk Drako di kartu saldo untuk melihat kalender minggu ini.",
        "Perayaan setiap kali transaksi pertama hari itu tercatat, dan pembeku otomatis: satu hari bolong per minggu tidak memutus streak.",
    )),
    73 to ("1.1.70" to listOf(
        "Tampilan baru Rekening, Kantong, dan Akun investasi sekarang tersedia di semua tema, dengan warna mengikuti tema yang kamu pilih.",
    )),
    74 to ("1.1.71" to listOf(
        "Judul riwayat di detail rekening bersama lebih ringkas.",
        "Aplikasi Android dan widget memakai huruf Bitcount Single.",
        "Titik Matriks menjadi satu tema. Ganti mode terang atau gelap lewat saklar di Beranda.",
        "Perpindahan Pribadi dan Pasangan lebih halus. Widget mengikuti warna, tema, dan mode aplikasi.",
    )),
    75 to ("1.1.72" to listOf(
        "Pengingat streak: notifikasi pukul 19.30 bila hari ini belum ada transaksi (Pengaturan > Beranda).",
        "Ganti terang atau gelap kini terbuka melingkar dari tombolnya, tanpa kedip.",
        "Layar masuk disambut Drako: menutup mata saat kata sandi diketik dan bersorak saat masuk.",
    )),
    76 to ("1.1.73" to listOf(
        "Huruf kembali ke Plus Jakarta Sans di seluruh aplikasi, widget, dan laporan PDF.",
        "Tema Titik Matriks memakai huruf titik Doto.",
    )),
    77 to ("1.1.74" to listOf(
        "Pindah Pribadi ke Pasangan beranimasi baru: kenop memanjang jadi kapsul berikon dua orang, lalu mendarat di sisi tujuan. Berlaku di semua tema.",
    )),
)

private const val PREFS = "drack_update"
private const val KEY_SEEN = "seen_version_code"
/** versionCode rilis terakhir sebelum fitur ini ada (1.0.0). */
private const val LEGACY_CODE = 2

/** Catatan versi terbaru bila belum dilihat; null bila pemasangan baru atau tidak ada catatan. */
private fun pendingNotes(context: Context): Pair<String, List<String>>? {
    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    val current = BuildConfig.VERSION_CODE
    var seen = prefs.getInt(KEY_SEEN, 0)
    if (seen == 0) {
        // Belum pernah tercatat: pemasangan baru (tidak ditampilkan) atau pembaruan dari versi lama
        val pi = context.packageManager.getPackageInfo(context.packageName, 0)
        seen = if (pi.lastUpdateTime > pi.firstInstallTime) LEGACY_CODE else current
    }
    // Hanya versi terbaru yang dipasang; versi yang terlewat tidak ditumpuk
    return RELEASE_NOTES.filterKeys { it in (seen + 1)..current }.values.lastOrNull()
}

private fun markSeen(context: Context) =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_SEEN, BuildConfig.VERSION_CODE).apply()

/** Dialog "Yang baru" sekali setelah aplikasi diperbarui, hanya isi versi terbaru. */
@Composable
fun WhatsNewPrompt() {
    val context = LocalContext.current
    var notes by remember { mutableStateOf(pendingNotes(context)) }
    val n = notes
    if (n == null) { markSeen(context); return }
    val close = { markSeen(context); notes = null }
    AlertDialog(
        onDismissRequest = close,
        containerColor = DialogSurface,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(tr("Yang baru di DRACK Wallet"), color = Ink, fontSize = AppType.dialogTitle, fontWeight = FontWeight.Bold)
                Text(tr("Versi {0}", n.first), color = Sky, fontSize = AppType.label, fontWeight = FontWeight.SemiBold)
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                n.second.forEach { Text("• " + tr(it), color = Ink, fontSize = AppType.body) }
            }
        },
        confirmButton = {
            Button(
                onClick = close, shape = AppButtonShape,
                colors = ButtonDefaults.buttonColors(containerColor = ButtonFill, contentColor = OnButton)
            ) { Text(tr("Mengerti"), fontWeight = FontWeight.Bold) }
        }
    )
}
