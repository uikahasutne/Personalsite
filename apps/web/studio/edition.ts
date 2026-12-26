import type { posts } from './posts';
import { getArticle, listArticles, type Summary } from '../src/api/articles';

export const publishedPostsOnly = import.meta.env.VITE_PUBLISHED_POSTS === 'yes';
export const author = {
  name: 'uikahasutne',
  site: "uikahasutne's Blog",
  avatar: '/mark.svg',
  github: 'https://github.com/uikahasutne',
  intro: '写代码，也带着相机四处走走。',
  notice: '海边散步系列更新到了第三篇。',
};
export const scenery = {
  mode: '切换方式', modes: {fixed:'固定', random:'每次打开随机', cycle:'定时轮播', clock:'按时段'},
  pool: '参与切换的壁纸', poolHint:'主壁纸始终参与。深色模式专用壁纸优先。进入其他栏目后暂停轮播。',
  schedule:'按本地时间切换', single:'再勾选至少一张壁纸，即可自动切换。', local:'本机图片', interval:'轮播间隔', seconds:'秒',
  color:'从壁纸提取首页强调色', season:'粒子样式',
  seasons:{default:'浮尘',auto:'跟随季节',spring:'春樱',summer:'夏夜萤火',autumn:'秋叶',winter:'冬雪'},
  quotes:'轮换一言', list:'一言内容', hint:'每行一句，每 10 秒淡入下一句。留空使用简介，减弱动效时固定显示。',
  samples:'风把树影写在窗台上。\n今天也留一点时间给喜欢的事。\n晚霞落在回家的路上。',
};
export const homeTools = {
  social: '首页社交入口', add: '添加入口', remove: '删除', up: '上移', down: '下移',
  label: '名称', address: '链接地址', icon: '图标', newTab: '新窗口打开',
  invalid: '请填写名称及有效的网址、站内路径或 mailto 邮箱地址。',
  nav: '栏目顺序', hint: '首页和更多固定在两端。手机底栏显示前三个栏目，其余收进更多。',
  icons: { github: 'GitHub', mail: '邮件', camera: '相机', link: '链接', globe: '网站' },
};
export const signature = {
  fonts: { classic: '经典', sans: '简洁黑体', script: '楷书' },
  spacing: { normal: '标准', compact: '紧凑', loose: '舒展' },
  frames: { white: '细白边', double: '双线', none: '无边框' },
  font: '署名字体', density: '排版间距', frame: '头像边框',
  hint: '回车换行，用 **文字** 标出重点。',
  focus: { x:'桌面水平焦点', mobileX:'手机水平焦点', y:'桌面垂直焦点', mobileY:'手机垂直焦点', shade:'暗色遮罩' },
  sparkle: '点击星尘',
};
export const welcome = {
  hello: '你好，我是 ',
  start: '写代码，',
  focus: '也带着相机',
  end: '四处走走。',
  edit: '自定义首页链接',
  hint: '在 GitHub 旁显示，仅本浏览器可见。',
  label: '链接文字',
  url: '跳转地址',
  invalid: '请填写链接文字和有效的 https://、http:// 或以 / 开头的站内地址。',
  failed: '保存失败，请检查浏览器的本地存储权限。',
  save: '保存',
  remove: '移除链接',
  cancel: '取消',
};
export const pages = ['/d', '/d/articles', '/d/notes', '/d/life', '/d/projects', '/d/about', '/d/community'];
export const labels = {
  coast: ['首页', '文章', '笔记', '生活', '项目', '关于', '更多'],
  zh: ['首页', '文章', '生活', '关于我'],
  en: ['Home', 'Writing', 'Life', 'About'],
  ja: ['ホーム', '記事', '暮らし', '自己紹介'],
};
export type Post = Omit<(typeof posts)[number], 'cover'> & {
  cover: string;
  bodyUrl?: string;
  categoryCover?: string;
  tags?: string[];
  contentType?: 'ARTICLE' | 'NOTE';
  related?: {slug:string;title:string}[];
  previous?: {slug:string;title:string} | null;
  next?: {slug:string;title:string} | null;
};
// Share in-flight loads with the reader and full-text search, only for this page.
const bodies = new Map<string, Promise<string>>();
async function fetchBody(url: string) {
  for (let attempt = 0; ; attempt++) {
    const response = await fetch(url, {signal: AbortSignal.timeout(12000)}).catch(() => null);
    if (response?.ok) {
      const text: unknown = await response.json();
      if (typeof text !== 'string') throw Error('Invalid Markdown');
      return text;
    }
    if (attempt || (response && response.status < 500)) throw Error('Markdown unavailable');
    await new Promise(resolve => setTimeout(resolve, 350));
  }
}
export async function bodyOf(post: Post): Promise<string> {
  const url = post.bodyUrl;
  if (!url) return post.markdown;
  if (!/^\/content\/[a-f0-9]{64}\.json$/.test(url)) throw Error('Invalid content path');
  let pending = bodies.get(url);
  if (!pending) {
    pending = fetchBody(url).catch(error => {
      bodies.delete(url);
      throw error;
    });
    bodies.set(url, pending);
  }
  return pending;
}
const convert = (p: Summary): Post => ({
  slug: p.slug,
  title: p.title,
  excerpt: p.excerpt,
  date: p.publishedAt?.slice(0, 10) ?? '',
  category: p.category?.name ?? '',
  tags: p.tags.map(t => t.name),
  contentType: p.contentType, notebook: p.contentType === 'NOTE' ? p.category?.name : undefined,
  categoryCover: p.category?.coverUrl,
  cover: p.coverUrl,
  markdown: '',
});
export async function read(mode: string, slug: string, retry: boolean): Promise<Post[]> {
  if (mode === 'error' && !retry) throw Error();
  if (mode === 'empty') return [];
  if (mode === 'api') {
    if (slug) {
      const p = await getArticle(slug);
      return [{ ...convert(p), markdown: p.markdown, previous:p.previous, next:p.next, related:p.related }];
    }
    const first=await listArticles();
    const items=new Map(first.items.map(item=>[item.id,item]));
    const pages=Math.ceil(first.total/Math.max(1,first.size));
    for(let page=2;page<=pages;page++){
      const batch=await listArticles({page,size:first.size});
      if(!batch.items.length)break;
      for(const item of batch.items)items.set(item.id,item);
    }
    return [...items.values()].map(convert);
  }
  const { posts } = await import('./posts');
  const rows =
    mode === 'long'
      ? posts.map((p) => ({
          ...p,
          title: p.title + ' · ' + '阅读与旅行'.repeat(15) + 'VeryLongTitle'.repeat(6),
        }))
      : posts;
  if (!slug) return rows;
  const post = rows.find(p => p.slug === slug);
  return post ? [{...post, markdown: await bodyOf(post)}] : [];
}

export function section(p: Post, mode: string) {
  if (p.contentType) return p.contentType === 'NOTE' ? 1 : 0;
  if (p.category === '笔记') return 1;
  if (publishedPostsOnly || mode === 'api') return p.category === '生活' ? 2 : 0;
  if (
    ['cache-hit-rate', 'slow-query-notes', 'cursor-pagination', 'state-machine-testing'].includes(p.slug)
  )
    return 1;
  return [
    'seaside-desk',
    'markdown-render-pipeline',
    'film-and-screen',
    'slow-tea',
    'design-tokens',
  ].includes(p.slug)
    ? 0
    : 2;
}

const covers: Record<string, string> = {
  'markdown-render-pipeline': '/train.png',
  'film-and-screen': '/hill.png',
  'slow-tea': '/desk.png',
  'design-tokens': '/hill.png',
};
export function coverFor(p: Post, mode: string) {
  return p.cover || (publishedPostsOnly || mode === 'api' ? '' : covers[p.slug]);
}
