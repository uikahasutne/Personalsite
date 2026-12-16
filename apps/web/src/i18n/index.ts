import { ref } from 'vue';
import en from './messages/en';
import ja from './messages/ja';
import zhCN, { type MessageKey } from './messages/zh-CN';

export type { MessageKey };
export type Locale = 'zh-CN' | 'en' | 'ja';
export type Translator = (
  key: MessageKey,
  params?: Record<string, string | number>,
) => string;

const catalogs: Record<Locale, Record<MessageKey, string>> = {
  'zh-CN': zhCN,
  en,
  ja,
};

const currentLocale = ref<Locale>('zh-CN');

export function useI18n() {
  function t(key: MessageKey, params?: Record<string, string | number>): string {
    const template = catalogs[currentLocale.value][key] ?? zhCN[key];
    if (!params) return template;
    return template.replace(/\{(\w+)\}/g, (match, name: string) => {
      const value = params[name];
      return value === undefined ? match : String(value);
    });
  }

  return { locale: currentLocale, t };
}
