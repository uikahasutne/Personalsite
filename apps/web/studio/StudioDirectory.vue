<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { MarkdownReader } from '@blog/markdown';
import { listProjects, type Project } from '../src/api/content';
import { getProfile, isSafeHttpsUrl, type Profile } from '../src/api/profile';
import { site as settings } from './site';
import { isValidMediaUrl } from '../src/lib/settings';
import { author, publishedPostsOnly } from './edition';
import { projectSamples } from './projectSamples';
import { directoryText as copy, extras, profileSketch, gear } from './directoryContent';
import CommunityDesk from './CommunityDesk.vue';

const props = defineProps<{mode:string}>();
const route = useRoute();
const router = useRouter();
const community = route.path.endsWith('/community');
const about = route.path.endsWith('/about');
const status = {ACTIVE:'维护中', COMPLETED:'已完成', PLANNED:'计划中', ARCHIVED:'已归档'};
type Work = Pick<Project,'title'|'description'|'cover'|'status'|'techStack'|'repoUrl'|'demoUrl'|'id'> & Partial<Pick<Project,'updatedAt'>>;
const keyword = ref('');
const state = ref('');
const memory = ref(0);
const works = ref<Work[]>([]);
const profile = ref<Profile>();
const name = ref('');
const phase = ref('loading');
const attempt = ref(0);
const page = computed(()=>{
  const value = Number(route.query.page);
  return !about && (publishedPostsOnly || props.mode==='api') && Number.isSafeInteger(value) && value>0 ? value : 1;
});
const total = ref(0);
const size = 8;
const demo = props.mode !== 'api' && !publishedPostsOnly;
const selected = computed(()=>works.value.find(item=>item.id===route.query.project));
const filtered = computed(()=>works.value.filter(work=>
  (!state.value || state.value===work.status) &&
  [work.title,work.description,...work.techStack].some(part=>part.toLowerCase().includes(keyword.value.trim().toLowerCase()))
));
const story = computed(()=>demo && selected.value && Object.hasOwn(extras,selected.value.id)
  ? extras[selected.value.id as keyof typeof extras] : undefined);
function resetFilters(){keyword.value='';state.value='';}
watch(page,resetFilters);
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
        name.value=long || settings.value?.name || author.name;
        if (settings.value) {
          const {avatar,signature,socials}=settings.value;
          profile.value={avatar:avatar || author.avatar,intro:signature,socials,techStack:[]};
          phase.value='ready';
          return;
        }
        profile.value={avatar:author.avatar,intro:author.intro+'\n\n喜欢坐慢车，拍车窗里一闪而过的光。回到桌前，把路上的片段写成手记，把开发时遇到的问题整理成笔记。',techStack:['Vue','TypeScript','Java','MySQL'],socials:[{label:'GitHub',url:author.github}]};
      }else{
        const info:Profile=publishedPostsOnly ? await (await fetch('/profile.json',options)).json() : await getProfile(options);
        const site=settings.value ?? {name:author.name,avatar:author.avatar,signature:author.intro,socials:[]};
        name.value=site.name;
        profile.value={...info,avatar:info.avatar||site.avatar,intro:info.intro||site.signature,socials:info.socials.length?info.socials:site.socials};
      }
    } else if(demo){
      works.value=projectSamples.map(work=>({...work,techStack:[...work.techStack],title:long || work.title}));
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
        <div v-if="demo" class="album-strip">
          <img class="photo" :src="profileSketch[memory]!.image" :alt="profileSketch[memory]!.alt" />
          <div class="film" role="group" :aria-label="copy.gallery">
            <button v-for="(entry,i) in profileSketch" :key="entry.date" :aria-pressed="memory===i" @click="memory=i">
              <img :src="entry.image" :alt="entry.alt" />
            </button>
          </div>
        </div>
        <img v-else class="photo" :src="profile.photo || '/desk.png'" alt="" />
        <div>
          <img v-if="profile.avatar" class="portrait" :src="profile.avatar" alt="" />
          <h2>{{ name }}</h2>
          <MarkdownReader v-if="profile.intro" :source="profile.intro" />
          <p v-if="profile.techStack.length" class="stack">{{ profile.techStack.join(' / ') }}</p>
          <template v-for="link in profile.socials" :key="link.url">
            <a v-if="isSafeHttpsUrl(link.url)" :href="link.url" rel="noopener noreferrer" target="_blank">{{ link.label }} ↗</a>
          </template>
        </div>
        <div v-if="demo" class="memories">
          <div>
            <h3>{{ copy.tools }}</h3>
            <p v-for="tool in gear" :key="tool">{{ tool }}</p>
          </div>
          <div>
            <h3>{{ copy.history }}</h3>
            <button v-for="(entry,i) in profileSketch" :key="entry.date" class="moment" :aria-pressed="memory===i" @click="memory=i">
              <time>{{ entry.date }}</time><span>{{ entry.title }}</span>
            </button>
            <p aria-live="polite">{{ profileSketch[memory]!.body }}</p>
          </div>
        </div>
      </section>
      <template v-else>
        <div v-if="!route.query.project" class="tools-row">
          <input v-model="keyword" type="search" :aria-label="copy.search" :placeholder="copy.search" />
          <select v-model="state" :aria-label="copy.filter">
            <option value="">{{ copy.all }}</option>
            <option v-for="(label,key) in status" :key="key" :value="key">{{ label }}</option>
          </select>
          <template v-if="keyword||state">
            <small role="status">{{ copy.count }} {{ filtered.length }} / {{ works.length }}</small>
            <button @click="resetFilters">{{ copy.clear }}</button>
          </template>
        </div>
        <p v-if="!route.query.project&&!filtered.length" role="status">{{ copy.none }}</p>
        <RouterLink v-if="route.query.project" :to="{query:{...route.query,project:undefined}}">← 全部项目</RouterLink>
        <p v-if="route.query.project && !selected" role="status">当前页没有这个项目。</p>
        <article v-for="work in selected?[selected]:route.query.project?[]:filtered" :key="work.id" class="spread" :class="{detail:selected}">
          <img v-if="work.cover && (demo || isValidMediaUrl(work.cover))" class="photo" :src="work.cover" :alt="work.title" />
          <div v-else class="folio" aria-hidden="true">{{ work.title.slice(0,1) }}</div>
          <div>
            <small>{{ String((page-1)*size+works.indexOf(work)+1).padStart(2,'0') }}  /  {{ status[work.status] }}</small>
            <h2><RouterLink :to="{query:{...route.query,project:work.id}}">{{ work.title }}</RouterLink></h2>
            <p v-if="!selected" class="excerpt">{{ work.description }}</p>
            <MarkdownReader v-else :source="work.description" />
            <p class="stack">{{ work.techStack.join(' / ') }}</p>
            <RouterLink v-if="!selected" :to="{query:{...route.query,project:work.id}}">查看项目 →</RouterLink>
            <a v-if="isSafeHttpsUrl(work.repoUrl)" :href="work.repoUrl" target="_blank" rel="noopener noreferrer">源代码 ↗</a>
            <a v-if="isSafeHttpsUrl(work.demoUrl)" :href="work.demoUrl" target="_blank" rel="noopener noreferrer">在线体验 ↗</a>
          </div>
          <p v-if="work.updatedAt" class="stack">{{ copy.updated }} · {{ work.updatedAt.slice(0,10) }}</p>
          <div v-if="story" class="project-story">
            <h3>{{ copy.architecture }}</h3>
            <ol class="flow">
              <li v-for="step in story.flow" :key="step">{{ step }}</li>
            </ol>
            <h3>{{ copy.milestones }}</h3>
            <p v-for="[date,entry] in story.history" :key="date"><time>{{ date }}</time>{{ entry }}</p>
            <h3>{{ copy.related }}</h3>
            <RouterLink :to="{path:'/d/articles',query:{mode,scene:route.query.scene,post:story.related.slug}}">{{ story.related.title }} →</RouterLink>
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
h3 {font:normal 21px/1.5 var(--title);margin:24px 0 10px}
.tools-row,.film,.flow {display:flex;align-items:center;gap:16px;margin-bottom:20px;flex-wrap:wrap}
.tools-row input,.tools-row select {border:0;border-bottom:1px solid var(--edge);background:var(--paper);color:inherit;font:inherit;padding:9px 0;min-width:0;max-width:100%}
.tools-row input {flex:1 1 220px}
.album-strip {min-width:0}
.film {margin:10px 0;gap:8px}
.film button {width:64px;padding:3px;margin:0;opacity:.6}
.film img {width:100%;aspect-ratio:1.5;border-radius:3px}
.film button[aria-pressed=true] {opacity:1;box-shadow:0 0 0 1px var(--accent)}
.memories {display:grid;grid-column:1/-1;grid-template-columns:42% 1fr;column-gap:7%;border-top:1px solid var(--edge);margin-top:26px}
.bio-page {row-gap:0}
.moment {min-height:44px;margin-bottom:12px;color:var(--muted)}
.moment[aria-pressed=true] {color:var(--accent);text-decoration:underline;text-underline-offset:6px}
.project-story,.memories {line-height:1.9}
.project-story {border-top:1px solid var(--edge);margin-top:22px}
time {color:var(--muted);margin-right:12px;font-variant-numeric:tabular-nums}
.flow {padding:0;list-style:none;gap:12px;color:var(--accent)}
.flow li+li::before {content:'→';margin-right:12px;color:var(--muted)}
@media(max-width:740px){
  .memories {display:block;margin-top:0}
  .flow {display:grid;gap:4px}
  .flow li+li::before {content:'↓'}
  .tools-row {gap:10px}
  .tools-row input {flex-basis:164px}
  .spread {display:flex;flex-direction:column;align-items:stretch;gap:16px;padding:22px 0}
  .bio-page .photo {aspect-ratio:2}
  .portrait {width:56px}
}
</style>
