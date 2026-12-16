<script setup lang="ts">
import { computed, ref } from 'vue'
import type { Component } from 'vue'
import { Check, Monitor, Moon, Sunny } from '@element-plus/icons-vue'

import { useI18n, type MessageKey } from '@/i18n'
import { useThemeStore, type ThemeMode } from '@/stores/theme'

const { t } = useI18n()
const theme = useThemeStore()
const menuOpen = ref(false)

const MODE_KEYS: Record<ThemeMode, MessageKey> = {
  system: 'theme.modes.system',
  light: 'theme.modes.light',
  dark: 'theme.modes.dark',
}

const MODE_ICONS: Record<ThemeMode, Component> = {
  system: Monitor,
  light: Sunny,
  dark: Moon,
}

const MODES: Array<{ value: ThemeMode; icon: Component }> = [
  { value: 'system', icon: Monitor },
  { value: 'light', icon: Sunny },
  { value: 'dark', icon: Moon },
]

const currentIcon = computed<Component>(() => MODE_ICONS[theme.mode])

function modeLabel(mode: ThemeMode): string {
  return t(MODE_KEYS[mode])
}

function handleCommand(command: unknown): void {
  if (command === 'system' || command === 'light' || command === 'dark') {
    theme.setMode(command)
  }
}

function handleVisibleChange(visible: boolean): void {
  menuOpen.value = visible
}
</script>

<template>
  <el-dropdown
    trigger="click"
    placement="bottom-end"
    @command="handleCommand"
    @visible-change="handleVisibleChange"
  >
    <button
      type="button"
      class="theme-trigger"
      :aria-label="t('theme.triggerLabel', { mode: modeLabel(theme.mode) })"
      :aria-expanded="menuOpen"
      aria-haspopup="menu"
      :title="t('theme.menuLabel')"
    >
      <el-icon :size="18" aria-hidden="true">
        <component :is="currentIcon" />
      </el-icon>
      <span class="theme-trigger__label">{{ modeLabel(theme.mode) }}</span>
    </button>
    <template #dropdown>
      <el-dropdown-menu>
        <el-dropdown-item
          v-for="option in MODES"
          :key="option.value"
          :command="option.value"
          :class="{ 'is-active': theme.mode === option.value }"
        >
          <el-icon aria-hidden="true">
            <component :is="option.icon" />
          </el-icon>
          <span>{{ modeLabel(option.value) }}</span>
          <el-icon v-if="theme.mode === option.value" class="theme-check" aria-hidden="true">
            <Check />
          </el-icon>
        </el-dropdown-item>
      </el-dropdown-menu>
    </template>
  </el-dropdown>
</template>

<style scoped>
.theme-trigger {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 0.4375rem;
  min-height: 2.75rem;
  padding: 0 0.875rem;
  border: 1px solid color-mix(in srgb, var(--edge) 85%, transparent);
  border-radius: 999px;
  background-color: color-mix(in srgb, var(--glass) 70%, transparent);
  color: var(--ink);
  font-family: var(--body);
  font-size: 0.875rem;
  font-weight: 500;
  line-height: 1.2;
  cursor: pointer;
  transition:
    border-color var(--duration) ease,
    background-color var(--duration) ease,
    color var(--duration) ease;
}

.theme-trigger:hover {
  border-color: color-mix(in srgb, var(--accent) 50%, var(--edge));
  background-color: color-mix(in srgb, var(--accent) 8%, var(--glass));
  color: var(--accent);
}

.theme-trigger:focus-visible {
  outline: 3px solid var(--accent);
  outline-offset: 2px;
}

@media (max-width: 47.99rem) {
  .theme-trigger {
    width: 2.75rem;
    padding: 0;
  }

  .theme-trigger__label {
    display: none;
  }
}
</style>
