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

const statusIcon = computed<IconName>(() =>
  viewState.value === 'up' ? 'check-circle' : 'alert-circle',
);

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

  const rows: DetailRow[] = [
    {
      labelKey: 'status.details.endpoint',
      value: t('status.details.endpointValue'),
      mono: true,
    },
  ];

  if (current.outcome === 'up') {
    rows.push(
      { labelKey: 'status.details.serviceStatus', value: current.status, mono: true },
      { labelKey: 'status.details.httpStatus', value: String(current.httpStatus), mono: true },
      { labelKey: 'status.details.checkedAt', value: formatTime(current.checkedAt) },
      { labelKey: 'status.details.latency', value: formatLatency(current.latencyMs) },
    );
    if (current.requestId) {
      rows.push({ labelKey: 'status.details.requestId', value: current.requestId, mono: true });
    }
    return rows;
  }

  if (current.outcome === 'down') {
    rows.push(
      { labelKey: 'status.details.httpStatus', value: String(current.httpStatus), mono: true },
      { labelKey: 'status.details.errorCode', value: current.code, mono: true },
    );
    if (current.message) {
      rows.push({ labelKey: 'status.details.message', value: current.message });
    }
    if (current.requestId) {
      rows.push({ labelKey: 'status.details.requestId', value: current.requestId, mono: true });
    }
    rows.push(
      { labelKey: 'status.details.checkedAt', value: formatTime(current.checkedAt) },
      { labelKey: 'status.details.latency', value: formatLatency(current.latencyMs) },
    );
    return rows;
  }

  if (current.httpStatus !== null) {
    rows.push({
      labelKey: 'status.details.httpStatus',
      value: String(current.httpStatus),
      mono: true,
    });
  }
  if (current.code) {
    rows.push({ labelKey: 'status.details.errorCode', value: current.code, mono: true });
  }
  if (current.message) {
    rows.push({ labelKey: 'status.details.message', value: current.message });
  }
  if (current.requestId) {
    rows.push({ labelKey: 'status.details.requestId', value: current.requestId, mono: true });
  }
  rows.push({ labelKey: 'status.details.checkedAt', value: formatTime(current.checkedAt) });
  if (current.latencyMs !== null) {
    rows.push({ labelKey: 'status.details.latency', value: formatLatency(current.latencyMs) });
  }
  return rows;
});

function retry(): void {
  void health.check();
}
</script>

<template>
  <article class="glass-surface status-panel" :aria-busy="isChecking">
    <div class="status-row">
      <div class="status-main">
        <span class="status-orb" :class="toneClass" aria-hidden="true">
          <span v-if="isChecking" class="spinner"></span>
          <AppIcon v-else :name="statusIcon" :size="20" />
        </span>
        <div class="status-copy" role="status" aria-live="polite" aria-atomic="true">
          <p class="status-title">{{ t(statusTitleKey) }}</p>
          <p class="status-description">{{ statusDescription }}</p>
        </div>
      </div>

      <div v-if="viewState === 'up' || isFailure" class="status-actions">
        <button
          v-if="viewState === 'up'"
          type="button"
          class="btn btn-quiet btn-compact"
          @click="retry"
        >
          <AppIcon name="refresh" :size="16" />
          <span>{{ t('status.refresh') }}</span>
        </button>
        <button v-if="isFailure" type="button" class="btn btn-primary" @click="retry">
          <AppIcon name="refresh" :size="18" />
          <span>{{ t('status.retry') }}</span>
        </button>
      </div>
    </div>

    <p v-if="isFailure" class="status-hint">{{ t('status.retryHint') }}</p>

    <details v-if="detailRows.length > 0" class="status-details">
      <summary>
        <span>{{ t('status.details.title') }}</span>
        <AppIcon name="chevron-down" :size="16" />
      </summary>
      <dl class="detail-grid">
        <div v-for="row in detailRows" :key="row.labelKey" class="detail-item">
          <dt>{{ t(row.labelKey) }}</dt>
          <dd :class="{ 'font-mono': row.mono }">{{ row.value }}</dd>
        </div>
      </dl>
    </details>
  </article>
</template>
