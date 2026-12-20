<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { MarkdownReader } from '@blog/markdown';
import { listProjects, type Project } from '../src/api/content';
import { getProfile, isSafeHttpsUrl, type Profile } from '../src/api/profile';
import { getSettings } from '../src/api/settings';
import { isValidMediaUrl } from '../src/lib/settings';
import { author } from './edition';
import CommunityDesk from './CommunityDesk.vue';

const props = defineProps<{mode:string}>();
const route = useRoute();
const router = useRouter();
const community = route.path.endsWith('/community');
const about = route.path.endsWith('/about');
const status = {ACTIVE:'维护中', COMPLETED:'已完成', PLANNED:'计划中', ARCHIVED:'已归档'};
type Work = Pick<Project,'title'|'description'|'cover'|'status'|'techStack'|'repoUrl'|'demoUrl'|'id'>;
const works = ref<Work[]>([]);
const profile = ref<Profile>();
const name = ref('');
const phase = ref('loading');
const attempt = ref(0);
const page = computed(()=>{
  const value = Number(route.query.page);
  return !about && props.mode==='api' && Number.isSafeInteger(value) && value>0 ? value : 1;
});
const total = ref(0);
const size = 8;
const demo = props.mode !== 'api';
const selected = computed(()=>works.value.find(item=>item.id===route.query.project));
const long = props.mode==='long' ? '沿着海岸线记录每个停靠的车站与旅途中的光影'.repeat(4) : '';
const heading = ref<HTMLElement>();
watch([attempt,page],async (_,__,cleanup)=>{
  if(community) return;
  const controller = new AbortController();
  const options = {signal:controller.signal};
  cleanup(()=>controller.abort());
  phase.value='loading';
  if(props.mode==='loading') return;
  if(props.mode==='error' && !attempt.value){ phase.value='error';return; }
  if(props.mode==='empty'){phase.value='empty';return;}
  try {
    if(about){
      if(demo){
        name.value=long || author.name;
        profile.value={avatar:author.avatar,intro:author.intro+'\n\n喜欢坐慢车，拍车窗里一闪而过的光。回到桌前，把路上的片段写成手记，把开发时遇到的问题整理成笔记。',techStack:['Vue','TypeScript','Java','MySQL'],socials:[{label:'GitHub',url:author.github}]};
      }else{
        const [info,site]=await Promise.all([getProfile(options),getSettings(options)]);
        name.value=site.name;
        profile.value={...info,avatar:info.avatar||site.avatar,intro:info.intro||site.signature,socials:info.socials.length?info.socials:site.socials};
      }
    } else if(demo){
      works.value=[
        {id:'palette',title:long||'拾色簿',cover:'/hill.png',description:'从一张照片里拾取五种颜色，按拍摄月份收进色谱。翻过一年，可以看到海从冬天的灰蓝变成夏天的青绿。',techStack:['TypeScript','Canvas'],status:'ACTIVE',repoUrl:'',demoUrl:''},
        {id:'platform',title:'站台录音机',cover:'/train.png',description:'把每一次到站的环境声标在旅途时间线上，按车站和日期回听。',techStack:['Vue','Web Audio'],status:'PLANNED',repoUrl:'',demoUrl:''}
      ];
      total.value=works.value.length;
    } else {
      const result=await listProjects({page:page.value,size},options);
      if(controller.signal.aborted)return;
      works.value=result.items;
      total.value=result.total;
    }
    phase.value=about||works.value.length?'ready':'empty';
  } catch {if(!controller.signal.aborted)phase.value='error'}
},{immediate:true});
function turn(delta:number){
  void router.push({query:{...route.query,page:page.value+delta,project:undefined}});
  heading.value?.focus();
}
</script>
<template>
  <main class="directory">
    <CommunityDesk v-if="community" :mode="mode" />
    <template v-else>
      <div class="title-row">
        <h1 ref="heading" tabindex="-1">{{ about?'关于我':'项目' }}</h1>
        <small v-if="demo">演示资料</small>
        <small v-else-if="!about && phase==='ready'">{{ total }} 个项目</small>
      </div>
      <p v-if="phase==='error'" role="alert">暂时无法读取{{ about?'个人资料':'项目' }}。<button @click="attempt++">重试</button></p>
      <p v-else-if="phase!=='ready'" role="status">
        {{ phase==='loading'?'正在载入…':about?'还没有公开的个人资料。':'还没有公开的项目。' }}
        <RouterLink v-if="page>1 && phase==='empty'" :to="{query:{...route.query,page:undefined,project:undefined}}">返回第一页</RouterLink>
      </p>
      <section v-else-if="about && profile" class="spread bio-page">
        <img class="photo" src="/desk.png" alt="" />
        <div>
          <img v-if="profile.avatar" class="portrait" :src="profile.avatar" alt="" />
          <h2>{{ name }}</h2>
          <MarkdownReader v-if="profile.intro" :source="profile.intro" />
          <p v-if="profile.techStack.length" class="stack">{{ profile.techStack.join(' / ') }}</p>
          <template v-for="link in profile.socials" :key="link.url">
            <a v-if="isSafeHttpsUrl(link.url)" :href="link.url" rel="noopener noreferrer" target="_blank">{{ link.label }} ↗</a>
          </template>
        </div>
      </section>
      <template v-else>
        <RouterLink v-if="route.query.project" :to="{query:{...route.query,project:undefined}}">← 全部项目</RouterLink>
        <p v-if="route.query.project && !selected" role="status">当前页没有这个项目。</p>
        <article v-for="(work,i) in selected?[selected]:route.query.project?[]:works" :key="work.id" class="spread" :class="{detail:selected}">
          <img v-if="work.cover && (demo || isValidMediaUrl(work.cover))" class="photo" :src="work.cover" :alt="work.title" />
          <div v-else class="folio" aria-hidden="true">{{ work.title.slice(0,1) }}</div>
          <div>
            <small>{{ String((page-1)*size+(selected?works.indexOf(work):i)+1).padStart(2,'0') }}  /  {{ status[work.status] }}</small>
            <h2><RouterLink :to="{query:{...route.query,project:work.id}}">{{ work.title }}</RouterLink></h2>
            <p v-if="!selected" class="excerpt">{{ work.description }}</p>
            <MarkdownReader v-else :source="work.description" />
            <p class="stack">{{ work.techStack.join(' / ') }}</p>
            <RouterLink v-if="!selected" :to="{query:{...route.query,project:work.id}}">查看项目 →</RouterLink>
            <a v-if="isSafeHttpsUrl(work.repoUrl)" :href="work.repoUrl" target="_blank" rel="noopener noreferrer">源代码 ↗</a>
            <a v-if="isSafeHttpsUrl(work.demoUrl)" :href="work.demoUrl" target="_blank" rel="noopener noreferrer">在线体验 ↗</a>
          </div>
        </article>
        <div v-if="total>size && !selected" class="pager">
          <button :disabled="page===1" @click="turn(-1)">上一页</button>{{ page }} / {{ Math.ceil(total/size) }}
          <button :disabled="page*size>=total" @click="turn(1)">下一页</button>
        </div>
      </template>
    </template>
  </main>
</template>
<style scoped>
.directory {width:min(88%,1080px);margin:0 auto;min-height:68svh;padding:clamp(26px,4vw,54px) 0}
.title-row,.pager {display:flex;align-items:baseline;gap:22px;margin-bottom:24px}
h1 {font:normal clamp(34px,3.6vw,52px)/1.25 var(--title)}
.spread {display:grid;grid-template-columns:42% minmax(0,1fr);align-items:center;gap:7%;padding:36px 0;border-top:1px solid var(--edge)}
.photo,.folio {width:100%;aspect-ratio:1.55;border-radius:10px}
.folio {display:grid;place-items:center;background:var(--edge);font:60px var(--title)}
.bio-page .photo {aspect-ratio:.85;object-position:58% center}
.portrait {width:72px;border-radius:50%}
h2 {font:normal clamp(26px,2.6vw,40px)/1.4 var(--title);margin:12px 0}
.stack {font:14px/1.9 Georgia,serif;margin:22px 0;color:var(--muted)}
a,button {color:var(--accent);margin-right:18px}
h2 a {color:inherit;margin:0}
a:hover {text-decoration:underline}
.excerpt {display:-webkit-box;-webkit-line-clamp:3;-webkit-box-orient:vertical;overflow:hidden}
.detail {display:block;margin-top:18px}
.detail .photo {max-height:50svh;margin-bottom:24px}
button:disabled {opacity:.5}
@media(max-width:740px){
  .spread {display:flex;flex-direction:column;align-items:stretch;gap:16px;padding:22px 0}
  .bio-page .photo {aspect-ratio:2}
  .portrait {width:56px}
}
</style>
