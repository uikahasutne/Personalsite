<script setup lang="ts">
import { computed, ref } from 'vue';
import { useRoute } from 'vue-router';
const props = defineProps<{mode:string}>();
const route = useRoute();
const retried = ref(false);
// Fictional stops for the studio. Images illustrate the mood, not the actual locations.
const stops = [
  {city:'厦门',date:'2026-04-12',image:'/hill.png',title:'骑过海边的长坡',text:'租来的自行车有一点偏，把手松开就往海边拐。上坡走走停停，下坡只用了一首歌。',entry:'downhill-ride'},
  {city:'泉州',date:'2026-04-15',image:'/desk.png',title:'住在一扇旧窗旁',text:'巷子很窄，隔壁屋顶刚好接住晚霞。坐在窗边整理白天拍的照片，镜头里全是晾衣绳和猫。',entry:'rainy-day-35mm'},
  {city:'福州',date:'2026-04-19',image:'/train.png',title:'慢车返程',text:'把最后一张车票夹进书里。窗外的楼越来越密，直到车厢里的灯亮起来，才发现还没读完第一页。',entry:'forty-minutes-on-tram'},
];
const current = computed(()=>stops.find(p=>p.city===route.query.city)??stops[0]!);
</script>
<template>
  <p v-if="mode==='api'" role="status">旅行足迹尚未接入公开数据。</p>
  <p v-else-if="mode==='empty'" role="status">暂无足迹</p>
  <p v-else-if="mode==='loading'" role="status">正在加载足迹…</p>
  <p v-else-if="mode==='error'&&!retried" role="alert">足迹加载失败。<button @click="retried=true">重试</button></p>
  <section v-else class="trips">
    <div>
      <small>演示路线 · 福建沿海</small>
      <h2>四月，沿海向北</h2>
      <div class="route" role="navigation" aria-label="选择城市">
        <RouterLink
          v-for="stop in stops" :key="stop.city" :aria-current-value="current===stop?'location':'false'"
          :to="{path:route.path,query:{...route.query,city:stop.city}}"
        >
          <time>{{ stop.date.slice(5).replace('-',' / ') }}</time>{{ stop.city }}
        </RouterLink>
      </div>
    </div>
    <article aria-live="polite">
      <img :src="current.image" alt="旅途配图，非实景" />
      <h3>{{ current.title }}</h3>
      <p>{{ current.text }}</p>
      <RouterLink :to="{path:route.path,query:{mode:props.mode,scene:route.query.scene,entry:current.entry}}">相关日记 ↗</RouterLink>
    </article>
  </section>
</template>
<style scoped>
.trips {display:grid;grid-template-columns:30% minmax(0,1fr);gap:8%;padding-top:12px}
h2 {font-size:clamp(26px,2.4vw,38px);margin:14px 0 36px}
.route a {display:flex;align-items:center;gap:24px;padding:20px 0;color:var(--muted);font-size:19px}
time {display:flex;align-items:center;gap:20px;font:16px Georgia;position:relative}
time::after {content:'';border:2px solid var(--accent);width:9px;height:9px;border-radius:50%;background:var(--paper)}
.route a:not(:last-child) time::before {content:'';position:absolute;right:6px;top:15px;height:68px;width:1px;background:var(--edge);z-index:0}
.route a[aria-current=location] time::after {background:var(--accent)}
.route a:is([aria-current=location],:hover),article a {color:var(--accent);font-weight:600}
article img {width:100%;aspect-ratio:1.8;border-radius:10px}
h3 {font-size:26px;margin:24px 0 10px}
p {margin-bottom:16px}
@media(max-width:760px){
  .trips {display:block}
  .route {display:flex;justify-content:space-between;margin-bottom:16px}
  .route a {display:grid;gap:6px;font-size:16px}
  .route time {font-size:14px;gap:6px}
  .route a time::before {display:none}
  h2 {margin-bottom:0}
}
</style>
