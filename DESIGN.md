# DRACK Wallet: arah desain

Satu bahasa visual untuk landing page (`web/src/Landing.tsx`), dasbor web (`web/src/`) dan aplikasi Android (`app/`).
Aturan antislop (filter anti "AI slop") dipakai di atas arah ini.

## Identitas: "Bersih"

- **Kepribadian:** bersih, rapi, enak dipandang. Sedikit warna, tanpa hiasan. Ruang kosong yang lega lebih penting daripada isi tambahan.
- **Efek kaca (bawaan nyala):** latar diberi tiga cahaya lembut yang sangat kabur dan rendah kontras, mengikuti palet; kartu jadi kaca beku (tembus pandang + blur + tepi terang 1dp); kartu saldo jadi kaca dengan blur lebih kuat dan kilau diagonal tipis: kartu terang jadi kaca putih susu (warna kartu dicampur 65% putih, 92% pekat), kartu gelap jadi kaca hitam berasap (digelapkan 45%, 88% pekat), teks redupnya teks utama 82%. Ubin warna terang di mode gelap dibuat 90% pekat. Kaca kartu digambar sebagai lapisan di belakang isi (`FreshBlockBox`), bukan pembungkus isi. Bilah navigasi bawah memakai blur 30dp dan kaca 80% pekat (Android di bawah 12: 92% pekat tanpa blur) supaya teks di baliknya tidak terbaca; efek kaca mati = bilah seperti semula. Saklar di Pengaturan → Tema → Efek kaca. Mati = tampilan datar Bersih persis seperti sebelumnya. Android di bawah 12 (tanpa `RenderEffect`) memakai kartu tembus pandang tanpa blur.
- **Mode:** terang (latar gading hangat) dan gelap (hitam grafit). Pengguna memilih di Pengaturan → Tema. Saklar siang/malam di Beranda disembunyikan pada tema bawaan supaya baris atas lega (tema kustom tetap menampilkannya).
- **Warna pilihan:** palet bawaan Netral (gading, putih, tinta). Mint Mentega dan Material You bisa dipilih di Pengaturan → Tema → Warna. Palet baru cukup ditambahkan ke `FreshSchemes.all`.
- **Material You (Android 12+):** warna dari wallpaper (`dynamicLightColorScheme` / `dynamicDarkColorScheme`) dipetakan ke susunan Bersih oleh `FreshSchemes.fromMaterial`: kartu saldo = wadah primer, ubin = wadah sekunder, latar dan permukaan = nada permukaan, cahaya latar kaca = wadah primer, tersier, sekunder. Tata letak dan huruf tidak berubah. Di Android lama pilihannya disembunyikan dengan catatan singkat dan palet jatuh ke Netral.
- **Susunan layar:**
  - Judul besar tebal, tanpa subjudul pada tema bawaan.
  - Satu kartu saldo datar satu warna: label kecil kiri atas, angka besar kiri bawah, ruang kosong di tengah (`CleanBalanceCard`, `FreshHeroCard`).
  - Beranda: satu baris tombol bulat (Catat terisi, Pemasukan, Transfer, Analisis bergaris tipis).
  - Judul bagian tebal dengan tombol bulat di kanan (`FreshSectionHeader`, `FreshRoundButton`).
  - Baris yang berkaitan dikelompokkan dalam satu wadah membulat: ikon kiri dalam lingkaran abu, judul + subjudul redup, angka kanan, tanpa garis pemisah, baris tinggi (`FreshAccountList`, transaksi Mutasi per hari).
- **Kartu:** dengan efek kaca, kaca beku lewat `Modifier.luxGlass` (`Glass.kt`). Tanpa efek kaca, permukaan datar padat (putih / `#181818`) dengan garis tipis, tanpa blur, kilau, atau bayangan (`GlassCard` tema bawaan). Kartu warna: `freshBlock` di `CleanHome.kt`.
- **Tombol:** tombol utama dan chip terpilih berupa pil tinta berteks putih (terang) / pil gading berteks tinta (gelap).
- **Uang:** pemasukan hijau, pengeluaran tinta biasa dengan tanda minus (tema bawaan). Merah, oranye, kuning hanya untuk penanda kecil.
- **Huruf:** Plus Jakarta Sans (OFL, semi bulat) untuk semuanya. Judul ExtraBold dengan jarak huruf sedikit rapat, isi Medium/Regular, angka besar Bold/ExtraBold. Onest di web.
- **Ikon:** Phosphor (MIT) gaya bold (`PhosphorIcons.kt`, dibuat oleh `tools/gen_phosphor_icons.py`).
- **Gerak:** lensa kaca cair di tab bar meluncur dengan pegas antar tab, bisa diseret dan melar mengikuti kecepatan; tombol mengecil sedikit saat ditekan. Semua gerak mati bila "kurangi gerakan" aktif.

## Warna (tema bawaan Android, `FreshPalette.kt`)

Palet Netral (bawaan):

| Token | Terang | Gelap | Dipakai untuk |
|---|---|---|---|
| Latar | `#F4F2EE` | `#0F0F0F` | latar layar |
| Permukaan | `#FFFFFF` | `#181818` | kartu, wadah daftar |
| Teks utama | `#151515` | `#F3F2EF` | judul, angka |
| Teks sekunder | `#5C5B57` | `#A8A6A1` | subjudul, label |
| Garis | `#E2DFD9` | putih 8 sampai 10% | tepi kartu dan tombol |
| Kartu saldo | `#151515`, teks putih | `#EDEBE6`, teks tinta | satu blok warna per layar |
| Ubin statistik | `#F1EFEB` | `#242424` | pemasukan dan pengeluaran bulan ini |

Palet Mint Mentega (pilihan): kartu saldo `#D5EFC3` dengan teks `#161616`, ubin mentega `#FDE7A7` dan mint `#E7F5DD`, aksen `#2F5A33` (terang) / `#CDEBB8` (gelap).

Kontras dijaga `FreshPaletteContrastTest` untuk semua palet di kedua mode (teks di kartu saldo, di ubin, dan teks redup di atas cahaya latar kaca), termasuk pemetaan Material You.
Tema kustom (Pro, Alam, Thumbelina, dan lainnya) tidak berubah warnanya maupun susunannya; ikon dan huruf baru berlaku di semua tema.

## Warna lama (lavender, sebelum tema Embun)

| Token | Gelap | Terang | Dipakai untuk |
|---|---|---|---|
| Aksen teks/tautan (`--sky`, `Sky`) | `#C4B5FD` | `#6D4AE8` | tautan, ikon aktif, angka sorotan |
| Aksi utama (`BankBlue`, tombol app) | `#A48BFA`, teks `#14111F` | `#6D4AE8`, teks putih | tombol utama, FAB, indikator tab |
| CTA dasbor web (`--cta`) | putih, teks `#111114` | `#111114`, teks putih | tombol paling penting di satu layar |

Web masih memakai palet lavender ini.

## Bentuk

- **Radius:** kartu 28 dp/px (kartu saldo 30), kontrol (field, ubin ikon) 18, lencana 10. Tombol (tinggi 48dp), chip filter, dan tab bar berbentuk pil penuh.
- **Kaca cair:** bilah navigasi bawah selalu berkaca. Dengan efek kaca nyala, kartu dan kartu saldo ikut jadi kaca beku di atas latar cahaya kabur; mati = kartu datar. Tema kustom bergaya kaca tetap memakai kaca di kartunya.
- **Bayangan:** satu tingkat lembut untuk kartu, satu tingkat lebih kuat untuk yang melayang (tab bar, menu kartu, dialog).
- **Ikon:** satu set per platform (lucide di web, Phosphor gaya bold di Android). Panah transaksi sama di semua platform: pengeluaran naik (uang keluar), pemasukan turun (uang masuk), transfer dua arah.

## Gerak

- Gerak harus menjelaskan sesuatu: kartu menu dibagikan dari tombol Menu (card deal), kartu terangkat saat disentuh kursor, lensa kaca tab bar meluncur dengan pegas ke tab aktif (bisa diseret, melar sesuai kecepatan).
- Semua gerak non-esensial mati saat `prefers-reduced-motion` / pengaturan animasi sistem dimatikan.

## Teks

- Bahasa Indonesia sehari-hari, kalimat pendek, angka Rupiah lengkap.
- Tanpa tanda em dash; pakai koma, titik dua, atau kurung.
- Tanpa angka, testimoni, atau klaim keamanan yang tidak bisa dibuktikan.

## Catatan pengecualian (antislop R-37)

Pemilik memilih mempertahankan pola berikut sebagai identitas DRACK (dikonfirmasi di sesi desain, November 2026):
susunan kartu bento, aksen lavender/ungu dengan gradasi di kartu saldo, ikon lucide di web, dan tombol berbentuk pil.
Batasannya: gradasi hanya di kartu saldo, pil hanya untuk tombol/chip, glow latar dikurangi menjadi satu lapis tipis.

- **Daftar bisa dilipat (Aset):** judul "Rekening kamu" dan "Akun investasi" adalah tombol lipat dengan panah yang berputar; daftar menutup/membuka dengan animasi tinggi + pudar. Keadaan lipat disimpan di preferensi (`collapsed_sections`) dan diingat setelah aplikasi ditutup. Hanya tema bawaan.
