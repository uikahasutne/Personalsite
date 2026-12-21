export const sections = ['home','articles','notes','life','projects','about','community'] as const
export type Section = typeof sections[number]
export function studioDefaults() {
  return {
    title: '', button: '', url: '', sparkle: true, size: 18, width: 730, leading: 195,
    numbers: true, progress: true, theme: 'system', nav: [...sections] as Section[],
  }
}
export type StudioSettings = ReturnType<typeof studioDefaults>
export function validStudio(value: unknown): value is StudioSettings {
  if (!value || typeof value !== 'object') return false
  const s = value as StudioSettings
  const range = (n:number,min:number,max:number) => Number.isInteger(n) && n>=min && n<=max
  const text = (v:string,max:number) => typeof v === 'string' && [...v].length<=max
  if (!text(s.title,60) || !text(s.button,40) || !text(s.url,500) || !!s.button.trim() !== !!s.url) return false
  if (s.url && !/^\/d(\/[a-z]+)?$/.test(s.url)) {
    try {
      const url = new URL(s.url)
      if (!/^https:\/\//i.test(s.url) || url.username || url.password || /[\s\\]/.test(s.url)) return false
    } catch { return false }
  }
  return Object.keys(s).length === Object.keys(studioDefaults()).length &&
    [s.sparkle,s.numbers,s.progress].every(v=>typeof v==='boolean') &&
    range(s.size,15,23) && range(s.width,560,900) && range(s.leading,150,240) &&
    ['system','time','dark','light'].includes(s.theme) && Array.isArray(s.nav) &&
    s.nav.includes('home') && new Set(s.nav).size===s.nav.length && s.nav.every(k=>sections.includes(k))
}
