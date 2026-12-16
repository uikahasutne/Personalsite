import { ref } from 'vue';

// Set by the article detail view so document.title can combine the article
// title with the latest site SEO title / brand name.
export const detailTitle = ref<string | null>(null);

export function setDetailTitle(title: string | null): void {
  detailTitle.value = title;
}
