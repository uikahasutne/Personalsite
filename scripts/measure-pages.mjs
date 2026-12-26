import {createRequire} from 'node:module';
import {writeFile} from 'node:fs/promises';
const {chromium} = createRequire(new URL('../packages/markdown/package.json', import.meta.url))('playwright-core');
const base = process.argv[2] || 'https://metalpoison.loc.cc';
const label = process.argv[3] || 'speed';
if (!/^[a-z0-9_-]+$/i.test(label)) throw Error('Invalid result name');
const local = /^http:\/\/127\.0\.0\.1:\d+$/.test(base);
if (!local && base !== 'https://metalpoison.loc.cc') throw Error('Unexpected host');
const browser = await chromium.launch({channel:'chrome'});
const results = [];
try {
  for (let i=0;i<3;i++) for (const [name,path,width] of [
    ['home','/',1280],['note','/d/notes?note=juc',1280],['mobile','/',390]
  ]) {
    const context = await browser.newContext({viewport:{width,height:width===390?844:800},reducedMotion:'reduce'});
    const page = await context.newPage();
    page.on('pageerror',e=>console.error(e.message));
    await page.addInitScript(()=>{
      window.paintTime=0;
      new PerformanceObserver(list=>{window.paintTime=list.getEntries().at(-1).startTime;}).observe({type:'largest-contentful-paint',buffered:true});
    });
    if(local){
      const session=await context.newCDPSession(page);
      await session.send('Network.enable');
      await session.send('Network.emulateNetworkConditions',{offline:false,latency:80,downloadThroughput:1000000,uploadThroughput:500000});
    }
    try {
      for (const visit of ['cold','warm']){
        await page.goto(base+path,{waitUntil:'domcontentloaded',timeout:45000});
        await page.locator(name==='note'?'#prose .md-content':'.welcome').waitFor({timeout:30000});
        const ready=await page.evaluate(()=>Math.round(performance.now()));
        await page.waitForLoadState('networkidle',{timeout:45000});
        const data=await page.evaluate(()=>{
          const rs=performance.getEntriesByType('resource').filter(r=>new URL(r.name).origin===location.origin);
          const nav=performance.getEntriesByType('navigation')[0];
          return {ttfb:Math.round(nav.responseStart),lcp:Math.round(window.paintTime),
            end:Math.round(Math.max(nav.responseEnd,...rs.map(r=>r.responseEnd))),
            bytes:rs.reduce((a,r)=>a+r.transferSize,nav.transferSize),protocol:nav.nextHopProtocol,
            resources:rs.map(r=>[new URL(r.name).pathname,r.transferSize,Math.round(r.responseEnd)])};
        });
        const row={name,visit,i,ready,...data};
        results.push(row);
        console.log(name,visit,i,ready,data.lcp,data.end,data.bytes);
        await writeFile('.local/'+label+'.json',JSON.stringify(results,null,2));
        if(i===0&&visit==='cold')await page.screenshot({path:'.local/'+label+'-'+name+'.png'});
      }
    } catch(e){ console.error(name,i,e.message); }
    finally {await context.close();}
  }
} finally {await browser.close();}
if(results.length!==18) process.exitCode=1;
