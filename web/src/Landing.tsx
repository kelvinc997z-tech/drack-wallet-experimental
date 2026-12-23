import { switchTheme } from './themeTransition'
import { useEffect, useRef, useState, type ReactNode } from 'react'
import './landing.css'
import { initLandingMotion } from './landingMotion'
import { AdaptiveHero } from './AdaptiveHero'
import Lenis from 'lenis'
import { tr } from './i18n'
import { THEMES, APP_THEME_GROUPS as APP_GROUPS, PICKER_THEMES as APP_PICKER, MATRIKS, RAINBOW, customTheme, heroInk } from './data/themes'

/** Etalase landing: tema aplikasi ditambah Titik Matriks (Android). */
const APP_THEME_GROUPS = [...APP_GROUPS, 'Minimal'] as const
const PICKER_THEMES = [...APP_PICKER, MATRIKS]
import { pixelSky } from './pixelSky'
import { useLocalWeather, nowHour } from './useLocalWeather'
import { Mascot } from './components/Mascot'

/* ---------- ikon garis (SVG, tajam di layar apa pun) ---------- */
const Line = ({ d, size = 26 }: { d: ReactNode; size?: number }) => (
  <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">{d}</svg>
)
const I = {
  piggy: <><path d="M5 11a6 5 0 0 1 11-2.5h2l1 2v3l-1.5.8L16 17v2h-2.5v-1.5h-4V19H7v-2.3A5 5 0 0 1 5 11z" /><circle cx="15" cy="11" r=".6" fill="currentColor" /></>,
  calendar: <><rect x="4" y="5" width="16" height="15" rx="3" /><path d="M4 10h16M9 3v4M15 3v4M12 13v4" /></>,
  chart: <><path d="M4 20V4" /><path d="M4 20h16" /><path d="M7 15l4-4 3 3 5-6" /></>,
  bell: <><path d="M6 16V11a6 6 0 1 1 12 0v5l1.5 2h-15z" /><path d="M10 20a2 2 0 0 0 4 0" /></>,
  grid: <><rect x="3.5" y="3.5" width="7" height="7" rx="1.6" /><rect x="13.5" y="3.5" width="7" height="7" rx="1.6" /><rect x="3.5" y="13.5" width="7" height="7" rx="1.6" /><rect x="13.5" y="13.5" width="7" height="7" rx="1.6" /></>,
  doc: <><path d="M6 3h8l4 4v14H6z" /><path d="M14 3v4h4" /><path d="M9 13h6M9 17h6" /></>,
  cloud: <><path d="M7 18h10a4 4 0 0 0 .6-7.95A6 6 0 0 0 6.1 9.5 4.3 4.3 0 0 0 7 18z" /><path d="M12 11v5M9.8 13.8 12 16l2.2-2.2" /></>,
  heart: <><path d="M12 20s-7-4.4-7-10a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 5.6-7 10-7 10z" /></>,
  sun: <><circle cx="12" cy="12" r="4" /><path d="M12 2.5v2.5M12 19v2.5M2.5 12H5M19 12h2.5M5.3 5.3l1.8 1.8M16.9 16.9l1.8 1.8M5.3 18.7l1.8-1.8M16.9 7.1l1.8-1.8" /></>,
  lock: <><rect x="5" y="10.5" width="14" height="10" rx="2.5" /><path d="M8 10.5V8a4 4 0 0 1 8 0v2.5" /></>,
  finger: <><path d="M8.5 20c-1-2-1.5-4-1.5-6a5 5 0 0 1 10 0" /><path d="M12 21c-.8-2.2-1-4.3-1-7a1 1 0 0 1 2 0c0 2 .3 3.8 1 5.5" /><path d="M5 11a7 7 0 0 1 13.5-2.5" /></>,
  key: <><circle cx="8" cy="15" r="4" /><path d="M11 12l8-8M16 7l2 2M14 9l1.5 1.5" /></>,
  shield: <><path d="M12 3 4.5 6v6c0 4.8 3.2 8.4 7.5 9.8 4.3-1.4 7.5-5 7.5-9.8V6z" /><path d="M8.8 12.2l2.3 2.3 4.2-4.4" /></>,
  sync: <><path d="M20 8a8 8 0 0 0-14.5-2.5L4 7" /><path d="M4 3v4h4" /><path d="M4 16a8 8 0 0 0 14.5 2.5L20 17" /><path d="M20 21v-4h-4" /></>,
  moon: <><path d="M20 14.5A8 8 0 0 1 9.5 4a8 8 0 1 0 10.5 10.5z" /></>,
  spark: <><path d="M5 5h14a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2h-7l-4.5 3.5V17H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2z" /><path d="M8 10h8M8 13h5" /></>,
}

/** Contoh baris pelacak investasi (data contoh, bukan harga sungguhan). */
const HOLD_DEMO: [logo: string, sym: string, name: string, qty: string, value: string, chg: string][] = [
  ['/crypto/btc.svg', 'BTC', 'Bitcoin', '0,0025', 'Rp 3.800.000', '+1,84%'],
  ['/crypto/eth.svg', 'ETH', 'Ethereum', '0,15', 'Rp 7.845.000', '−0,92%'],
  ['/crypto/hype.svg', 'HYPE', 'Hyperliquid', '12', 'Rp 12.360.000', '+3,10%'],
  ['', 'SPY', 'SPDR S&P 500', '0,5', 'Rp 4.910.000', '+0,45%'],
  ['', 'XAU', 'Emas digital', '5 g', 'Rp 10.995.000', '+0,31%'],
]

const NETS: [string, string, string?][] = [['btc', 'Bitcoin', '/crypto/btc.svg'], ['trx', 'TRON', '/crypto/trx.svg'], ['xrp', 'XRP Ledger', '/crypto/xrp.svg'], ['eth', 'Ethereum'], ['base', 'Base'], ['arb', 'Arbitrum'], ['op', 'Optimism'], ['polygon', 'Polygon'], ['bsc', 'BNB Chain'], ['sol', 'Solana'], ['kas', 'Kaspa']]

/* ---------- latar segitiga bersudut (SVG vektor) ---------- */
function Facets({ className = '' }: { className?: string }) {
  const id = className || 'f'
  return (
    <svg className={'mm-facets ' + className} viewBox="0 0 800 600" preserveAspectRatio="xMidYMid slice" aria-hidden="true">
      <defs>
        <linearGradient id={id + 'a'} x1="0" y1="0" x2="1" y2="1"><stop offset="0" stopColor="#E3EBFF" /><stop offset="1" stopColor="#B9CCFF" /></linearGradient>
        <linearGradient id={id + 'b'} x1="1" y1="0" x2="0" y2="1"><stop offset="0" stopColor="#F2F6FF" /><stop offset="1" stopColor="#D2DEFF" /></linearGradient>
        <linearGradient id={id + 'c'} x1="0" y1="1" x2="1" y2="0"><stop offset="0" stopColor="#9DB6FF" /><stop offset="1" stopColor="#E8EEFF" /></linearGradient>
      </defs>
      <g data-facet="1"><polygon points="120,80 520,20 380,420" fill={`url(#${id}a)`} opacity=".85" /><polygon points="380,420 760,300 520,520" fill={`url(#${id}c)`} opacity=".5" /></g>
      <g data-facet="2"><polygon points="380,420 520,20 760,300" fill={`url(#${id}b)`} /><polygon points="520,520 760,300 700,590" fill={`url(#${id}a)`} opacity=".7" /></g>
      <g data-facet="3"><polygon points="60,420 380,420 220,590" fill={`url(#${id}c)`} opacity=".6" /></g>
    </svg>
  )
}

/* ---------- mockup ponsel (HTML/CSS: HD di semua kepadatan layar) ---------- */
/** Tangkapan layar asli aplikasi dalam bingkai ponsel. */
function Shot({ src, alt, className = '', w }: { src: string; alt: string; className?: string; w?: number }) {
  return <div className={'mm-shot ' + className} style={w ? ({ ['--w' as string]: w + 'px' }) : undefined}><img src={src} alt={alt} loading="lazy" decoding="async" /></div>
}

const GALLERY: [string, string, string, boolean?][] = [
  ['/shots/beranda.webp', 'Ringkasan', 'Total aset, aksi cepat, statistik bulan ini, tema Titik Matriks'],
  ['/shots/transaksi.webp', 'Transaksi', 'Cari, ubah, atau hapus riwayat transaksi'],
  ['/shots/analisis.webp', 'Analisis', 'Proporsi kategori, tren, dan anggaran'],
  ['/shots/aset.webp', 'Rekening & kantong', 'Saldo tiap rekening dan kantong tabungan'],
  ['/shots/investasi.webp', 'Investasi', 'Nilai pasar kripto dan ETF, untung rugi berjalan'],
  ['/shots/utang.webp', 'Utang & piutang', 'Bayar sebagian, lihat sisa dan jatuh tempo'],
  ['/shots/pasangan-beranda.webp', 'Ruang Pasangan', 'Kas bersama, target impian, dan belanja berdua'],
  ['/shots/pasangan-uang.webp', 'Uang berdua', 'Catat transaksi bersama yang terlihat oleh pasangan'],
  ['/shots/pasangan-kesehatan.webp', 'Skor keuangan berdua', 'Nilai kesehatan keuangan beserta saran singkat'],
  ['/shots/pasangan-impian.webp', 'Target impian', 'Tabungan bersama untuk liburan atau uang muka rumah'],
  ['/shots/defi.webp', 'DeFi Wallet', 'Saldo TRX, USDT, dan jaringan lain dalam satu layar'],
  ['/shots/defi-usdt.webp', 'Kirim USDT (TRC-20)', 'Biaya dibayar dengan TRX, alamat dan nominal diperiksa dulu'],
  ['/shots/defi-kirim.webp', 'Kirim aset', 'Periksa dulu, lalu konfirmasi dengan sidik jari atau PIN'],
  ['/shots/widget.webp', 'Widget layar utama', 'Lihat saldo dan catat tanpa membuka aplikasi', true],
]

/* ---------- obrolan asisten AI ---------- */
const CHAT: ['me' | 'ai', string][] = [
  ['me', 'Pengeluaranku 6 bulan terakhir naik di mana?'],
  ['ai', 'Hiburan naik 42% dibanding rata-rata 5 bulan sebelumnya. Makan stabil, transport turun 12%.'],
  ['me', 'Kapan aku paling boros?'],
  ['ai', 'Hari Sabtu. Akhir pekan menyumbang 38% pengeluaran bulan ini, paling banyak di subkategori Kopi.'],
  ['me', 'Dana daruratku cukup berapa lama?'],
  ['ai', 'Saldo rekening dan kantong cukup untuk 2,4 bulan pengeluaran. Minggu ini, batasi Hiburan Rp 150.000 supaya target tabungan Rp 1,7 jt tercapai.'],
]

/** Tiga fitur yang paling sering dipakai, ditampilkan lebih besar. */
const LEAD_FEATURES: [ReactNode, string, string][] = [
  [I.sync, 'Sinkron HP ⇄ web', 'Catat di ponsel, periksa di laptop. Keduanya memakai data dari akun yang sama.'],
  [I.doc, 'Utang & piutang', 'Catat pinjaman beserta rekening, tanggal, dan jamnya. Bayar sebagian atau tambah nominalnya kapan saja.'],
  [I.bell, 'Anggaran & pengingat', 'Pasang batas bulanan dan lihat jatah harian Anda. Pengingat muncul sebelum tagihan jatuh tempo.'],
]

const FEATURES: [ReactNode, string, string][] = [
  [I.calendar, 'Planner', 'Timeline tagihan, transaksi berulang, dan jatuh tempo utang atau piutang per minggu atau bulan, dengan penanda hari ini.'],
  [I.moon, 'Dasbor siang & malam', 'Tampilan monokrom yang tenang. Ganti mode siang atau malam dengan transisi halus.'],
  [I.piggy, 'Kantong tabungan', 'Pisahkan dana darurat, liburan, atau DP rumah. Tiap kantong punya target dan progresnya sendiri.'],
  [I.chart, 'Analisis & tren', 'Proporsi pengeluaran per kategori, tren 30 hari, dan perbandingan dengan bulan lalu.'],
  [I.grid, 'Widget layar utama', 'Saldo, catat cepat, anggaran, transaksi terakhir, dan pengingat tanpa membuka aplikasi.'],
  [I.doc, 'Ekspor laporan', 'Unduh laporan ke Excel, PDF, atau CSV dari HP maupun dasbor web.'],
  [I.cloud, 'Cadangan otomatis', 'Data dicadangkan otomatis ke Google Drive dan cloud DRACK. Pulihkan dari sana kapan pun perlu.'],
  [I.doc, 'Scan nota dengan AI', 'Foto struk dari kamera atau galeri, lalu Klepon mengisi nominal, tanggal, dan kategorinya. Anda memeriksa dulu sebelum menyimpan.'],
  [I.grid, 'Template kartu bank', 'Pilih tampilan kartu rekening seperti kartu bank sungguhan, mis. Mandiri Gold atau BRI Simpedes. Tersedia di aplikasi Android.'],
  [I.grid, 'Subkategori & anggaran', 'Buat subkategori dengan ikon sendiri dan pasang batas anggaran sampai ke subkategori.'],
  [I.sun, 'Tema & mode terang gelap', 'Mode terang, dua nada, atau gelap, plus tema lucu, Thumbelina, Alam Live, Liquid Glass Penuh, dan Tema Kustom, di aplikasi maupun dasbor web.'],
]

const SECURITY: [ReactNode, string, string][] = [
  [I.lock, 'PIN 6 digit', 'Salah PIN berulang kali, aplikasi terkunci makin lama.'],
  [I.finger, 'Biometrik', 'Buka aplikasi dengan biometrik perangkat. Kiriman kripto juga minta sidik jari atau PIN.'],
  [I.key, 'Android Keystore', 'Frasa pemulihan dienkripsi di ponsel Anda dan tidak pernah dikirim ke server.'],
  [I.shield, 'Akses khusus pemilik', 'Dasbor web keluar sendiri setelah 30 menit tidak dipakai. Situs memakai kebijakan keamanan yang ketat.'],
]

/** Latar hidup Alam Live di pratinjau: lanskap piksel yang sama dengan aplikasi & dasbor, ikut jam dan cuaca. Dipasang hanya saat tema Alam dipilih. */
function TemaSky() {
  const ref = useRef<HTMLCanvasElement>(null)
  const { wx } = useLocalWeather()
  const wxRef = useRef(wx); wxRef.current = wx
  useEffect(() => {
    if (!ref.current) return
    const ctl = pixelSky(ref.current, { hour: nowHour, weather: () => wxRef.current, reduce: window.matchMedia('(prefers-reduced-motion: reduce)').matches })
    return () => ctl.stop()
  }, [])
  return <canvas ref={ref} className="mm-tema-sky" aria-hidden="true" />
}

/** Etalase tema: isinya sama dengan pemilih tema di aplikasi (Lucu, Karakter + Tema Kustom, Alam Live, Liquid Glass Penuh). */
function ThemeShowcase() {
  const [group, setGroup] = useState<string>(APP_THEME_GROUPS[0])
  const [id, setId] = useState('stroberi')
  const [night, setNight] = useState(false)
  const [cAccent, setCAccent] = useState('#2E9BEA')
  const [cBg, setCBg] = useState('#EFF5FF')
  const h = nowHour()
  const skyNight = h < 5.5 || h >= 19
  const byId = (x: string) => [...THEMES, MATRIKS].find((y) => y.id === x)!
  const t = id === 'custom' ? customTheme(cAccent, cBg)
    : id === 'thumbelina' && night ? byId('thumbelinamalam')
    : id === 'alam' && skyNight ? byId('alammalam')
    : byId(id)
  const list = PICKER_THEMES.filter((x) => x.group === group)
  const ink = heroInk(t)
  const heroBg = t.fx === 'rainbow' ? `linear-gradient(115deg, ${RAINBOW.join(', ')})` : t.hero
  const pick = (g: string) => { setGroup(g); setId(PICKER_THEMES.find((x) => x.group === g)!.id) }
  const freeNames = PICKER_THEMES.filter((x) => x.free).map((x) => tr(x.name)).join(' & ')
  return (
    <section id="tema" className="mm-sec mm-tema-sec">
      <div className="mm-wrap mm-split-in">
        <div className="mm-copy">
          <h2 data-anim="up">{tr('Pilih tema')} {tr('sesukamu')}</h2>
          <p className="mm-p">{tr('Mode terang, dua nada, atau gelap, plus tema: lucu, Thumbelina, Alam Live yang hidup mengikuti jam dan cuaca, Liquid Glass Penuh, Titik Matriks, sampai Tema Kustom dengan warnamu sendiri. {free} gratis, sisanya untuk DRACK Pro. Berlaku sama di aplikasi dan dasbor web.').replace('{free}', freeNames)}</p>
          <div className="mm-tema-tabs" role="tablist">
            {APP_THEME_GROUPS.map((g) => <button key={g} type="button" role="tab" aria-selected={g === group} className={g === group ? 'on' : ''} onClick={() => pick(g)}>{tr(g)}</button>)}
          </div>
          <div className="mm-tema-chips" role="radiogroup" aria-label={tr('Tema') + ' ' + tr(group)}>
            {list.map((x) => (
              <button key={x.id} type="button" role="radio" aria-checked={x.id === id} className={x.id === id ? 'on' : ''} onClick={() => setId(x.id)}>
                <i className={'sw-' + (x.fx ?? 'plain')} style={{ background: x.fx === 'rainbow' ? `linear-gradient(90deg, ${RAINBOW.join(', ')})` : x.hero }} />{tr(x.name)}{!x.free && <em>Pro</em>}
              </button>
            ))}
            {group === 'Karakter' && (
              <button type="button" role="radio" aria-checked={id === 'custom'} className={id === 'custom' ? 'on' : ''} onClick={() => setId('custom')}>
                <i style={{ background: `linear-gradient(135deg, ${cAccent} 50%, ${cBg} 50%)` }} />{tr('Tema Kustom')}<em>Pro</em>
              </button>
            )}
          </div>
          {id === 'thumbelina' && (
            <div className="mm-tema-opt" role="group" aria-label={tr('Mode Thumbelina')}>
              <button type="button" aria-pressed={!night} className={!night ? 'on' : ''} onClick={() => setNight(false)}>{tr('Terang')}</button>
              <button type="button" aria-pressed={night} className={night ? 'on' : ''} onClick={() => setNight(true)}>{tr('Gelap')}</button>
            </div>
          )}
          {id === 'alam' && <p className="mm-tema-note">{tr('Pagi, siang, senja, dan malam berganti sendiri mengikuti jam. Hujan dan mendung ikut cuaca di lokasimu.')}</p>}
          {id === 'titik' && <p className="mm-tema-note">{tr('Layar hitam dengan huruf titik (font Doto) dan aksen merah. Tersedia di aplikasi Android, belum di dasbor web.')}</p>}
          {id === 'lgfull' && <p className="mm-tema-note">{tr('Semua kartu jadi kaca bening yang membiaskan wallpaper di belakangnya.')}</p>}
          {id === 'custom' && (
            <div className="mm-tema-pick">
              <label><input type="color" value={cAccent} onChange={(e) => setCAccent(e.target.value.toUpperCase())} />{tr('Warna utama')}</label>
              <label><input type="color" value={cBg} onChange={(e) => setCBg(e.target.value.toUpperCase())} />{tr('Warna latar')}</label>
            </div>
          )}
        </div>
        <div className="mm-art">
          <div className={'mm-tema-prev fx-' + (t.fx ?? 'plain') + (t.dark ? ' dark' : '')} style={{ background: t.bg, color: t.ink }} aria-label={tr('Pratinjau tema') + ' ' + tr(t.name)}>
            {t.fx === 'nature' && <TemaSky />}
            <div className="mm-tema-hero" style={{ background: heroBg, color: ink, ['--h' as string]: t.hero }}>
              <small style={{ opacity: 0.8 }}>{tr('Total Nilai Aset')}</small>
              <b>Rp 53.103.000</b>
              <span style={{ background: t.cta, color: t.ctaInk }}>+ {tr('Catat Transaksi')}</span>
              {t.mascot && <Mascot id={t.mascot} size={84} className="mm-tema-masc" />}
            </div>
            <div className="mm-tema-card" style={{ background: t.card }}>
              {[['Kopi', '- Rp 28.000'], ['Makan siang', '- Rp 33.000'], ['Gaji', '+ Rp 8.500.000']].map(([a, b], i) => (
                <div key={a} style={{ borderColor: t.ink + '1A' }}><span>{tr(a)}</span><b style={{ color: i === 2 ? t.accent : t.ink }}>{b}</b></div>
              ))}
              <p style={{ color: t.dim }}>{tr(t.name)} · {tr(t.group)}</p>
            </div>
          </div>
        </div>
      </div>
      <div className="mm-wrap mm-wid">
        <div className="mm-copy" id="widget">
          <h3 data-anim="up">{tr('Widget ikut tema')}</h3>
          <p className="mm-p">{tr('Widget layar utama ikut warna tema yang Anda pakai, termasuk gradasi. Tema berganti, widget ikut berganti.')}</p>
        </div>
        <div className="mm-wid-row" aria-hidden="true">
          <div className="mm-wid w-hero" style={{ background: heroBg, color: ink }}>
            <small>{tr('Saldo')}</small><b>Rp 53.103.000</b>
          </div>
          <div className="mm-wid w-hero w-quick" style={{ background: heroBg, color: ink }}>
            <small>{tr('Catat cepat')}</small>
            <div>{['−', '+', '⇄'].map((c) => <i key={c} style={{ background: ink + '26', color: ink }}>{c}</i>)}</div>
          </div>
          <div className="mm-wid" style={{ background: t.card, color: t.ink }}>
            <small style={{ color: t.dim }}>{tr('Anggaran Makan')}</small><b>60%</b>
            <u style={{ background: t.ink + '1A' }}><s style={{ background: t.accent }} /></u>
            <small style={{ color: t.dim }}>{tr('Sisa Rp 600.000')}</small>
          </div>
          <div className="mm-wid" style={{ background: t.card, color: t.ink }}>
            <small style={{ color: t.dim }}>{tr('Transaksi terakhir')}</small>
            <p><span>Kopi</span><span>- 28.000</span></p>
            <p><span>Gaji</span><span style={{ color: t.accent }}>+ 8.500.000</span></p>
          </div>
        </div>
      </div>
    </section>
  )
}

export default function Landing() {
  const root = useRef<HTMLDivElement>(null)
  // Tema: pilihan tersimpan (sama dengan dasbor), atau ikuti setelan perangkat
  const [dark, setDark] = useState(() => {
    const saved = localStorage.getItem('drack_theme')
    return saved ? saved === 'dark' : window.matchMedia('(prefers-color-scheme: dark)').matches
  })
  const [pastHero, setPastHero] = useState(false)
  useEffect(() => (root.current ? initLandingMotion(root.current) : undefined), [])
  // Scroll halus (Lenis) + nav menempel muncul setelah melewati hero
  useEffect(() => {
    const reduce = window.matchMedia('(prefers-reduced-motion: reduce)').matches
    const lenis = reduce ? null : new Lenis({ smoothWheel: true, anchors: true, lerp: 0.07, wheelMultiplier: 0.9, touchMultiplier: 1.2 })
    let raf = 0
    const loop = (t: number) => { lenis?.raf(t); raf = requestAnimationFrame(loop) }
    if (lenis) raf = requestAnimationFrame(loop)
    const onScroll = () => setPastHero(window.scrollY > window.innerHeight * 0.85)
    onScroll(); window.addEventListener('scroll', onScroll, { passive: true })
    return () => { cancelAnimationFrame(raf); lenis?.destroy(); window.removeEventListener('scroll', onScroll) }
  }, [])
  useEffect(() => {
    document.title = 'DRACK Wallet: keuangan pribadi & dompet kripto dalam satu aplikasi'
  }, [])
  useEffect(() => {
    document.body.classList.toggle('light', !dark)
    document.body.style.background = dark ? '#070A12' : '#ffffff'
    document.querySelector('meta[name=theme-color]')?.setAttribute('content', dark ? '#070A12' : '#ffffff')
    return () => { document.body.style.background = '' }
  }, [dark])
  const toggleTheme = (e?: { clientX: number; clientY: number }) => switchTheme(() => { const d = !dark; setDark(d); localStorage.setItem('drack_theme', d ? 'dark' : 'light') }, e)

  return (
    <div className={'mm lgp' + (dark ? ' dark' : '')} ref={root}>
      <nav className={'mm-nav mm-nav-float' + (pastHero ? ' show' : '')} aria-hidden={!pastHero}>
        <div className="mm-wrap mm-nav-in">
          <a className="mm-brand" href="/"><img src="/logo.png" alt="" width={34} height={34} />{tr('DRACK Wallet')}</a>
          <div className="mm-links"><a href="#dasbor">{tr('Dasbor')}</a><a href="#fitur">{tr('Fitur')}</a><a href="#galeri">{tr('Tampilan')}</a><a href="#tema">{tr('Tema')}</a><a href="#widget">{tr('Widget')}</a><a href="#defi">{tr('DeFi Wallet')}</a><a href="#klepon">{tr('Klepon AI')}</a><a href="#keamanan">{tr('Keamanan')}</a></div>
          <button type="button" className="mm-theme" onClick={(e) => toggleTheme(e)} tabIndex={pastHero ? 0 : -1} aria-label={dark ? tr('Ganti ke mode terang') : tr('Ganti ke mode gelap')} title={dark ? tr('Mode terang') : tr('Mode gelap')}>
            <span className="mm-theme-ic">{dark ? <Line d={I.sun} size={18} /> : <Line d={I.moon} size={18} />}</span>
          </button>
          <a className="mm-btn-pill" href="/app" tabIndex={pastHero ? 0 : -1}>{tr('Masuk')}</a>
        </div>
      </nav>

      {/* HERO: lanskap pixel adaptif (jam + cuaca) dengan Liquid Glass */}
      <AdaptiveHero dark={dark} onToggleTheme={toggleTheme} />

      {/* CATAT */}
      <section className="mm-sec mm-split">
        <div className="mm-wrap mm-split-in">
          <div className="mm-art mm-art-tri">
            <div className="mm-tri" data-par="tri" />
            <Shot className="solo" src="/shots/beranda.webp" alt={tr('Layar ringkasan DRACK Wallet di ponsel')} w={300} />
          </div>
          <div className="mm-copy">
            <h2 data-anim="up">{tr('Catat transaksi, lalu lihat')} {tr('semua saldo')} {tr('di satu layar')}</h2>
            <div className="mm-duo" data-anim="stagger">
              <div><h3>{tr('Pengeluaran, pemasukan, transfer')}</h3><p>{tr('Catat dari beranda, widget, atau dasbor web. Transfer antar-rekening mengubah saldo kedua rekening sekaligus.')}</p></div>
              <div><h3>{tr('Kategori & rekening Anda sendiri')}</h3><p>{tr('Buat kategori dan subkategori dengan ikon pilihan Anda, lalu tambahkan rekening bank, e-wallet, atau tunai.')}</p></div>
            </div>
            <p className="mm-note">{tr('Aplikasi Android dan dasbor web memakai akun yang sama. Data tersimpan di cloud, jadi yang Anda catat di HP juga muncul di laptop.')}</p>
          </div>
        </div>
      </section>

      {/* DASBOR WEB TERBARU */}
      <section id="dasbor" className="mm-sec mm-dash-sec">
        <div className="mm-wrap">
          <div className="mm-sec-head" data-anim="up"><h2>{tr('Di laptop,')} {tr('semua angka di satu layar')}</h2>
            <p className="mm-p">{tr('Total aset, pemasukan, pengeluaran, anggaran, dan transaksi terbaru, masing-masing di kartunya sendiri. Ada mode terang dan gelap.')}</p></div>
          <div className="mm-browser" data-anim="up">
            <div className="mm-browser-bar"><i /><i /><i /><span>{tr('drack.site/app')}</span></div>
            <img src={dark ? '/shots/dasbor-dark.webp' : '/shots/dasbor-light.webp'} alt={tr('Dasbor web DRACK Wallet: ringkasan keuangan dalam kartu-kartu')} width={1920} height={1200} loading="lazy" decoding="async" />
          </div>
          <div className="mm-dash-cta" data-anim="up"><a className="mm-btn-pill lg" href="/app">{tr('Buka dasbor')}</a></div>
        </div>
      </section>

      {/* GALERI LAYAR ASLI */}
      <section id="galeri" className="mm-sec mm-gallery-sec">
        <div className="mm-wrap">
          <div className="mm-sec-head" data-anim="up"><h2>{tr('Sama rapinya di')} {tr('layar kecil')}</h2>
            <p className="mm-p">{tr('Dasbor web yang dibuka di ponsel, ditambah DeFi Wallet dan widget dari aplikasi Android. Geser ke samping untuk melihat semuanya.')}</p></div>
          <div className="mm-gallery" data-anim="grid">
            {GALLERY.map(([src, t, d, wide]) => (
              <figure key={src}>
                <Shot src={src} alt={'Layar ' + t} className={wide ? 'wide' : ''} w={wide ? undefined : 230} />
                <figcaption>{tr(t)}<small>{tr(d)}</small></figcaption>
              </figure>
            ))}
          </div>
        </div>
      </section>

      <ThemeShowcase />

      {/* GRID FITUR */}
      <section id="fitur" className="mm-sec mm-grid-sec">
        <div className="mm-wrap">
          <div className="mm-sec-head" data-anim="up"><h2>{tr('Fitur untuk')} {tr('urusan uang sehari-hari')}</h2></div>
          <div className="mm-feat-lead" data-anim="grid">
            {LEAD_FEATURES.map(([ic, t, d]) => (
              <article className="mm-feat card mm-feat-lead-card" key={t}><div className="mm-feat-ic"><Line d={ic} /></div><h3>{tr(t)}</h3><p>{tr(d)}</p></article>
            ))}
          </div>
          <ul className="mm-flist" data-anim="grid">
            {FEATURES.map(([ic, t, d]) => (
              <li key={t}><span className="mm-flist-ic" aria-hidden="true"><Line d={ic} size={18} /></span><div><h3>{tr(t)}</h3><p>{tr(d)}</p></div></li>
            ))}
          </ul>
        </div>
      </section>

      {/* INVESTASI */}
      <section id="investasi" className="mm-sec mm-split">
        <div className="mm-wrap mm-split-in">
          <div className="mm-copy">
            <h2 data-anim="up">{tr('Kripto, saham, ETF, dan emas,')} {tr('nilainya ikut harga live')}</h2>
            <p className="mm-p">{tr('Masukkan jumlah koin atau unit yang Anda punya. DRACK menghitung nilainya dari harga pasar terbaru dan menjumlahkannya ke Total Nilai Aset di beranda.')}</p>
            <div className="mm-quad" data-anim="stagger">
              <div><h3>{tr('40+ kripto')}</h3><p>{tr('BTC, ETH, SOL, Hyperliquid (HYPE), dan koin populer lain, lengkap dengan logonya.')}</p></div>
              <div><h3>{tr('Saham & ETF')}</h3><p>{tr('Saham IDX dan AS seperti BBCA, AAPL, NVDA, serta ETF seperti SPY dan QQQ.')}</p></div>
              <div><h3>{tr('Emas digital')}</h3><p>{tr('Catat dalam gram, harga per gram dihitung dari harga emas dunia.')}</p></div>
              <div><h3>{tr('Untung & rugi')}</h3><p>{tr('Isi harga beli rata-rata untuk melihat untung atau rugi tiap aset.')}</p></div>
            </div>
          </div>
          <div className="mm-art">
            <div className="mm-hold" data-anim="up">
              <div className="mm-hold-head"><b>{tr('Investasi')}</b><span>{tr('Nilai pasar')} <b>Rp 39.910.000</b></span></div>
              {HOLD_DEMO.map(([logo, sym, name, qty, value, chg]) => (
                <div className="mm-hold-row" key={sym}>
                  {logo ? <img src={logo} alt="" width={36} height={36} loading="lazy" /> : <span className={'mm-hold-badge ' + (sym === 'XAU' ? 'gold' : '')}>{sym}</span>}
                  <div className="mm-hold-name"><b>{sym}</b><small>{name} · {qty}</small></div>
                  <div className="mm-hold-val"><b>{value}</b><small className={chg.startsWith('+') ? 'up' : 'down'}>{chg}</small></div>
                </div>
              ))}
              <small className="mm-hold-note">{tr('Data contoh. Harga diperbarui otomatis di aplikasi.')}</small>
            </div>
          </div>
        </div>
      </section>

      {/* PASANGAN */}
      <section id="pasangan" className="mm-sec mm-split">
        <div className="mm-wrap mm-split-in">
          <div className="mm-art">
            <div className="mm-browser" data-anim="up" style={{ marginTop: 0 }}>
              <div className="mm-browser-bar"><i /><i /><i /><span>{tr('drack.site/app')}</span></div>
              <img src="/shots/pasangan.webp" alt={tr('Ruang Pasangan: saldo kas bersama dan transaksi berdua dengan pembagian patungan')} width={1920} height={1200} loading="lazy" decoding="async" />
            </div>
          </div>
          <div className="mm-copy">
            <h2 data-anim="up">{tr('Atur keuangan')} {tr('bareng pasangan')}</h2>
            <p className="mm-p">{tr('Undang pasangan dengan kode, lalu kelola uang berdua di Ruang Pasangan. Semua yang dicatat salah satu dari Anda langsung terlihat di HP dan web pasangan.')}</p>
            <div className="mm-quad" data-anim="stagger">
              <div><h3>{tr('Kas, rekening & kantong bersama')}</h3><p>{tr('Saldo kas berdua, rekening bank dan e-wallet seperti di akun pribadi, plus kantong untuk dapur atau tagihan. Tiap belanja bisa dipotong dari rekening yang dipilih.')}</p></div>
              <div><h3>{tr('Investasi bersama')}</h3><p>{tr('Catat kripto, saham, ETF, dan emas berdua di tab Akun, nilainya ikut harga live. Tersedia di aplikasi Android.')}</p></div>
              <div><h3>{tr('Bagi adil')}</h3><p>{tr('Tiap pengeluaran bisa patungan 50:50, proporsional gaji, atau dibayar penuh satu orang.')}</p></div>
              <div><h3>{tr('Target impian')}</h3><p>{tr('DP rumah, liburan, atau dana nikah, dengan progres dan saran setoran per bulan.')}</p></div>
              <div><h3>{tr('Daftar belanja')}</h3><p>{tr('Satu daftar berdua. Barang yang dicentang dan diberi harga langsung tercatat sebagai pengeluaran.')}</p></div>
              <div><h3>{tr('Obrolan terenkripsi')}</h3><p>{tr('Pesan dan stiker dienkripsi ujung-ke-ujung di perangkat. Server tidak bisa membacanya. Transaksi bisa dibagikan ke obrolan dengan satu ketuk.')}</p></div>
              <div><h3>{tr('Bagi tugas & skor berdua')}</h3><p>{tr('Atur siapa mengerjakan apa, pasang tenggat dan pengingat, lalu pantau skor keuangan berdua.')}</p></div>
              <div><h3>{tr('Bilah bawah khusus berdua')}</h3><p>{tr('Di Ruang Pasangan bilah bawah berganti: Beranda, Uang, Akun, Obrolan, dan Menu. Satu ketukan di pojok atas kembali ke ruang pribadi.')}</p></div>
            </div>
          </div>
        </div>
      </section>

      {/* DEFI */}
      <section id="defi" className="mm-sec mm-split mm-defi">
        <Facets className="fx-soft" />
        <div className="mm-wrap mm-split-in">
          <div className="mm-copy">
            <h2 data-anim="up">{tr('Dompet kripto non-kustodian:')} {tr('kuncinya Anda yang pegang')}</h2>
            <p className="mm-p">{tr('Buat atau impor frasa pemulihan, lalu terima dan kirim aset di 11 jaringan. Frasa pemulihan dienkripsi dengan Android Keystore dan tidak pernah dikirim ke server.')}</p>
            <div className="mm-nets" data-anim="nets">
              {NETS.map(([id, n, src]) => <figure key={id}><img src={src ?? `/net/${id}.png`} alt="" width={48} height={48} loading="lazy" /><figcaption>{n}</figcaption></figure>)}
            </div>
            <p className="mm-small">{tr('Bitcoin, TRON (TRX dan USDT TRC-20), dan XRP juga didukung. Biaya kirim USDT dibayar dengan TRX dan isi transaksi diperiksa di HP sebelum ditandatangani.')}</p>
            <p className="mm-small">{tr('Kaspa memakai SDK resmi rusty-kaspa. Setiap pengiriman dikonfirmasi sidik jari atau PIN. Saldo juga bisa dipantau dari dasbor web.')}</p>
            <div><a className="mm-btn-pill" href="/app">{tr('Pantau di dasbor web')}</a></div>
          </div>
          <div className="mm-art"><Shot className="solo tilt" src="/shots/defi.webp" alt={tr('Layar DeFi Wallet aplikasi DRACK')} w={300} /></div>
        </div>
      </section>

      {/* ASISTEN AI */}
      <section id="klepon" className="mm-sec mm-split">
        <div className="mm-wrap mm-split-in">
          <div className="mm-art">
            <div className="mm-chat-panel">
              <div className="mm-chat-head"><span className="mm-ai-ava"><Line d={I.spark} size={16} /></span><div><b>{tr('Klepon 2.0')}</b><small>{tr('Contoh percakapan dengan data demo')}</small></div></div>
              <div className="mm-chat">{CHAT.map(([who, t], i) => <div key={i} className={'mm-bub ' + who} data-bubble>{tr(t)}</div>)}</div>
            </div>
          </div>
          <div className="mm-copy">
            <h2 data-anim="up">{tr('Tanya Klepon soal')} {tr('uang Anda sendiri')}</h2>
            <p className="mm-p">{tr('Klepon 2.0 membaca catatan Anda sampai 6 bulan ke belakang, lalu menyusun skor, pola belanja, dan rencana aksi per minggu. Anda juga bisa bertanya langsung dengan bahasa sehari-hari.')}</p>
            <div className="mm-quad" data-anim="stagger">
              <div><h3>{tr('Tren 6 bulan')}</h3><p>{tr('Kategori yang naik atau turun dibanding rata-rata bulan-bulan sebelumnya.')}</p></div>
              <div><h3>{tr('Pola belanja')}</h3><p>{tr('Hari paling boros, subkategori terbesar, transaksi tidak biasa, dan tagihan berulang.')}</p></div>
              <div><h3>{tr('Utang & dana darurat')}</h3><p>{tr('Sisa utang dan piutang, serta berapa bulan saldo Anda bisa menutup pengeluaran.')}</p></div>
              <div><h3>{tr('Rencana aksi')}</h3><p>{tr('Batas belanja per minggu, target tabungan, dan jatah aman per hari.')}</p></div>
            </div>
            <p className="mm-note">{tr('Di aplikasi Android, ketuk tombol bulat Klepon di layar Analisis untuk bertanya langsung soal keuangan bulan ini.')}</p>
          </div>
        </div>
      </section>

      {/* KEAMANAN */}
      <section id="keamanan" className="mm-sec mm-security mm-security-split">
        <div className="mm-wrap">
          <div className="mm-sec-head" data-anim="up"><h2>{tr('Data Anda')} {tr('hanya untuk Anda')}</h2>
            <p className="mm-p">{tr('Data keuangan hanya bisa dibuka oleh pemilik akun. Aturan basis data diuji otomatis, dan semua koneksi memakai HTTPS.')}</p></div>
          <div className="mm-sec-cards" data-anim="grid">
            {SECURITY.map(([ic, t, d]) => <article className="mm-feat card" key={t}><div className="mm-feat-ic"><Line d={ic} /></div><h3>{tr(t)}</h3><p>{tr(d)}</p></article>)}
          </div>
        </div>
      </section>

      {/* CTA */}
      <section className="mm-cta">
        <div className="mm-wrap mm-cta-in" data-anim="up">
          <div><h2>{tr('Akun DRACK di ponsel juga berlaku di web')}</h2><p>{tr('Yang belum punya akun bisa mendaftar dari halaman yang sama.')}</p></div>
          <a className="mm-btn-pill lg" href="/app">{tr('Masuk ke dasbor')}</a>
        </div>
      </section>

      <footer className="mm-foot">
        <div className="mm-wrap">
          <div className="mm-foot-top">
            <div><a className="mm-brand" href="/"><img src="/logo.png" alt="" width={34} height={34} />{tr('DRACK Wallet')}</a><p>{tr('Catatan keuangan pribadi dan dompet kripto non-kustodian dalam satu aplikasi. Nilai aset kripto bisa naik turun tajam. Simpan frasa pemulihan Anda secara offline, karena kami tidak menyimpannya dan tidak bisa memulihkannya untuk Anda.')}</p></div>
            <div className="mm-foot-links"><a href="#fitur">{tr('Fitur')}</a><a href="#defi">{tr('DeFi Wallet')}</a><a href="#keamanan">{tr('Keamanan')}</a><a href="/privasi">{tr('Kebijakan Privasi')}</a><a href="/syarat">{tr('Syarat & Ketentuan')}</a><a href="mailto:support@drack.site">support@drack.site</a><a href="/app">{tr('Masuk')}</a></div>
          </div>
          <div className="mm-foot-bot"><span>© {new Date().getFullYear()} PT DRACK THINGS INDONESIA. {tr('Hak cipta dilindungi.')}</span><span>{tr('drack.site')}</span></div>
        </div>
      </footer>
    </div>
  )
}
