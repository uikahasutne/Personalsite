import { listArticles } from '../src/api/articles';
import { listMoments, listProjects } from '../src/api/content';
import { bodyOf, publishedPostsOnly, read, section } from './edition';
import { projectSamples } from './projectSamples';

export const scopes=['全部','文章','笔记','生活','项目'] as const;
export type Hit={
  scope:typeof scopes[number]; title:string; text:string; date:string;
  path:string; query:Record<string,string>;
};
function project(p:{title:string;id:string;description:string;techStack:readonly string[]}):Hit{
  return {scope:'项目',title:p.title,text:p.description+' '+p.techStack.join(' '),date:'',path:'/d/projects',query:{project:p.id}};
}
export async function lookup(mode:string,term:string,retry:boolean,signal:AbortSignal){
  let hits:Hit[]=[];
  const missing:string[]=[];
  let limited=false;
  function addMoment(m:{id:string;channel:string;text:string;publishedAt:string|null;createdAt:string}) {
    const text=m.text.replace(/!\[[^\]]*\]\([^)]+\)/g,' ').trim();
    hits.push({scope:'生活',title:text.slice(0,36)||'生活照片',text,date:(m.publishedAt||m.createdAt).slice(0,10),path:'/d/life',query:{entry:m.id,tab:m.channel}});
  }
  if(mode==='api'){
    const [posts,moments,works]=await Promise.allSettled([
      listArticles({q:term,size:20},{signal}),listMoments({size:12},{signal}),listProjects({size:8},{signal})
    ]);
    if(posts.status==='fulfilled'){
      limited=posts.value.total>posts.value.items.length;
      for(const p of posts.value.items){
        const scope=p.contentType==='NOTE'?'笔记':'文章';
        const note=scope==='笔记';
        hits.push({scope,title:p.title,text:p.excerpt,date:p.publishedAt?.slice(0,10)??'',
          path:note?'/d/notes':'/d/articles',query:{[note?'note':'post']:p.slug}});
      }
    }else missing.push('文章与笔记');
    if(moments.status==='fulfilled'){
      limited ||= moments.value.total>moments.value.items.length;
      moments.value.items.forEach(addMoment);
    }else missing.push('动态');
    if(works.status==='fulfilled'){
      limited ||= works.value.total>works.value.items.length;
      hits.push(...works.value.items.map(project));
    }else missing.push('项目');
  }else if(mode!=='empty'){
    const posts=await read(mode,'',retry);
    const texts = await Promise.all(posts.map(bodyOf));
    for(const [index,p] of posts.entries()){
      const i=section(p,mode);
      hits.push({scope:i===0?'文章':i===1?'笔记':'生活',title:p.title,date:p.date,
        text:[p.excerpt,p.category,texts[index]!].find(part=>part.toLowerCase().includes(term.toLowerCase()))
          ?.replace(/\s+/g,' ') || p.excerpt,
        path:i===0?'/d/articles':i===1?'/d/notes':'/d/life',
        query:{[i===0?'post':i===1?'note':'entry']:p.slug}});
    }
    if (publishedPostsOnly) {
      const [moments, works] = await Promise.allSettled([
        listMoments({size:Number.MAX_SAFE_INTEGER},{signal}),
        listProjects({size:Number.MAX_SAFE_INTEGER},{signal}),
      ]);
      if (moments.status === 'fulfilled') moments.value.items.forEach(addMoment);
      else missing.push('动态');
      if (works.status === 'fulfilled') works.value.items.forEach((work,index)=>{
        const hit = project(work);
        hit.query.page = String(Math.floor(index / 8) + 1);
        hits.push(hit);
      });
      else missing.push('项目');
    } else hits.push(...projectSamples.map(project));
  }
  const q=term.toLowerCase();
  const rank=(h:Hit)=>h.title.toLowerCase().includes(q)?0:h.text.toLowerCase().includes(q)?1:2;
  hits=hits.filter(h=>rank(h)<2||(mode==='api'&&(h.query.post||h.query.note))).sort((a,b)=>rank(a)-rank(b));
  return {hits,missing,limited};
}
