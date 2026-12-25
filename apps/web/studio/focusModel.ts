export type FocusSpan = { start: number; end: number };
export type FocusSession = {
  id: string; title: string; minutes: number; kind: 'study' | 'break';
  startedAt: number; runningSince: number | null; spans: FocusSpan[];
};
export type FocusRecord = Omit<FocusSession, 'runningSince' | 'kind'> & { endedAt: number; completed: boolean };
export type FocusState = { current: FocusSession | null; records: FocusRecord[]; notice: 'study' | 'break' | null };
export const emptyFocusState = (): FocusState => ({ current: null, records: [], notice: null });
export function elapsed(session: FocusSession, now: number) {
  return Math.min(session.minutes * 60000, session.spans.reduce((sum, s) => sum + s.end - s.start, 0) +
    (session.runningSince === null ? 0 : Math.max(0, now - session.runningSince)));
}
function closeSpan(session: FocusSession, now: number) {
  if (session.runningSince === null) return;
  const used = session.spans.reduce((sum, s) => sum + s.end - s.start, 0);
  const end = Math.min(now, session.runningSince + session.minutes * 60000 - used);
  if (end > session.runningSince) session.spans.push({ start: session.runningSince, end });
  session.runningSince = null;
}
export function finishFocus(state: FocusState, now: number, completed = false) {
  const session = state.current;
  if (!session) return;
  closeSpan(session, now);
  if (session.kind === 'study' && elapsed(session, now) > 0) {
    state.records.push({ id: session.id, title: session.title, minutes: session.minutes,
      startedAt: session.startedAt, endedAt: session.spans.at(-1)!.end,
      spans: session.spans, completed });
  }
  state.notice = completed ? session.kind : null;
  state.current = null;
}
export function settleFocus(state: FocusState, now: number) {
  if (state.current && elapsed(state.current, now) >= state.current.minutes * 60000) finishFocus(state, now, true);
}
export function startFocus(state: FocusState, title: string, minutes: number, kind: 'study' | 'break', now: number, id: string) {
  if (state.current) throw new Error('active');
  if (!Number.isInteger(minutes) || minutes < 1 || minutes > 180 || !title.trim() || title.trim().length > 200) throw new Error('invalid');
  state.current = { id, title: title.trim(), minutes, kind, startedAt: now, runningSince: now, spans: [] };
  state.notice = null;
}
export function pauseFocus(state: FocusState, now: number) {
  if (state.current) closeSpan(state.current, now);
}
export function resumeFocus(state: FocusState, now: number) {
  if (state.current?.runningSince === null) state.current.runningSince = now;
}
export function adjustFocus(state: FocusState, deltaMinutes: number, now: number) {
  const session = state.current;
  if (!session) return;
  if (!Number.isInteger(deltaMinutes) || !deltaMinutes || Math.abs(deltaMinutes) > 180) throw new Error('invalid');
  const used = elapsed(session, now);
  const target = Math.min(180, session.minutes + deltaMinutes);
  // A shorter target may complete the timer, but must preserve time already studied.
  session.minutes = Math.max(used / 60000, target);
  if (target * 60000 <= used) finishFocus(state, now, true);
}
export function studyDistribution(records: FocusRecord[], day: string) {
  const totals = new Map<string, number>();
  for (const record of records) {
    const duration = timeOnDay(record.spans, day);
    if (duration > 0) totals.set(record.title, (totals.get(record.title) ?? 0) + duration);
  }
  return [...totals].map(([title, duration]) => ({ title, duration }))
    .sort((a, b) => b.duration - a.duration || a.title.localeCompare(b.title));
}
export function localDay(time: number) {
  const d = new Date(time);
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}
/** Intersect each active interval with a local calendar day, excluding pauses. */
export function timeOnDay(spans: FocusSpan[], day: string) {
  const start = new Date(day + 'T00:00:00');
  const end = new Date(start);
  end.setDate(end.getDate() + 1);
  return spans.reduce((sum, s) => sum + Math.max(0, Math.min(s.end, +end) - Math.max(s.start, +start)), 0);
}
