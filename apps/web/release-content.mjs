import {createHash} from 'node:crypto';
import {publishedPosts} from './published-posts.mjs';

export async function publicFile(origin, path) {
  const response = await fetch(origin+path, {
    redirect:'error',signal:AbortSignal.timeout(15000),
  });
  if (!response.ok) throw Error('读取公开站点配置或图片失败 '+response.status);
  return response;
}

export async function publicContent(origin='http://127.0.0.1:8080') {
  const posts = await publishedPosts(origin);
  const settings = await (await publicFile(origin, '/api/v1/settings')).json();
  const profile = await (await publicFile(origin, '/api/v1/profile')).json();
  async function collection(name) {
    const rows = new Map();
    let total;
    for (let page=1; ;page++) {
      const batch = await (await publicFile(origin, '/api/v1/'+name+'?page='+page+'&size=20')).json();
      total ??= batch.total;
      if (!Number.isSafeInteger(total) || total !== batch.total || batch.page !== page || !Array.isArray(batch.items)) {
        throw Error(name+' 公开数据分页异常');
      }
      for (const item of batch.items) {
        if (!item.id || rows.has(item.id) || item.published === false) throw Error(name+' 公开记录异常');
        rows.set(item.id,item);
      }
      if (rows.size === total) return [...rows.values()];
      if (!batch.items.length || rows.size > total) throw Error(name+' 公开记录数量异常');
    }
  }
  const collections = {};
  for (const name of ['moments','projects','games','music','albums','photos']) {
    collections[name] = await collection(name);
  }
  return {posts,settings,profile,collections};
}

export function describe(content) {
  const {posts,collections} = content;
  const notes = posts.filter(p=>p.contentType === 'NOTE').length;
  return {
    revision:createHash('sha256').update(JSON.stringify(content)).digest('hex'),
    notes, articles:posts.length-notes, moments:collections.moments.length,
    other:Object.values(collections).reduce((count, rows)=>count+rows.length,0)-collections.moments.length,
  };
}

export function verifyRevision(content, expected) {
  const revision = describe(content).revision;
  if (expected && revision !== expected) throw Error('公开内容已变化，请重新确认。');
  return revision;
}
