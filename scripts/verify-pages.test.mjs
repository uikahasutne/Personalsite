import { test } from 'node:test'
import assert from 'node:assert/strict'
import { createServer } from 'node:http'
import { tmpdir } from 'node:os'
import { mkdtemp, mkdir, rm, writeFile } from 'node:fs/promises'
import { join } from 'node:path'
import { verifyPages } from './verify-pages.mjs'

test('verify actual startup resources, including a cached HTML response with status 200', async t=>{
  const dir=await mkdtemp(join(tmpdir(),'pages-live-'))
  const files={
    '/index.html':'<link href="/assets/site.css"><script type="module" src="/assets/start.js"></script>',
    '/assets/start.js':'const deps=["assets/player.js"];import("../content/catalog.js")',
    '/content/catalog.js':'export const posts=[]',
    '/assets/site.css':'body { color: black }',
    '/assets/player.js':'export default 1',
    '/site-settings.json':'{}',
  }
  await mkdir(join(dir,'assets'))
  await mkdir(join(dir,'content'))
  for(const [path,body] of Object.entries(files)) await writeFile(join(dir,path),body)
  let broken=false
  const server=createServer((req,res)=>{
    const path=req.url==='/' || broken && req.url==='/assets/player.js' ? '/index.html' : req.url
    const type=path.endsWith('.js')?'application/javascript':path.endsWith('.css')?'text/css':path.endsWith('.json')?'application/json':'text/html'
    res.writeHead(200,{'Content-Type':type}).end(files[path])
  })
  await new Promise(resolve=>server.listen(0,'127.0.0.1',resolve))
  t.after(async()=>{server.close();await rm(dir,{recursive:true})})
  const url='http://127.0.0.1:'+server.address().port
  assert.equal(await verifyPages(dir,url),5)
  broken=true
  await assert.rejects(verifyPages(dir,url),/player\.js 资源类型不符/)
  broken=false
  files['/assets/player.js']='export default 0'
  await assert.rejects(verifyPages(dir,url),/内容尚未同步/)
  files['/index.html']='old homepage'
  await assert.rejects(verifyPages(dir,url),/旧版本/)
})
