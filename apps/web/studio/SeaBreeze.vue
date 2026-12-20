<script setup lang="ts">
import { ref } from 'vue';

const layer = ref<HTMLElement>();
function scatter(x: number, y: number) {
  if (!layer.value) return;
  for (const fleck of layer.value.querySelectorAll('i')) {
    const box = fleck.getBoundingClientRect();
    const dx = box.left + box.width / 2 - x;
    const dy = box.top + box.height / 2 - y;
    const distance = Math.hypot(dx, dy);
    if (!box.width || distance >= 180) continue;
    const push = 30 * (1 - distance / 180) / Math.max(distance, 1);
    // Keep the existing drift on translate, independent of the brief push.
    const start = getComputedStyle(fleck).transform;
    fleck.getAnimations().find(animation => animation.id === 'scatter')?.cancel();
    fleck.animate([
      { transform: start, easing: 'ease-out' },
      { transform: 'translate(' + dx * push + 'px,' + dy * push + 'px)', offset: 0.23, easing: 'ease-in-out' },
      { transform: 'none' },
    ], { duration: 1150, id: 'scatter' });
  }
}
defineExpose({ scatter });

// Stable positions keep the composition unchanged across theme switches.
const flecks = Array.from({ length: 58 }, (_, i) => {
  const y = (i * 37.37 + 4) % 98;
  const margin = y < 15 || y > 78 ? 46 : 15;
  const edge = 2 + ((i * 13.79) % margin);
  const narrowEdge = y < 20 || y > 78 ? edge : 2 + (edge % 3);
  const size = i % 5 === 0 ? 8 : 2 + (i % 3);
  return {
    '--mobile-x': (i % 2 ? narrowEdge : 100 - narrowEdge) + '%',
    '--x': (i % 2 ? edge : 100 - edge) + '%',
    top: y + '%',
    width: size + 'px',
    '--angle': ((i * 79) % 150) - 75 + 'deg',
    '--alpha': 0.28 + (i % 6) * 0.07,
    animationDuration: 13 + (i % 12) + 's',
    animationDelay: -(i * 2.37) + 's',
  };
});
// Two sets of fine-print wave contours cross at the page edges.
const tide = Array.from(
  { length: 14 },
  (_, i) =>
    'M-20 ' +
    (90 + i * 7) +
    ' C220 ' +
    (12 + i * 15) +
    ' 390 ' +
    (232 - i * 4) +
    ' 690 ' +
    (176 + i * 5) +
    ' S1060 ' +
    (22 + i * 14) +
    ' 1460 ' +
    (136 + i * 3),
);
</script>
<template>
  <div ref="layer" class="breeze" aria-hidden="true">
    <svg class="water" viewBox="0 0 1440 255" preserveAspectRatio="none">
      <path v-for="d in tide" :key="d" :d="d" />
      <path class="sand" d="M-20 105 C320 204 403 105 716 200 S1280 62 1460 86" />
    </svg>
    <svg class="birds" viewBox="0 0 156 78">
      <path
        d="M5 47q15 -5 25 3 4 -11 19 -16 M72 20q19 -4 31 7 9 -12 32 -12 M107 61q8 -4 16 0 5 -7 17 -9"
      />
    </svg>
    <i v-for="(style, i) in flecks" :key="i" :style="style" />
  </div>
</template>
<style scoped>
.breeze {
  position: absolute;
  inset: 0;
  overflow: hidden;
  pointer-events: none;
  z-index: -1;
  --sea: #dcfaff;
  --ochre: #ffdc91;
}
[data-theme='dark'] .breeze {
  --sea: #83c7c5;
  --ochre: #ffca82;
}
.water {
  position: absolute;
  bottom: 0;
  left: 0;
  width: 100%;
  height: clamp(128px, 26vh, 300px);
  stroke: var(--sea);
  stroke-width: 0.8;
  opacity: 0.28;
}
.sand {
  stroke: var(--ochre);
  stroke-width: 1.6;
}
.birds {
  position: absolute;
  right: 15%;
  top: 15%;
  width: clamp(93px, 11vw, 175px);
  stroke: var(--sea);
  opacity: 0.62;
  stroke-width: 1.5;
}
i {
  position: absolute;
  left: var(--x);
  --dx: 10px;
  aspect-ratio: 1;
  border-radius: 50%;
  background: var(--sea);
  opacity: var(--alpha);
  rotate: var(--angle);
}
i:nth-of-type(3n + 1) {
  background: var(--ochre);
}
i:nth-of-type(5n + 1) {
  aspect-ratio: 2.3;
  border-radius: 95% 0 95% 0;
}
[data-season=spring] .breeze i {
  background:#ffe0df;border-radius:4% 85% 20% 80%;aspect-ratio:.74;
  box-shadow:inset 1px 1px #fff8;
}
[data-season=summer] .breeze i {
  background:#fbffb7;box-shadow:0 0 4px #fff59c,0 0 11px 3px #edff7aaa;
  border-radius:50%;aspect-ratio:1;max-width:4px;
}
[data-season=autumn] .breeze i {
  aspect-ratio:1.85;border-radius:90% 4%;background:linear-gradient(155deg,#ffe8a0,#ed8939);
}
[data-season=winter] .breeze i {
  background:white;box-shadow:0 0 4px #fff9;border-radius:50%;aspect-ratio:1;max-width:5px;
}
@media (prefers-reduced-motion: no-preference) {
  .breeze i {
    animation-name: drift;
    animation-timing-function: ease-in-out;
    animation-iteration-count: infinite;
    animation-direction: alternate;
  }
  [data-season=spring] .breeze i, [data-season=autumn] .breeze i, [data-season=winter] .breeze i {
    animation-name:fall;animation-direction:normal;
  }
}
@keyframes fall {
  from {translate:0 -14vh;opacity:0}
  18% {opacity:var(--alpha)}
  55% {translate:calc(2 * var(--dx)) 3vh;rotate:calc(var(--angle) + 95deg)}
  80% {opacity:var(--alpha)}
  to {translate:calc(-1 * var(--dx)) 21vh;rotate:calc(var(--angle) + 190deg);opacity:0}
}
@keyframes drift {
  from {
    translate: calc(-1 * var(--dx)) 17px;
    rotate: var(--angle);
  }
  55% {
    translate: var(--dx) -5px;
    opacity: calc(var(--alpha) * 0.55);
  }
  to {
    translate: calc(var(--dx) / 2) -27px;
    rotate: calc(var(--angle) + 64deg);
  }
}
@media (max-width: 700px) {
  .birds {
    top: 12%;
    right: 10%;
    width: 86px;
  }
  .water {
    height: 16vh;
    width: 150%;
    left: -28%;
  }
  i:nth-of-type(4n),
  i:nth-of-type(4n + 3) {
    display: none;
  }
  i {
    left: var(--mobile-x);
    --dx: 2px;
    scale: 0.8;
  }
}
@media (max-height: 620px) {
  .birds {
    display: none;
  }
  .water {
    height: 105px;
  }
}
</style>
