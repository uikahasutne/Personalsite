import assert from 'node:assert/strict';
import test from 'node:test';
import { elapsed, emptyFocusState, finishFocus, localDay, pauseFocus, resumeFocus, settleFocus, startFocus, timeOnDay } from '../apps/web/studio/focusModel.ts';

test('paused time is excluded and a resumed session completes once at its actual deadline', () => {
  const state = emptyFocusState();
  startFocus(state, '线程池', 1, 'study', 1000, 'one');
  pauseFocus(state, 21000);
  assert.equal(elapsed(state.current, 99000), 20000);
  resumeFocus(state, 101000);
  const persisted = JSON.parse(JSON.stringify(state));
  settleFocus(persisted, 300000);
  assert.equal(persisted.current, null);
  assert.equal(persisted.records.length, 1);
  assert.equal(persisted.records[0].endedAt, 141000);
  assert.equal(persisted.records[0].completed, true);
  assert.equal(persisted.notice, 'study');
  settleFocus(persisted, 400000);
  finishFocus(persisted, 400000);
  assert.equal(persisted.records.length, 1);
});
test('manual finish preserves actual active intervals while breaks never add study time', () => {
  const state = emptyFocusState();
  startFocus(state, '阅读', 25, 'study', 1000, 'one');
  pauseFocus(state, 6000);
  finishFocus(state, 9000);
  assert.equal(state.records[0].endedAt, 6000);
  assert.equal(state.records[0].completed, false);
  startFocus(state, '休息', 5, 'break', 10000, 'two');
  settleFocus(state, 400000);
  assert.equal(state.records.length, 1);
  assert.equal(state.notice, 'break');
});
test('invalid input and duplicate starts preserve the existing timer', () => {
  for (const minutes of [0, -1, 1.5, 181, NaN]) {
    assert.throws(() => startFocus(emptyFocusState(), '学习', minutes, 'study', 0, 'id'));
  }
  assert.throws(() => startFocus(emptyFocusState(), '   ', 25, 'study', 0, 'id'));
  assert.throws(() => startFocus(emptyFocusState(), 'a'.repeat(201), 25, 'study', 0, 'id'));
  const state = emptyFocusState();
  startFocus(state, '原任务', 25, 'study', 100, 'one');
  assert.throws(() => startFocus(state, '覆盖', 25, 'study', 100, 'two'));
  assert.equal(state.current.id, 'one');
});
test('daily totals split midnight correctly without counting the paused gap', () => {
  const midnight = +new Date(2026, 11, 26);
  const spans = [{ start: midnight - 60000, end: midnight + 120000 }, { start: midnight + 180000, end: midnight + 240000 }];
  assert.equal(timeOnDay(spans, localDay(midnight - 1)), 60000);
  assert.equal(timeOnDay(spans, localDay(midnight)), 180000);
});
test('zero length sessions do not create empty records and backwards clocks do not add time', () => {
  const state = emptyFocusState();
  startFocus(state, '学习', 1, 'study', 1000, 'id');
  assert.equal(elapsed(state.current, 900), 0);
  finishFocus(state, 1000);
  assert.deepEqual(state.records, []);
});

test('time adjustments preserve active time, pause state and extended completion across reload', async () => {
  const { adjustFocus } = await import('../apps/web/studio/focusModel.ts');
  const state = emptyFocusState();
  startFocus(state, 'Java', 25, 'study', 0, 'adjust');
  adjustFocus(state, 5, 60000);
  assert.equal(state.current.minutes, 30);
  assert.equal(elapsed(state.current, 60000), 60000);
  pauseFocus(state, 120000);
  adjustFocus(state, -5, 180000);
  assert.equal(state.current.minutes, 25);
  assert.equal(state.current.runningSince, null);
  assert.equal(elapsed(state.current, 180000), 120000);
  resumeFocus(state, 180000);
  const restored = JSON.parse(JSON.stringify(state));
  settleFocus(restored, 180000 + 23 * 60000);
  assert.equal(restored.records.length, 1);
  assert.equal(restored.records[0].spans.reduce((sum, s) => sum + s.end - s.start, 0), 25 * 60000);
});
test('reducing beyond remaining time completes once while preserving all actual study time', async () => {
  const { adjustFocus } = await import('../apps/web/studio/focusModel.ts');
  const state = emptyFocusState();
  startFocus(state, 'Java', 25, 'study', 1000, 'adjust');
  adjustFocus(state, -30, 12500);
  assert.equal(state.current, null);
  assert.equal(state.records[0].spans[0].end, 12500);
  assert.equal(state.records[0].completed, true);
  assert.equal(state.notice, 'study');
  settleFocus(state, 999999);
  assert.equal(state.records.length, 1);
});
test('adjustments enforce limits and do not count break time as study', async () => {
  const { adjustFocus } = await import('../apps/web/studio/focusModel.ts');
  const state = emptyFocusState();
  startFocus(state, '休息', 5, 'break', 0, 'break');
  for (const delta of [0, 0.5, NaN, 181, -181]) assert.throws(() => adjustFocus(state, delta, 1000));
  adjustFocus(state, 180, 1000);
  assert.equal(state.current.minutes, 180);
  adjustFocus(state, -180, 2000);
  assert.equal(state.current, null);
  assert.equal(state.records.length, 0);
  assert.equal(state.notice, 'break');
});
test('chart combines identical subjects, sorts totals and splits local midnight', async () => {
  const { studyDistribution } = await import('../apps/web/studio/focusModel.ts');
  const midnight = +new Date(2026, 11, 26);
  const records = [
    { title: 'Java', spans: [{ start: midnight - 60000, end: midnight + 120000 }] },
    { title: 'Java', spans: [{ start: midnight + 180000, end: midnight + 240000 }] },
    { title: '网络', spans: [{ start: midnight, end: midnight + 60000 }] },
    { title: '昨日', spans: [{ start: midnight - 120000, end: midnight - 60000 }] },
  ];
  assert.deepEqual(studyDistribution(records, localDay(midnight)), [{ title: 'Java', duration: 180000 }, { title: '网络', duration: 60000 }]);
  assert.deepEqual(studyDistribution(records, '2026-12-27'), []);
});
