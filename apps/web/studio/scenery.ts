import { computed, onUnmounted, ref, watch, type Ref } from 'vue';
import { presets, type Appearance } from './theme';
import hill from './hill-display.webp';
import smallHill from './hill-small.webp';
import portraitHill from './hill-portrait.webp';

export function wallpaperPool(t: Appearance) {
  return [t.image, ...presets.filter(p => p.src !== t.image && t.extras.includes(p.src)).map(p => p.src)];
}

// Weight hue bins by chroma so neutral highlights do not dominate.
function sample(image: HTMLImageElement) {
  const canvas = document.createElement('canvas');
  canvas.width = canvas.height = 32;
  const ctx = canvas.getContext('2d');
  if (!ctx) return;
  ctx.drawImage(image, 0, 0, 32, 32);
  const pixels = ctx.getImageData(0, 0, 32, 32).data;
  let best = 0, hue = 0;
  const bins = new Float32Array(24);
  for (let i = 0; i < pixels.length; i += 4) {
    const r = pixels[i]!, g = pixels[i+1]!, b = pixels[i+2]!;
    const max = Math.max(r,g,b), spread = max - Math.min(r,g,b);
    if (spread < 24 || pixels[i+3]! < 200) continue;
    const angle = max === r ? (g-b)/spread : max === g ? 2+(b-r)/spread : 4+(r-g)/spread;
    const bin = Math.round((angle+6)*4) % 24;
    const score = bins[bin]! + spread;
    bins[bin] = score;
    if (score > best) { best = score; hue = bin*15; }
  }
  return best ? 'hsl(' + hue + ' 82% 80%)' : undefined;
}

export function useScenery(theme: Ref<Appearance|null>, dark: Ref<boolean>, home: Ref<boolean>, still: Ref<boolean>, override: Ref<string|undefined>) {
  const index = ref(0);
  const mode = computed(() => theme.value?.rotation);
  const pool = computed(() => theme.value ? wallpaperPool(theme.value) : []);
  const night = computed(() => dark.value && theme.value?.nightImage);
  const poolKey = computed(() => pool.value.join('|'));
  watch([mode, poolKey], () => {
    index.value = mode.value === 'random' ? Math.floor(Math.random()*pool.value.length) : 0;
  }, {immediate:true});
  const imageSource = ref<string>();
  watch([home, still, mode, poolKey, night, () => theme.value?.interval], (_, __, cleanup) => {
    if (night.value || pool.value.length < 2) return;
    const count = pool.value.length;
    const clock = mode.value === 'clock';
    if (!clock && (mode.value !== 'cycle' || still.value)) return;
    function update() {
      if (document.hidden) return;
      const now = new Date();
      index.value = clock ? Math.floor((now.getHours()*60+now.getMinutes())*count/1440)
        : (index.value+1)%count;
    }
    if (clock && (home.value || !imageSource.value)) update();
    if (!home.value || still.value) return;
    const timer = window.setInterval(update, clock ? 60000 : theme.value!.interval*1000);
    cleanup(() => clearInterval(timer));
  }, {immediate:true});
  // A cover image must fill both dimensions, including tall portrait screens.
  const compact = matchMedia('(max-width: 1080px) and (max-height: 600px) and (max-resolution: 1dppx)');
  // The 612px crop starts at (1672 - 612) * 60%. Keep the same crop after
  // background-size: cover, including the backdrop's 9px bleed on each side.
  const portrait = matchMedia('(max-width: 700px) and (min-height: 480px) and (max-aspect-ratio: 3/5)');
  const small = ref(compact.matches);
  const tall = ref(portrait.matches);
  const updateSize = () => { small.value = compact.matches; tall.value = portrait.matches; };
  compact.addEventListener('change', updateSize);
  portrait.addEventListener('change', updateSize);
  onUnmounted(() => {
    compact.removeEventListener('change', updateSize);
    portrait.removeEventListener('change', updateSize);
  });
  const desired = computed(() => {
    const src = override.value || night.value || pool.value[index.value] || theme.value?.image;
    if (src !== '/hill.png') return src;
    if (tall.value && theme.value?.mobileX === 60 && !theme.value.tint) return portraitHill;
    return small.value ? smallHill : hill;
  });
  imageSource.value = desired.value;
  const previousImage = ref<string>();
  const accent = ref<string>();
  watch([desired, () => theme.value?.tint], async ([src, tint], _, cleanup) => {
    let cancelled = false;
    cleanup(() => { cancelled = true; });
    if (!tint) accent.value = undefined;
    if (!src) { previousImage.value = imageSource.value = undefined; return; }
    if (src === imageSource.value && !tint) return;
    const img = new Image();
    img.src = src;
    try { await img.decode(); } catch { return; }
    if (cancelled) return;
    if (imageSource.value !== src) {
      previousImage.value = still.value ? undefined : imageSource.value;
      imageSource.value = src;
    }
    if (tint) {
      try { accent.value = sample(img); } catch { accent.value = undefined; }
    }
  }, {immediate:true});
  watch(still, () => { previousImage.value = undefined; });
  return { imageSource, previousImage, accent };
}
