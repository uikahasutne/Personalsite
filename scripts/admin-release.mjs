import { spawn } from 'node:child_process'
import { randomUUID } from 'node:crypto'
import { readFileSync, mkdirSync, writeFileSync, renameSync } from 'node:fs'
import { fileURLToPath } from 'node:url'
import { join } from 'node:path'
import { describe, publicContent } from '../apps/web/release-content.mjs'

const root = fileURLToPath(new URL('../', import.meta.url))
const stateFile = join(root,'.local','admin-release.json')

async function authenticate(token) {
  const response = await fetch('http://127.0.0.1:8080/api/v1/admin/auth/me', {
    headers: { Authorization: token }, redirect:'error', signal:AbortSignal.timeout(5000),
  })
  return response.ok && (await response.json()).role === 'ADMIN'
}

function run(mode, revision, step) {
  const args = ['-NoProfile','-NonInteractive','-File','scripts/publish-pages.ps1']
  if (mode === 'publish') args.push('-Publish')
  const child = spawn('pwsh', args, {
    cwd:root, shell:false, windowsHide:true, stdio:['ignore','pipe','pipe'],
    env:{...process.env, NODE_ENV:'production', BLOG_APPROVED_REVISION:revision, CI:'true'},
  })
  return new Promise((resolve,reject)=>{
    let tail=''
    child.stdout.setEncoding('utf8')
    child.stdout.on('data',chunk=>{
      tail=(tail+chunk).slice(-2048)
      for(const match of tail.matchAll(/\[release:(backup|build|upload|verify)\]/g)) step(match[1])
    })
    child.stderr.on('data',chunk=>process.stderr.write(chunk))
    child.once('error',reject)
    child.once('close',code=>code===0 ? resolve() : reject(Error('release failed')))
  })
}

function save(last) {
  mkdirSync(join(root,'.local'),{recursive:true})
  writeFileSync(stateFile+'.tmp', JSON.stringify(last))
  renameSync(stateFile+'.tmp',stateFile)
}

export function createReleaseHandler({auth=authenticate, content=publicContent, execute=run, record=save, now=Date.now, port=5174}={}) {
  let last=null
  if(record===save) {
    try { last=JSON.parse(readFileSync(stateFile,'utf8')) } catch { /* No release recorded yet. */ }
  }
  let job=null
  const confirmations = new Map()
  return async (req,res)=>{
    const send=(code,value={})=>res.writeHead(code,{'Content-Type':'application/json','Cache-Control':'no-store'}).end(JSON.stringify(value))
    const {host,origin,authorization}=req.headers
    if(req.socket.remoteAddress!=='127.0.0.1' || !['127.0.0.1:'+port,'localhost:'+port].includes(host) ||
      origin!=='http://'+host || req.method!=='POST' || !authorization?.startsWith('Bearer ') ||
      !req.headers['content-type']?.startsWith('application/json')) return send(403)
    try {
      if(!await auth(authorization)) return send(401)
      let buffer=''
      for await(const chunk of req) {
        buffer+=chunk
        if(buffer.length>512) return send(413)
      }
      let body
      try { body=JSON.parse(buffer) } catch { return send(400) }
      if(req.url==='/status') return send(200,{job,last})
      if(job?.active) return send(409)
      if(req.url==='/review') {
        const summary=describe(await content())
        const ticket=randomUUID()
        if(confirmations.size>=16) confirmations.delete(confirmations.keys().next().value)
        confirmations.set(ticket,{revision:summary.revision, expires:now()+300000})
        return send(200,{...summary,ticket,last})
      }
      if(req.url!=='/start' || !['check','publish'].includes(body?.mode)) return send(400)
      const approval=confirmations.get(body.ticket)
      if(!approval || now()>=approval.expires) return send(409)
      confirmations.clear()
      const current={id:randomUUID(),active:true,mode:body.mode,stage:'checking',revision:approval.revision}
      job=current
      send(202,{job,last})
      try {
        if(describe(await content()).revision!==approval.revision) {
          current.stage='changed'
          return
        }
        await execute(body.mode,approval.revision,stage=>{current.stage=stage})
        current.stage='success'
        if(body.mode==='publish') {
          last={revision:approval.revision,time:new Date().toISOString()}
          try { record(last) } catch { console.warn('Unable to persist release time') }
        }
      } catch {
        current.failedAt=current.stage
        current.stage='failed'
      } finally { current.active=false }
    } catch {
      if(!res.headersSent) send(503)
    }
  }
}
