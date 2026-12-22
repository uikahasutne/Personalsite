<script setup lang="ts">
import { site } from './site';
import { computed, defineAsyncComponent, ref, watch } from 'vue';
import { useRoute } from 'vue-router';
import { author } from './edition';
import LifeJournal from './LifeJournal.vue';
import LifeTimeline from './LifeTimeline.vue';

const LifeAlbum = defineAsyncComponent(() => import('./LifeAlbum.vue'));
const LifeCollection = defineAsyncComponent(() => import('./LifeCollection.vue'));
const LifeMusic = defineAsyncComponent(() => import('./LifeMusic.vue'));
const LifeTrips = defineAsyncComponent(() => import('./LifeTrips.vue'));
const props = defineProps<{mode:string;scene:string;still:boolean;active:boolean}>();
const route = useRoute();
const tabs = { timeline:'日常',album:'相册',screen:'追番影视',games:'游戏',music:'音乐',trips:'足迹' };
const tab = computed(() => {
  const key = route.query.tab;
  return typeof key==='string' && Object.hasOwn(tabs,key) ? key as keyof typeof tabs : 'timeline';
});
const playingView = computed(() => props.active && tab.value==='music');
const mountedPlayer = ref(false);
watch([tab,()=>props.active], () => {
  if (!props.active) return;
  if (playingView.value) mountedPlayer.value = true;
  document.title = tabs[tab.value]+' · 生活 · '+(site.value?.seo.title || site.value?.name || author.site);
},{immediate:true});
</script>
<template>
  <main v-show="active" class="life-hub">
    <div v-if="active" class="life-bar">
      <h1>生活</h1>
      <div class="sections" role="navigation" aria-label="生活栏目">
        <RouterLink
          v-for="(label,key) in tabs" :key="key" :aria-current-value="key===tab?'page':'false'"
          :to="{path:'/d/life',query:{scene,mode,tab:key}}"
        >{{ label }}</RouterLink>
      </div>
    </div>
    <template v-if="active">
      <LifeJournal v-if="tab==='timeline'||tab==='trips'||(mode==='api'&&tab==='screen')" :key="'journal-'+tab" :category="tabs[tab]" />
      <LifeTimeline v-if="tab==='timeline'||(mode==='api'&&(tab==='screen'||tab==='trips'))" :key="'timeline-'+tab" :mode="mode" :channel="tab" />
      <LifeAlbum v-else-if="tab==='album'" :mode="mode" :still="still" />
      <LifeCollection v-else-if="tab==='screen'||tab==='games'" :key="tab" :mode="mode" :kind="tab" />
      <LifeTrips v-else-if="tab==='trips'" :mode="mode" />
    </template>
    <div v-if="mountedPlayer" v-show="playingView">
      <LifeMusic :mode="mode" :still="still" :active="playingView" />
    </div>
  </main>
</template>
<style scoped>
.life-hub {width:min(90%,1120px);min-height:78svh;margin:32px auto 90px}
.life-bar,.sections {display:flex;align-items:center;gap:clamp(22px,3vw,48px)}
.life-bar {justify-content:space-between;border-bottom:1px solid var(--edge);padding-bottom:20px;margin-bottom:36px}
h1 {font:normal clamp(34px,3.6vw,52px)/1.25 KaiTi,STKaiti,serif;letter-spacing:.08em}
.sections {font-size:15px;color:var(--muted)}
.sections a {line-height:44px;white-space:nowrap;position:relative}
.sections a[aria-current=page] {color:var(--accent);font-weight:600}
.sections a[aria-current=page]::after {content:'';position:absolute;bottom:1px;left:0;right:0;background:currentColor;height:2px}
.window h1 {font-family:var(--title)}
@media(max-width:740px){
  .life-hub {margin-top:18px}
  .life-bar {display:block;padding-bottom:0;margin-bottom:22px}
  .sections {margin-top:10px;font-size:14px;justify-content:space-between;gap:6px}
}
</style>
