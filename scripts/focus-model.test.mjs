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
