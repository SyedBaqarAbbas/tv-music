const { test } = require('node:test');
const assert = require('node:assert/strict');
const { parseLrc } = require('../app/src/main/assets/tv.js');

test('sorts repeated tags and gives each line its real duration', () => {
  const lines = parseLrc('[00:03.20]Later\n[00:01.5][00:04.25]Repeated', 8);
  assert.deepEqual(lines.map(l => [l.startTimeMs, l.durationMs, l.words]), [
    [1500, 1700, 'Repeated'], [3200, 1050, 'Later'], [4250, 3750, 'Repeated']
  ]);
});
test('respects LRC offset, blank instrumental markers and untimed metadata', () => {
  const lines = parseLrc('[ar:Original demo]\n[offset:-500]\n[00:00.20]\n[00:01.000]A line', 4);
  assert.equal(lines.length, 2);
  assert.equal(lines[0].startTimeMs, 0);
  assert.equal(lines[0].isInstrumental, true);
  assert.equal(lines[1].startTimeMs, 500);
});
test('handles shared timestamps, malformed input and missing duration', () => {
  const lines = parseLrc('[00:02]A\n[00:02]B\n[00:99]invalid\n[00:05]C');
  assert.deepEqual(lines.map(l => l.durationMs), [3000, 3000, 5000]);
  assert.deepEqual(parseLrc('plain text without timing'), []);
});
test('bounds lyric DOM size even when a file repeats thousands of timestamps', () => {
  const lines = parseLrc('[00:01]'.repeat(4000) + 'x'.repeat(5000), 20);
  assert.equal(lines.length, 1000);
  assert.equal(lines[0].words.length, 1000);
});
test('paces visible words without changing the original line or seek time', () => {
  const [line, rest] = parseLrc("[00:01]Don't   go, starlight!\n[00:03.10]", 10);
  assert.equal(line.parts.map(p => p.words).join(''), line.words);
  assert.deepEqual(line.parts.map(p => p.words.trim()), ["Don't", "go,", "starlight!"]);
  assert.ok(line.parts[1].durationMs < line.parts[2].durationMs);
  let time = line.startTimeMs;
  for (const part of line.parts) {
    assert.equal(part.startTimeMs, time);
    time += part.durationMs;
  }
  assert.equal(time, 3100);
  assert.equal(rest.parts, undefined);
});
test('leaves long breaks still and keeps repeated line clocks independent', () => {
  const [first, last] = parseLrc('[00:00][00:20]One two', 21);
  assert.equal(first.durationMs, 20000);
  assert.equal(first.parts[1].startTimeMs + first.parts[1].durationMs, 1700);
  assert.equal(last.parts[0].startTimeMs, 20000);
  assert.equal(last.parts[1].startTimeMs + last.parts[1].durationMs, 21000);
});
test('segments lyrics without spaces and preserves reading order', () => {
  const [line] = parseLrc('[00:00]長い夜に光が差し込む', 5);
  assert.ok(line.parts.length > 1);
  assert.equal(line.parts.map(p => p.words).join(''), line.words);
});
