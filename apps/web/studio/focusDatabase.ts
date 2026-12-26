import { emptyFocusState, settleFocus, type FocusState } from './focusModel';
let database: Promise<IDBDatabase> | undefined;
function open() {
  return database ??= new Promise<IDBDatabase>((resolve, reject) => {
    let blocked = false;
    const request = indexedDB.open('blog-study', 1);
    request.onupgradeneeded = () => request.result.createObjectStore('focus');
    request.onsuccess = () => {
      if (blocked) { request.result.close(); return; }
      request.result.onclose = () => { database = undefined; };
      request.result.onversionchange = () => { request.result.close(); database = undefined; };
      resolve(request.result);
    };
    request.onerror = () => { database = undefined; reject(request.error); };
    request.onblocked = () => { blocked = true; reject(new Error('blocked')); };
  }).catch(error => { database = undefined; throw error; });
}
/** One read/write transaction serializes commands across tabs and commits records with the timer. */
export async function updateFocus(change?: (state: FocusState, now: number) => void): Promise<FocusState> {
  const db = await open();
  return new Promise((resolve, reject) => {
    const transaction = db.transaction('focus', 'readwrite');
    const store = transaction.objectStore('focus');
    const request = store.get('state');
    let state: FocusState;
    let failure: unknown;
    request.onsuccess = () => {
      try {
        state = request.result ?? emptyFocusState();
        const before = JSON.stringify(state);
        const now = Date.now();
        settleFocus(state, now);
        change?.(state, now);
        if (JSON.stringify(state) !== before) store.put(state, 'state');
      } catch (error) { failure = error; transaction.abort(); }
    };
    transaction.oncomplete = () => resolve(state);
    transaction.onabort = () => reject(failure ?? transaction.error ?? new Error('storage'));
    // Wait for abort so the browser can report the final error, including quota failures.
  });
}
