// Only the unauthenticated public API may supply static content.
async function get(path, origin) {
  const response = await fetch(origin + '/api/v1/articles' + path, {
    redirect: 'error', signal: AbortSignal.timeout(10000),
  });
  if (!response.ok) throw Error('读取本地公开文章失败，HTTP ' + response.status);
  return response.json();
}

async function index(origin) {
  const entries = new Map();
  let total;
  for (let page = 1; ; page++) {
    const batch = await get('?page=' + page + '&size=20',origin);
    total ??= batch.total;
    if (!Number.isSafeInteger(total) || total !== batch.total || batch.page !== page ||
        !Array.isArray(batch.items) || !batch.items.length && total !== 0) {
      throw Error('文章分页异常，请重新构建。');
    }
    for (const item of batch.items) {
      if (!item.slug || entries.has(item.slug) || !item.publishedAt || !item.updatedAt ||
          (item.status && item.status !== 'PUBLISHED')) throw Error('公开文章列表异常。');
      entries.set(item.slug, [item.id, item.updatedAt, item.publishedAt]);
    }
    if (entries.size > total) throw Error('文章数量发生变化。');
    if (entries.size === total) return [...entries];
  }
}

export async function publishedPosts(origin='http://127.0.0.1:8080') {
  const entries = await index(origin);
  if (!entries.length) throw Error('没有已发布的文章。请先在本地管理端发布稿件，再重新构建。');
  const posts = [];
  for (const [slug, [id, updatedAt, publishedAt]] of entries) {
    const p = await get('/' + encodeURIComponent(slug),origin);
    if (p.id !== id || p.slug !== slug || p.updatedAt !== updatedAt || p.publishedAt !== publishedAt ||
        (p.status && p.status !== 'PUBLISHED') || !p.title || typeof p.markdown !== 'string' || !p.markdown.trim()) {
      throw Error('文章已变更或正文为空，请核对后重新构建。');
    }
    posts.push({
      slug, title: p.title, date: publishedAt.slice(0, 10), category: p.category?.name ?? '',
      markdown: p.markdown, excerpt: p.excerpt, cover: p.coverUrl || '', categoryCover: p.category?.coverUrl || '',
      tags: p.tags.map(t => t.name),
      contentType: p.contentType, notebook: p.contentType === 'NOTE' ? p.category?.name : undefined,
    });
  }
  if (JSON.stringify(entries) !== JSON.stringify(await index(origin))) {
    throw Error('构建期间文章发生变化，请重新构建。');
  }
  console.log('已读取公开稿件：' + posts.length);
  return posts;
}
