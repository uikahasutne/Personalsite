import { defineStore } from 'pinia';
import { ref } from 'vue';
import { checkHealth, type HealthResult } from '@/api/health';

export type HealthPhase = 'idle' | 'checking' | 'up' | 'down' | 'error';

export const useHealthStore = defineStore('health', () => {
  const phase = ref<HealthPhase>('idle');
  const result = ref<HealthResult | null>(null);
  let requestToken = 0;

  async function check(): Promise<void> {
    const token = ++requestToken;
    phase.value = 'checking';
    result.value = null;
    const next = await checkHealth();
    if (token !== requestToken) return;
    result.value = next;
    phase.value = next.outcome === 'up' ? 'up' : next.outcome === 'down' ? 'down' : 'error';
  }

  return { phase, result, check };
});
