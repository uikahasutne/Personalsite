<script setup lang="ts">
import {onMounted,ref,watch} from 'vue';
import {imageSizes,site} from './site';
import {MarkdownReader} from '@blog/markdown';
const props=defineProps<{source:string;title?:string;preview?:boolean}>();
defineEmits<{toc:[items:{id:string;text:string;level:number}[]]}>();
const root=ref<HTMLElement>();
const viewer=ref<HTMLDialogElement>();
const caption=ref('');
const content=ref('');
const labels={close:'关闭',expand:'展开',fold:'折叠',zoom:'放大',files:'代码文件',tip:'提示',note:'笔记',warning:'注意'};
function button(text:string,click:()=>void) {
  const el=document.createElement('button');
  el.type='button';
  el.textContent=text;
  el.addEventListener('click',click);
  return el;
}
function enhance(){
  const host=root.value?.querySelector('.md-content');
  if(!host)return;
  for(const img of host.querySelectorAll<HTMLImageElement>('img.md-image')){
    const size=imageSizes.get(img.getAttribute('src') ?? '');
    if(size) [img.width,img.height]=size;
  }
  for(const p of host.querySelectorAll('blockquote > p:first-child')){
    const marker=p.firstChild;
    if(!marker||marker.nodeType!==Node.TEXT_NODE)continue;
    const kind=marker.textContent?.match(/^\[!(TIP|NOTE|WARNING)\]/)?.[1]?.toLowerCase() as 'tip'|'note'|'warning'|undefined;
    if(!kind)continue;
    marker.textContent=marker.textContent!.slice(kind.length+3);
    const title=document.createElement('strong');
    title.textContent=labels[kind];
    p.prepend(title);
    p.parentElement!.dataset.callout=kind;
  }
  for(const figure of host.querySelectorAll<HTMLElement>('figure.md-code')){
    if(figure.dataset.ready)continue;
    figure.dataset.ready='yes';
    const head=figure.querySelector('figcaption')!;
    const pre=figure.querySelector('pre')!;
    const name=head.querySelector('.md-code-lang')!;
    if(figure.dataset.filename)name.textContent=figure.dataset.filename;
    const fold=button(labels.fold,()=>{
      pre.hidden=!pre.hidden;
      fold.textContent=pre.hidden?labels.expand:labels.fold;
      fold.setAttribute('aria-expanded',String(!pre.hidden));
    });
    fold.setAttribute('aria-expanded','true');
    const zoom=button(labels.zoom,()=>{
      caption.value=name.textContent??'';
      content.value=pre.textContent??'';
      viewer.value?.showModal();
    });
    head.append(fold,zoom);
    if(document.fullscreenEnabled){
      const full=button('全屏代码',async ()=>{
        try{
          if(document.fullscreenElement===figure)await document.exitFullscreen();
          else{if(pre.hidden)fold.click();await figure.requestFullscreen()}
        }catch{zoom.click()}
      });
      figure.addEventListener('fullscreenchange',()=>{
        full.textContent=document.fullscreenElement===figure?'退出全屏':'全屏代码';
      });
      head.append(full);
    }
    if(!figure.dataset.filename||figure.previousElementSibling?.matches('.md-code[data-filename]'))continue;
    const group=[figure];
    let next=figure.nextElementSibling;
    while(next instanceof HTMLElement&&next.matches('.md-code[data-filename]')){
      group.push(next);
      next=next.nextElementSibling;
    }
    if(group.length<2)continue;
    const tabs=document.createElement('div');
    tabs.className='file-tabs';
    tabs.setAttribute('role','group');
    tabs.setAttribute('aria-label',labels.files);
    group.forEach((item,i)=>{
      item.hidden=i!==0;
      const tab=button(item.dataset.filename!,()=>{
        group.forEach((block,n)=>{
          block.hidden=n!==i;
          tabs.children[n]!.setAttribute('aria-pressed',String(n===i));
        });
      });
      tab.setAttribute('aria-pressed',String(!i));
      tabs.append(tab);
    });
    figure.before(tabs);
  }
}
onMounted(enhance);
watch(()=>props.source,enhance,{flush:'post'});
function cite(event:ClipboardEvent) {
  const selection=window.getSelection();
  if (!props.title || props.preview || event.defaultPrevented || !event.clipboardData ||
      !selection?.rangeCount || selection.isCollapsed || !root.value) return;
  const range=selection.getRangeAt(0);
  const body=root.value.querySelector('.md-content');
  if (!body?.contains(range.commonAncestorContainer) ||
      range.cloneContents().querySelector('pre,code') ||
      selection.anchorNode?.parentElement?.closest('pre,code')) return;
  const text=selection.toString();
  if (text.trim().length<120) return;
  const url=new URL(location.pathname,location.origin);
  for(const key of ['note','post']) {
    const slug=new URLSearchParams(location.search).get(key);
    if(slug) url.searchParams.set(key,slug);
  }
  event.clipboardData.setData('text/plain',text+'\n\n来源：《'+props.title+'》 '+url.href);
  event.preventDefault();
}
</script>
<template>
  <div ref="root" class="studio-markdown" @copy="cite">
    <MarkdownReader :source="source" :preview="preview" @toc="$emit('toc',$event)" />
    <p v-if="title && !preview" class="copyright">© {{ site?.name }} · 除另有标注外，转载请注明作者及原文链接。</p>
    <dialog ref="viewer" :aria-label="caption" @click.self="viewer?.close()">
      <div><strong>{{ caption }}</strong><button autofocus @click="viewer?.close()">{{ labels.close }}</button></div>
      <pre tabindex="0"><code>{{ content }}</code></pre>
    </dialog>
  </div>
</template>
<style>
.studio-markdown .copyright {margin:2em 0 0;padding-top:1em;border-top:1px solid var(--edge);font-size:14px;color:var(--muted)}
.studio-markdown .md-reader[data-md-theme=light] {
  --md-code-head-bg:#e8ede9;--md-code-bg:#f5f8f5;--md-code-border:#d8e0db;
  --md-code-text:#243633;--md-code-muted:#50645d;--md-hl-keyword:#814322;
  --md-hl-title:#195a69;--md-hl-comment:#5a6e64;--md-hl-string:#13614e;
}
.studio-markdown .md-reader[data-md-theme=dark] {
  --md-code-head-bg:#26363a;--md-code-bg:#19262c;--md-code-border:#415259;
  --md-code-text:#e4efea;--md-code-muted:#c0d0cb;--md-hl-keyword:#f5be85;
  --md-hl-title:#92dbea;--md-hl-comment:#a6bcb5;--md-hl-string:#a7e5c0;
}
.studio-markdown .md-reader .md-content .md-code-head .md-code-lang {margin-right:auto;min-width:5em;max-width:100%}

.studio-markdown .md-reader .md-code-head {gap:8px;flex-wrap:wrap;font-size:13px}
.studio-markdown .md-reader .md-code-head::before {
  content:'';width:9px;height:9px;border-radius:50%;background:#e58376;
  box-shadow:14px 0 #e6bb62,28px 0 #72b896;margin-right:32px
}
.studio-markdown .md-reader .md-content .md-code:fullscreen {display:flex;flex-direction:column;background:var(--md-code-bg);border-radius:0;margin:0}
.studio-markdown .md-code:fullscreen pre {flex:1;max-height:none;overflow:auto}
@media(max-width:600px){.studio-markdown .md-code-head .md-code-copy-label{display:none}}
.studio-markdown .md-code-head button {padding:4px;min-height:32px;font-size:13px;color:inherit}
.studio-markdown .md-code-head button:hover {text-decoration:underline}
.studio-markdown .md-code[hidden],.studio-markdown pre[hidden] {display:none!important}
.studio-markdown .file-tabs {display:flex;overflow:auto;gap:8px;font:14px/2.5 Consolas,monospace}
.studio-markdown .file-tabs button {white-space:nowrap;padding:0 10px;border-bottom:2px solid transparent}
.studio-markdown .file-tabs [aria-pressed=true] {color:var(--md-accent);border-color:currentColor}
.studio-markdown [data-callout] strong:first-child {display:block;color:var(--md-accent)}
.studio-markdown [data-callout=warning] {border-color:#cd8a39}
.studio-markdown dialog {width:96vw;height:92dvh;border:none;border-radius:12px;padding:0;background:#19242c;color:#e7eeef}
.studio-markdown dialog::backdrop {background:#08121ac9}
.studio-markdown dialog>div {height:54px;display:flex;align-items:center;justify-content:space-between;padding:0 20px;background:#263440}
.studio-markdown dialog strong {overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.studio-markdown dialog button {flex:none;color:white;padding:8px}
.studio-markdown dialog pre {font:16px/1.8 Consolas,monospace;overflow:auto;height:calc(100% - 54px);margin:0;padding:20px;tab-size:2}
@media print {
  .studio-markdown .md-code[hidden],.studio-markdown pre[hidden] {display:block!important}
  .studio-markdown .md-code-head button,.studio-markdown .file-tabs {display:none}
}
</style>
