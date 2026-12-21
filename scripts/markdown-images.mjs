import { createHash } from 'node:crypto'
import { mkdir, readFile, realpath, stat, writeFile } from 'node:fs/promises'
import { basename, isAbsolute, join, relative, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const api = 'http://127.0.0.1:8080/api/v1'
const cache = fileURLToPath(new URL('../.local/imported-images/', import.meta.url))
const mediaPath = /^\/api\/v1\/media\/[0-9a-f]{32}$/

async function locate(src, roots) {
  if (/^file:/i.test(src)) src = fileURLToPath(src)
  else src = decodeURIComponent(src)
  if (/^[\\/]{2}|[<>|"*?]/.test(src) || src.replace(/^[a-z]:[\\/]/i,'').includes(':')) throw Error('无效的本机路径')
  for (const base of roots) {
    const root = await realpath(base).catch(() => null)
    if (!root) continue
    const candidate = resolve(root, src)
    const inside = path => {
      const sub = relative(root, path)
      return sub && !isAbsolute(sub) && !sub.startsWith('..')
    }
    if (!inside(candidate)) continue
    const file = await realpath(candidate).catch(() => null)
    if (!file || !inside(file) || !/\.(png|jpe?g)$/i.test(file)) continue
    const info = await stat(file)
    if (info.isFile() && info.size <= 8388608) return file
  }
  throw Error('找不到允许目录中的 PNG/JPEG 图片，或图片超过 8 MB')
}

async function upload(file, headers) {
  const bytes = await readFile(file)
  const key = createHash('sha256').update(bytes).digest('hex')
  const entry = join(cache, key)
  const saved = await readFile(entry, 'utf8').catch(() => '')
  if (mediaPath.test(saved) && (await fetch('http://127.0.0.1:8080'+saved, {method:'HEAD',redirect:'error'})).ok) return saved
  const form = new FormData()
  form.append('file', new Blob([bytes], {type:/\.png$/i.test(file)?'image/png':'image/jpeg'}), basename(file))
  const res = await fetch(api+'/admin/media', {method:'POST',headers,body:form,redirect:'error'})
  if (!res.ok) throw Error('媒体库上传失败 '+res.status)
  const {url} = await res.json()
  if (!mediaPath.test(url)) throw Error('媒体库地址无效')
  await mkdir(cache,{recursive:true})
  await writeFile(entry,url)
  return url
}

export async function importImages(source, authorization, directory) {
  const headers = {Authorization:authorization}
  const auth = await fetch(api+'/admin/media?page=1&size=1',{headers,redirect:'error'})
  if (!auth.ok) throw Error('需要管理员登录')
  const roots = [directory, ...(process.env.BLOG_IMAGE_ROOTS || '').split(';'),
    process.env.APPDATA && join(process.env.APPDATA,'Typora','typora-user-images')].filter(Boolean)
  const files = new Map()
  const parts = []
  let fence = ''
  for (const line of source.split('\n')) {
    const marker = line.match(/^ {0,3}(\x60{3,}|~{3,})/)?.[1]
    if (marker || fence) {
      if (!fence) fence = marker
      else if (marker?.startsWith(fence) && line.trim() === marker) fence = ''
      parts.push([line])
      continue
    }
    const row = []
    let last = 0
    const images = /(\x60+).*?\1|!\[([^\]]*)\]\((<[^>]+>|(?:[^()\n]|\([^()]*\))+?)\)|<img\b[^>]*?\bsrc\s*=\s*(["'])(.*?)\4[^>]*>/gi
    for (const match of line.matchAll(images)) {
      if (match[1] || line[match.index-1] === '\\') continue
      const src = (match[5] ?? match[3]).trim().replace(/\s+["'][^"']*["']$/, '').replace(/^<|>$/g,'')
      const alt = match[2] ?? (match[0].match(/\balt=["']([^"']*)["']/i)?.[1] || '').replace(/[[\]]/g,'')
      row.push(line.slice(last,match.index))
      last = match.index + match[0].length
      if (/^(https?:\/\/|\/(?!\/))/i.test(src)) {
        row.push(match[5] ? '!['+alt+'](<'+src+'>)' : match[0])
        continue
      }
      if (!files.has(src)) files.set(src, await locate(src,roots))
      row.push({alt,src})
    }
    row.push(line.slice(last))
    if (typeof row[0] === 'string') row[0] = row[0].replace(/^(\*\*[^*]+[：。！？）])\*\*(?=\S)/, '$1** ')
    parts.push(row)
  }
  const urls = new Map()
  for (const file of new Set(files.values())) urls.set(file,await upload(file,headers))
  return parts.map(row=>row.map(x=>typeof x==='string'?x:'!['+x.alt+']('+urls.get(files.get(x.src))+')').join('')).join('\n')
}
