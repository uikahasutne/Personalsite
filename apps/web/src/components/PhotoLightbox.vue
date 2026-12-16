<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import AppIcon from '@/components/AppIcon.vue';
import { useI18n } from '@/i18n';

export interface LightboxPhoto {
  key: string;
  src: string;
  alt: string;
  caption: string;
}

const props = defineProps<{
  photos: LightboxPhoto[];
  index: number;
  albumTitle: string;
}>();

const emit = defineEmits<{
  close: [];
  'update:index': [value: number];
}>();

const { t } = useI18n();
const dialogRef = ref<HTMLElement | null>(null);
const closeRef = ref<HTMLButtonElement | null>(null);
const failed = ref(false);
let restoreFocus: HTMLElement | null = null;

const current = computed(() => props.photos[props.index] ?? null);
const hasPrev = computed(() => props.photos.length > 1);
const counter = computed(() =>
  t('albums.viewer.counter', { index: props.index + 1, total: props.photos.length }),
);

watch(
  () => current.value?.src,
  () => {
    failed.value = false;
  },
);

function go(step: number): void {
  if (props.photos.length < 2) return;
  const next = (props.index + step + props.photos.length) % props.photos.length;
  emit('update:index', next);
}

function close(): void {
  emit('close');
}

function onKeydown(event: KeyboardEvent): void {
  if (event.key === 'Escape') {
    event.preventDefault();
    close();
    return;
  }
  if (event.key === 'ArrowLeft') {
    event.preventDefault();
    go(-1);
    return;
  }
  if (event.key === 'ArrowRight') {
    event.preventDefault();
    go(1);
    return;
  }
  if (event.key === 'Tab' && dialogRef.value) {
    const focusable = dialogRef.value.querySelectorAll<HTMLElement>('button:not([disabled])');
    const first = focusable[0];
    const last = focusable[focusable.length - 1];
    if (!first || !last) return;
    if (event.shiftKey && document.activeElement === first) {
      event.preventDefault();
      last.focus();
    } else if (!event.shiftKey && document.activeElement === last) {
      event.preventDefault();
      first.focus();
    }
  }
}

onMounted(() => {
  restoreFocus = document.activeElement instanceof HTMLElement ? document.activeElement : null;
  document.body.classList.add('photo-viewer-open');
  document.addEventListener('keydown', onKeydown, true);
  void nextTick(() => closeRef.value?.focus());
});

onBeforeUnmount(() => {
  document.removeEventListener('keydown', onKeydown, true);
  document.body.classList.remove('photo-viewer-open');
  const target = restoreFocus;
  restoreFocus = null;
  if (target && target.isConnected) {
    void nextTick(() => target.focus());
  }
});
</script>

<template>
  <div
    class="photo-viewer"
    role="dialog"
    aria-modal="true"
    :aria-label="t('albums.viewer.dialogLabel')"
    @click.self="close"
  >
    <div ref="dialogRef" class="photo-viewer-panel">
      <header class="photo-viewer-bar">
        <p class="photo-viewer-title">
          <span class="photo-viewer-album">{{ albumTitle }}</span>
          <span class="photo-viewer-counter" aria-live="polite">{{ counter }}</span>
        </p>
        <button
          ref="closeRef"
          type="button"
          class="photo-viewer-button"
          :aria-label="t('albums.viewer.close')"
          @click="close"
        >
          <AppIcon name="close" :size="20" />
        </button>
      </header>

      <div class="photo-viewer-stage">
        <button
          v-if="hasPrev"
          type="button"
          class="photo-viewer-button photo-viewer-nav photo-viewer-nav--prev"
          :aria-label="t('albums.viewer.prev')"
          @click="go(-1)"
        >
          <AppIcon name="chevron-left" :size="24" />
        </button>

        <div v-if="current" class="photo-viewer-frame">
          <img
            v-if="!failed"
            :key="current.src"
            class="photo-viewer-image"
            :src="current.src"
            :alt="current.alt"
            decoding="async"
            @error="failed = true"
          />
          <p v-else class="photo-viewer-failed" role="alert">
            <AppIcon name="alert-circle" :size="20" />
            <span>{{ t('albums.photoLoadError') }}</span>
          </p>
          <p v-if="current.caption" class="photo-viewer-caption">{{ current.caption }}</p>
        </div>

        <button
          v-if="hasPrev"
          type="button"
          class="photo-viewer-button photo-viewer-nav photo-viewer-nav--next"
          :aria-label="t('albums.viewer.next')"
          @click="go(1)"
        >
          <AppIcon name="chevron-right" :size="24" />
        </button>
      </div>

      <p class="photo-viewer-hint">{{ t('albums.viewer.hint') }}</p>
    </div>
  </div>
</template>
