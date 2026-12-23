import { RAINBOW, THEMES as GEN, type ThemeDef as GenDef } from './themes.gen.ts'
import { contrast } from './brands.ts'

export { MASCOTS, RAINBOW, type MascotShape } from './themes.gen.ts'
export type ThemeDef = Omit<GenDef, 'fx'> & { fx: GenDef['fx'] | 'lgfull' | 'nature' | 'dotmatrix' }

/** Tema yang sama dengan aplikasi Android tapi belum ada di generator:
 *  Liquid Glass Penuh (kaca bening di atas wallpaper gelombang) dan Alam Live (lanskap piksel hidup mengikuti jam & cuaca). */
const EXTRA: ThemeDef[] = [
  { id: 'lgfull', name: 'Liquid Glass Penuh', group: 'Kaca', dark: false, free: true, mascot: null, fx: 'lgfull', grad: null, bg: '#CFE2FF', card: '#FFFFFF', ink: '#0B1B33', dim: '#3F5575', accent: '#2F6AE0', hero: '#3B6FE0', cta: '#2B63D9', ctaInk: '#FFFFFF' },
  { id: 'alam', name: 'Alam Live', group: 'Alam', dark: false, free: false, mascot: null, fx: 'nature', grad: null, bg: '#8EC9F5', card: '#FFFFFF', ink: '#10243A', dim: '#47607A', accent: '#2479B3', hero: '#1F6FA8', cta: '#1F6FA8', ctaInk: '#FFFFFF' },
  { id: 'alammalam', name: 'Alam Live Malam', group: 'Alam', dark: true, free: false, mascot: null, fx: 'nature', grad: null, bg: '#0B1630', card: '#16223C', ink: '#E8F0FF', dim: '#9FB0CC', accent: '#7FB6FF', hero: '#1D3A66', cta: '#7FB6FF', ctaInk: '#081426' },
]
/** Titik Matriks (Android): hanya dipakai di etalase landing. Belum ada di dasbor web, jadi tidak masuk THEMES. */
export const MATRIKS: ThemeDef = { id: 'titik', name: 'Titik Matriks', group: 'Minimal', dark: true, free: true, mascot: null, fx: 'dotmatrix', grad: null, bg: '#000000', card: '#151515', ink: '#F2F2F2', dim: '#9E9E9E', accent: '#E0301E', hero: '#151515', cta: '#E0301E', ctaInk: '#FFFFFF' }
export const THEMES: ThemeDef[] = [...GEN, ...EXTRA]
export const THEME_GROUPS = ['Lucu', 'Karakter', 'Alam', 'Profesional', 'Kaca', 'Gradasi'] as const

/** Tema yang masih ditawarkan aplikasi Android (sama dengan KEPT_THEME_IDS di CustomTheme.kt). */
export const APP_THEME_IDS = ['stroberi', 'matcha', 'boba', 'kapas', 'rainbow', 'thumbelina', 'thumbelinamalam', 'alam', 'alammalam', 'lgfull'] as const
export const APP_THEME_GROUPS = ['Lucu', 'Karakter', 'Alam', 'Kaca'] as const
/** Isi pemilih tema seperti di aplikasi: varian malam tidak tampil sendiri (Thumbelina lewat terang/gelap, Alam Live ikut jam). */
export const PICKER_THEMES = THEMES.filter((t) => (APP_THEME_IDS as readonly string[]).includes(t.id) && t.id !== 'thumbelinamalam' && t.id !== 'alammalam')

const hexLum = (h: string) => { const n = parseInt(h.slice(1), 16), c = [n >> 16, (n >> 8) & 255, n & 255].map((v) => { v /= 255; return v <= 0.03928 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4 }); return 0.2126 * c[0] + 0.7152 * c[1] + 0.0722 * c[2] }
const lerpHex = (a: string, b: string, t: number) => { const x = parseInt(a.slice(1), 16), y = parseInt(b.slice(1), 16); return '#' + [16, 8, 0].map((s) => Math.round(((x >> s) & 255) * (1 - t) + ((y >> s) & 255) * t).toString(16).padStart(2, '0')).join('') }
/** Tema Kustom: dua warna pilihan pengguna, sisanya diturunkan (sama dengan buildCustomTheme di aplikasi). */
export function customTheme(accent: string, bg: string): ThemeDef {
  const dark = hexLum(bg) < 0.5
  const ink = dark ? '#F2F4F8' : '#14181F'
  return { id: 'custom', name: 'Tema Kustom', group: 'Karakter', dark, free: false, mascot: null, fx: null, grad: null,
    bg, card: dark ? lerpHex(bg, '#FFFFFF', 0.08) : lerpHex(bg, '#FFFFFF', 0.75), ink, dim: lerpHex(ink, bg, 0.45), accent, hero: accent, cta: accent, ctaInk: hexLum(accent) > 0.5 ? '#111111' : '#FFFFFF' }
}

/** Tema kustom yang berlaku: hanya tema gratis, atau semua tema untuk akun Pro. */
/** Pasangan terang/gelap yang berganti sendiri: Thumbelina ikut mode gelap, Alam Live ikut jam (malam). */
const DARK_PAIR: Record<string, string> = { thumbelina: 'thumbelinamalam', alam: 'alammalam' }
export const baseThemeId = (id: string) => Object.entries(DARK_PAIR).find(([, v]) => v === id)?.[0] ?? id
export const hasDarkPair = (id: string) => baseThemeId(id) in DARK_PAIR
export const CUSTOM_ID = 'custom'
export interface ThemeCtx { dark?: boolean; night?: boolean; custom?: { accent: string; bg: string } }

/** Tema yang berlaku: hanya yang ditawarkan aplikasi (tema lama yang sudah dilepas = tanpa tema); gratis, atau semua untuk akun Pro. */
export function activeTheme(id: string, pro: boolean, ctx: ThemeCtx = {}): ThemeDef | null {
  if (id === CUSTOM_ID) return pro && ctx.custom ? customTheme(ctx.custom.accent, ctx.custom.bg) : null
  const base = baseThemeId(id)
  if (!(APP_THEME_IDS as readonly string[]).includes(base)) return null
  const want = base === 'thumbelina' ? ctx.dark : base === 'alam' ? ctx.night : undefined
  const resolved = want && DARK_PAIR[base] ? DARK_PAIR[base] : base
  const t = THEMES.find((x) => x.id === resolved)
  return t && (THEMES.find((x) => x.id === base)!.free || pro) ? t : null
}

const mix = (c: string, pct: number, base = 'transparent') => `color-mix(in srgb, ${c} ${pct}%, ${base})`
/** Warna teks di kartu saldo: putih, kecuali hero terlalu terang untuk teks putih (mis. Thumbelina) — pakai ink. */
export const heroInk = (t: ThemeDef) => (contrast('#FFFFFF', t.hero) >= 3 ? '#FFFFFF' : t.ink)

/** Token CSS dasbor dari 8 warna tema (menimpa token studio/terang/gelap di styles.css). */
export function themeVars(t: ThemeDef): Record<string, string> {
  const glass = t.fx === 'glass'
  // Clear Glass: kartu tembus pandang (blur di styles.css); Rainbow: kartu utama pelangi dengan lapisan gelap tipis
  const liquid = t.fx === 'liquid'
  // Liquid Glass: semua kartu kaca gelap tembus pandang (blur + lensa di styles.css)
  const flowers = t.fx === 'flowers'
  const frost = t.fx === 'frost' // Kaca Salju/Obsidian: kaca beku monokrom di atas cahaya lembut
  const lgfull = t.fx === 'lgfull', nature = t.fx === 'nature' // kaca buram tebal agar teks terbaca di atas wallpaper / lanskap
  // Thumbelina: Liquid Glass terang, kartu kaca putih di atas taman bunga
  const card = glass ? mix(t.card, 55) : liquid ? mix(t.card, 50) : flowers ? mix(t.card, 58) : lgfull ? mix(t.card, t.dark ? 52 : 55) : nature ? mix(t.card, t.dark ? 66 : 72) : frost ? mix(t.card, 13) : t.card
  const hero = lgfull || nature ? `linear-gradient(160deg, ${mix(t.hero, 88)}, ${mix(t.hero, 74)})` : frost ? `linear-gradient(160deg, ${mix(t.hero, 46)}, ${mix(t.hero, 32)})` : t.grad ? `linear-gradient(160deg, ${t.grad.join(', ')})` : flowers ? `linear-gradient(160deg, ${mix(t.hero, 70)}, ${mix(t.hero, 88)})` : liquid ? 'linear-gradient(160deg, rgba(255,255,255,.10), rgba(255,255,255,.02) 45%, rgba(0,0,0,.18))' : t.fx === 'rainbow' ? `linear-gradient(rgba(0,0,0,.12),rgba(0,0,0,.12)), linear-gradient(115deg, ${RAINBOW.join(', ')})` : glass ? mix(t.hero, 78) : t.hero
  return {
    '--bg': t.bg, '--side': card, '--card': card, '--hero-bg': hero, '--card2': mix(t.ink, 4), '--line': mix(t.ink, 8), '--line2': mix(t.ink, 14),
    '--ink': t.ink, '--dim': t.dim, '--field': mix(t.ink, 4, t.card), '--hover': mix(t.ink, 5),
    '--cta': t.cta, '--cta-ink': t.ctaInk, '--seg-on': t.cta, '--focus': t.accent, '--ring': `0 0 0 3px ${mix(t.accent, 28)}`,
    '--accent': t.accent, '--accent-soft': mix(t.accent, 16), '--sky': t.accent, '--blue': t.accent, '--blue-soft': mix(t.accent, 16), '--blue-line': mix(t.accent, 50),
    '--rail-on': t.cta, '--rail-on-ink': t.ctaInk, '--sky-soft': mix(t.accent, 14),
    '--accent-card': t.hero, '--accent-ink': heroInk(t), '--accent-dim': mix(heroInk(t), 72),
    'color-scheme': t.dark ? 'dark' : 'light',
  }
}

/** Waktu hari untuk tema dinamis (Kaca Waktu): pagi 05-10, siang 10-15, sore 15-18, malam selebihnya. */
export const timeOfDay = (h = new Date().getHours()) => (h >= 5 && h < 10 ? 'pagi' : h >= 10 && h < 15 ? 'siang' : h >= 15 && h < 18 ? 'sore' : 'malam')
let todTimer = 0
let applied: string[] = []
/** Pasang/lepas token tema di <body>. null = kembali ke Terang/Dua nada/Gelap bawaan. */
export function applyTheme(t: ThemeDef | null) {
  const s = document.body.style
  applied.forEach((k) => s.removeProperty(k))
  applied = []
  document.body.dataset.theme = t?.id ?? ''
  clearInterval(todTimer)
  if (t?.id === 'waktu') {
    const tick = () => { document.body.dataset.tod = timeOfDay() }
    tick(); todTimer = window.setInterval(tick, 60_000)
  } else delete document.body.dataset.tod
  document.body.toggleAttribute('data-grad', !!t?.grad)
  // backdrop-filter:url(#lg-lens) hanya dirender Chromium; Safari/Firefox memakai blur biasa
  document.body.toggleAttribute('data-lens', (t?.fx === 'liquid' || t?.fx === 'flowers' || t?.fx === 'frost' || t?.fx === 'lgfull') && /Chrom/.test(navigator.userAgent))
  if (!t) return
  for (const [k, v] of Object.entries(themeVars(t))) { s.setProperty(k, v); applied.push(k) }
  document.querySelector('meta[name=theme-color]')?.setAttribute('content', t.bg)
}
