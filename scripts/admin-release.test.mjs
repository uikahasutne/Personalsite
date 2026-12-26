import {test} from 'node:test'
import assert from 'node:assert/strict'
import {createServer} from 'node:http'
import {createReleaseHandler} from './admin-release.mjs'
import {verifyRevision} from '../apps/web/release-content.mjs'

async function fixture(t, options={}) {
  const snapshot={posts:[{contentType:'NOTE',title:'One'}],collections:{moments:[]},settings:{},profile:{}}
  const runs=[], recorded=[]
  let finish
  const gate=new Promise(resolve=>{finish=resolve})
  const server=createServer()
  await new Promise(resolve=>server.listen(0,'127.0.0.1',resolve))
  const handler=createReleaseHandler({port:server.address().port,
    auth:async token=>token==='Bearer test',
    content:async()=>snapshot,record:last=>recorded.push(last),
    execute:async(mode,revision)=>{runs.push(mode);verifyRevision(snapshot,revision);await gate;verifyRevision(snapshot,revision)},
    ...options,
  })
  server.on('request',handler)
  t.after(()=>{finish();server.close()})
  const post=async(path,body={},headers={})=>{
    const res=await fetch('http://127.0.0.1:'+server.address().port+path,{
      method:'POST',headers:{Origin:'http://127.0.0.1:'+server.address().port,Authorization:'Bearer test','Content-Type':'application/json',...headers},
      body:JSON.stringify(body),
    })
    return {code:res.status,...await res.json()}
  }
  return {post,runs,recorded,finish,snapshot}
}
test('review cannot publish, and starting requires a local authenticated request and one-use approval',async t=>{
  const {post,runs,recorded,finish}=await fixture(t)
  const {ticket,notes}=await post('/review')
  assert.equal(notes,1)
  const request={ticket,mode:'publish'}
  assert.equal((await post('/start',request,{Authorization:'Bearer invalid'})).code,401)
  assert.equal((await post('/start',request,{Origin:'https://example.org'})).code,403)
  assert.equal((await post('/start',{mode:'publish'})).code,409)
  assert.deepEqual(runs,[])
  assert.equal((await post('/start',request)).code,202)
  assert.equal((await post('/start',request)).code,409)
  finish()
  assert.equal((await post('/status')).job.stage,'success')
  assert.equal((await post('/start',request)).code,409)
  assert.deepEqual(runs,['publish'])
  assert.equal(recorded.length,1)
})
test('only a successful production upload advances last release',async t=>{
  const {post,finish,runs,recorded}=await fixture(t)
  const {ticket}=await post('/review')
  await post('/start',{mode:'check',ticket})
  finish()
  assert.equal((await post('/status')).job.stage,'success')
  assert.deepEqual(runs,['check'])
  assert.equal(recorded.length,0)
})
test('content changed since review or during build is not recorded as deployed',async t=>{
  const {post,finish,snapshot,runs,recorded}=await fixture(t)
  const first=await post('/review')
  snapshot.posts[0].title='Two'
  await post('/start',{mode:'publish',ticket:first.ticket})
  assert.equal((await post('/status')).job.stage,'changed')
  assert.equal(runs.length,0)
  const next=await post('/review')
  await post('/start',{mode:'publish',ticket:next.ticket})
  snapshot.profile.name='Changed'
  finish()
  assert.equal((await post('/status')).job.stage,'failed')
  assert.equal(recorded.length,0)
})
test('leaving review idle never publishes and an expired confirmation needs a new review',async t=>{
  let time=0
  const {post,runs}=await fixture(t,{now:()=>time})
  const {ticket}=await post('/review')
  time=300000
  assert.equal((await post('/start',{mode:'publish',ticket})).code,409)
  assert.deepEqual(runs,[])
})
for(const stage of ['upload','verify']) {
  test(stage+' failure preserves the last success and permits a reviewed retry',async t=>{
    let failed=true
    const {post,recorded}=await fixture(t,{execute:async(mode,revision,step)=>{
      step(stage)
      if(failed) throw Error('simulated external failure')
    }})
    const publish=async()=>{
      const {ticket}=await post('/review')
      assert.equal((await post('/start',{ticket,mode:'publish'})).code,202)
      return post('/status')
    }
    const before=(await post('/status')).last
    const result=await publish()
    assert.equal(result.job.failedAt,stage)
    assert.equal(result.job.stage,'failed')
    assert.deepEqual(result.last,before)
    assert.equal(recorded.length,0)
    failed=false
    assert.equal((await publish()).job.stage,'success')
    assert.equal(recorded.length,1)
  })
}
