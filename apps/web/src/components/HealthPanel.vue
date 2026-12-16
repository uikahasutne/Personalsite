<script setup lang="ts">
import { storeToRefs } from 'pinia';
import { computed, onMounted } from 'vue';
import type { HealthResult } from '@/api/health';
import { useI18n, type MessageKey } from '@/i18n';
import { useHealthStore } from '@/stores/health';
import AppIcon from './AppIcon.vue';
import type { IconName } from './icon-data';

interface DetailRow {
  labelKey: MessageKey;
  value: string;
  mono?: boolean;
}

type ViewState = 'checking' | 'up' | 'down' | 'error';

const { t, locale } = useI18n();
const health = useHealthStore();
const { phase, result } = storeToRefs(health);

onMounted(() => {
  void health.check();
});

const viewState = computed<ViewState>(() => {
  if (phase.value === 'idle' || phase.value === 'checking') return 'checking';
  return phase.value;
});

const isChecking = computed(() => viewState.value === 'checking');
const isFailure = computed(() => viewState.value === 'down' || viewState.value === 'error');
const toneClass = computed(() => `is-${viewState.value}`);

const statusTagKey = computed<MessageKey>(() => {
  switch (viewState.value) {
    case 'checking':
      return 'status.tagChecking';
    case 'up':
      return 'status.tagUp';
    case 'down':
      return 'status.tagDown';
    default:
      return 'status.tagError';
  }
});

const statusTitleKey = computed<MessageKey>(() => {
  switch (viewState.value) {
    case 'checking':
      return 'status.checkingTitle';
    case 'up':
      return 'status.upTitle';
    case 'down':
      return 'status.downTitle';
    default:
      return 'status.errorTitle';
  }
});

const statusDescription = computed(() => {
  switch (viewState.value) {
    case 'checking':
      return t('status.checkingDescription');
    case 'up':
      return t('status.upDescription');
    case 'down':
      return t('status.downDescription');
    default: {
      const current = result.value;
      if (current && current.outcome === 'error') {
        if (current.reason === 'timeout') return t('status.errorTimeout');
        if (current.reason === 'network') return t('status.errorNetwork');
        if (current.reason === 'http' && current.httpStatus !== null) {
          return t('status.errorHttp', { status: current.httpStatus });
        }
        return t('status.errorUnexpected');
      }
      return t('status.errorNetwork');
    }
  }
});

const statusIcon = computed<IconName>(() => {
  if (viewState.value === 'up') return 'check-circle';
  if (viewState.value === 'checking') return 'activity';
  return 'alert-circle';
});

const timeFormatter = computed(
  () =>
    new Intl.DateTimeFormat(locale.value, {
      month: '2-digit',
      day: '2-digit',
      hour: '2-digit',
      minute: '2-digit',
      second: '2-digit',
      hour12: false,
    }),
);

function formatTime(timestamp: number): string {
  return timeFormatter.value.format(new Date(timestamp));
}

function formatLatency(latencyMs: number): string {
  return t('status.latencyValue', { ms: latencyMs });
}

const detailRows = computed<DetailRow[]>(() => {
  const current: HealthResult | null = result.value;
  if (!current) return [];

  if (current.outcome === 'up') {
    const rows: DetailRow[] = [
      { labelKey: 'status.detail.serviceStatus', value: current.status, mono: true },
      { labelKey: 'status.detail.httpStatus', value: String(current.httpStatus), mono: true },
      { labelKey: 'status.detail.checkedAt', value: formatTime(current.checkedAt) },
      { labelKey: 'status.detail.latency', value: formatLatency(current.latencyMs) },
    ];
    if (current.requestId) {
      rows.push({ labelKey: 'status.detail.requestId', value: current.requestId, mono: true });
    }
    return rows;
  }

  if (current.outcome === 'down') {
    const rows: DetailRow[] = [
      { labelKey: 'status.detail.httpStatus', value: String(current.httpStatus), mono: true },
      { labelKey: 'status.detail.errorCode', value: current.code, mono: true },
    ];
    if (current.message) {
      rows.push({ labelKey: 'status.detail.message', value: current.message });
    }
    if (current.requestId) {
      rows.push({ labelKey: 'status.detail.requestId', value: current.requestId, mono: true });
    }
    rows.push({ labelKey: 'status.detail.checkedAt', value: formatTime(current.checkedAt) });
    rows.push({ labelKey: 'status.detail.latency', value: formatLatency(current.latencyMs) });
    return rows;
  }

  const rows: DetailRow[] = [];
  if (current.httpStatus !== null) {
    rows.push({
      labelKey: 'status.detail.httpStatus',
      value: String(current.httpStatus),
      mono: true,
    });
  }
  if (current.code) {
    rows.push({ labelKey: 'status.detail.errorCode', value: current.code, mono: true });
  }
  if (current.message) {
    rows.push({ labelKey: 'status.detail.message', value: current.message });
  }
  if (current.requestId) {
    rows.push({ labelKey: 'status.detail.requestId', value: current.requestId, mono: true });
  }
  rows.push({ labelKey: 'status.detail.checkedAt', value: formatTime(current.checkedAt) });
  if (current.latencyMs !== null) {
    rows.push({ labelKey: 'status.detail.latency', value: formatLatency(current.latencyMs) });
  }
  return rows;
});

function retry(): void {
  void health.check();
}
</script>

<template>
  <article class="glass-surface health-card" :aria-busy="isChecking">
    <div class="health-head">
      <div class="health-meta">
        <span class="status-tag" :class="toneClass">
          <span class="status-dot" aria-hidden="true"></span>
          <span>{{ t(statusTagKey) }}</span>
        </span>
        <span class="endpoint-chip">
          <AppIcon name="server" :size="15" />
          <span class="sr-only">{{ t('status.endpointLabel') }}</span>
          <code>{{ t('status.endpoint') }}</code>
        </span>
      </div>

      <button
        v-if="viewState === 'up'"
        type="button"
        class="btn btn-secondary btn-compact"
        @click="retry"
      >
        <AppIcon name="refresh" :size="16" />
        <span>{{ t('status.refresh') }}</span>
      </button>
    </div>

    <div class="health-status" role="status" aria-live="polite" aria-atomic="true">
      <span class="status-orb" :class="toneClass" aria-hidden="true">
        <span v-if="isChecking" class="spinner"></span>
        <AppIcon v-else :name="statusIcon" :size="24" />
      </span>
      <div class="min-w-0">
        <h3 class="health-title">{{ t(statusTitleKey) }}</h3>
        <p class="health-description">{{ statusDescription }}</p>
      </div>
    </div>

    <div v-if="isFailure" class="health-retry">
      <button type="button" class="btn btn-primary" @click="retry">
        <AppIcon name="refresh" :size="18" />
        <span>{{ t('status.retry') }}</span>
      </button>
      <p class="text-sm text-muted">{{ t('status.retryHint') }}</p>
    </div>

    <dl v-if="detailRows.length > 0" class="health-details">
      <div v-for="row in detailRows" :key="row.labelKey" class="detail-item">
        <dt>{{ t(row.labelKey) }}</dt>
        <dd :class="{ 'font-mono': row.mono }">{{ row.value }}</dd>
      </div>
    </dl>
  </article>
</template>
