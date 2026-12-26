import { readFile } from 'node:fs/promises'
import { join, resolve } from 'node:path'
import { pathToFileURL } from 'node:url'
import { setTimeout as sleep } from 'node:timers/promises'

const origin='https://metalpoison.loc.cc'
const entryPattern=/<script\b[^>]*\bsrc="(\/assets\/[\w.-]+\.js)"/

export async function verifyPages(dir, base=origin) {
  const index=await readFile(join(dir,'index.html'),'utf8')
  const entry=index.match(entryPattern)?.[1]
  if (!entry) throw Error('未找到本地入口脚本')
  const signal=AbortSignal.timeout(15000)
  const get=async path=>{
    const response=await fetch(base+path,{signal,redirect:'error'})
    if (!response.ok) throw Error(path+' HTTP '+response.status)
    return response
  }
  const html=await (await get('/')).text()
  if(!html.includes('src="'+entry+'"')) throw Error('首页仍指向旧版本')
  const source=await readFile(join(dir,entry),'utf8')
  const paths=new Set([entry,'/site-settings.json'])
  for(const match of index.matchAll(/href="(\/assets\/[\w.-]+\.css)"/g)) {
    if(!html.includes(match[0])) throw Error('首页样式仍指向旧版本')
    paths.add(match[1])
  }
  for(const match of source.matchAll(/\.\.\/(content\/[\w-]+\.js)/g)) paths.add('/'+match[1])
  // Vite lists lazy entry dependencies in its preload table and in relative imports.
  for(const match of source.matchAll(/["'`](?:\.?\/|\/?assets\/)([\w.-]+\.(?:js|css))["'`]/g)) {
    paths.add('/assets/'+match[1])
  }
  if(paths.size<3) throw Error('未检测到启动依赖')
  await Promise.all([...paths].map(async path=>{
    const response=await get(path)
    const type=response.headers.get('content-type')||''
    const mime=path.endsWith('.js') ? /^(application|text)\/javascript\b/i :
      path.endsWith('.css') ? /^text\/css\b/i : /^application\/json\b/i
    if(!mime.test(type)) throw Error(path+' 资源类型不符')
    const local=await readFile(join(dir,path))
    if(!local.equals(Buffer.from(await response.arrayBuffer()))) throw Error(path+' 内容尚未同步')
  }))
  return paths.size
}

if(process.argv[1] && import.meta.url===pathToFileURL(resolve(process.argv[1])).href) {
  // Let the custom domain settle before the first request for a new asset URL.
  await sleep(20000)
  for (let attempt=1;attempt<=4;attempt++) {
    try {
      const count=await verifyPages(process.argv[2])
      console.log('已核对首页和 '+count+' 个启动资源')
      break
    } catch(error) {
      console.error(error.message)
      if(attempt===4) process.exitCode=1
      else await sleep(attempt*3000)
    }
  }
}
