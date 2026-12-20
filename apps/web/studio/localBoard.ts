import { ref } from 'vue';
import { isSafeHttpsUrl } from '../src/api/profile';
import { directoryText as copy } from './directoryContent';

export type Site = {name:string; url:string; intro:string; category:string; approved:boolean};
type Comment = {name:string; text:string; created:number};
export type Thread = Comment & {replies:Comment[]};
const key='studio.community.v1';
const validComment=(entry:Comment)=>entry && typeof entry.name==='string' && typeof entry.text==='string' && Number.isSafeInteger(entry.created);
export function useLocalBoard(mode:string) {
  const persistent = mode === 'demo';
  const applications = ref<Site[]>([]);
  const messages = ref<Thread[]>([]);
  const notice = ref('');
  if (persistent) {
    try {
      const raw = localStorage.getItem(key);
      if(raw) {
        const saved=JSON.parse(raw);
        if (!Array.isArray(saved.applications) || !saved.applications.every((site:Site)=>
          site && typeof site.name==='string' && isSafeHttpsUrl(site.url) && typeof site.intro==='string'
          && typeof site.category==='string' && typeof site.approved==='boolean') ||
          !Array.isArray(saved.messages) || !saved.messages.every((item:Thread)=>
            validComment(item) && Array.isArray(item.replies) && item.replies.every(validComment))) throw Error();
        applications.value=saved.applications;
        messages.value=saved.messages;
      }
    } catch { notice.value=copy.storageError; }
  }
  function save(){
    if(!persistent || notice.value===copy.storageError)return;
    try{
      localStorage.setItem(key,JSON.stringify({applications:applications.value,messages:messages.value}));
      notice.value=copy.saved;
    }catch{notice.value=copy.storageError}
  }
  return {applications,messages,notice,save};
}
