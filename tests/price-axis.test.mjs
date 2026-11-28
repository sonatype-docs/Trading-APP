import {test} from 'node:test';
import assert from 'node:assert/strict';
import {priceTicks} from '../dist/price-axis.mjs';

test('price axis keeps round tick values through a vertical pan', () => {
  const original = priceTicks(51820, 86300, 930);
  const panned = priceTicks(52320, 86800, 930);
  assert.deepEqual(original, Array.from({length:18}, (_, index) => 52000 + index * 2000));
  assert.deepEqual(panned, original.slice(1));
});

test('price ticks remain distinct at cent resolution and across log decades', () => {
  const cents = priceTicks(59060, 59060.12, 680);
  assert.equal(cents.length, 13);
  assert.equal(cents.at(-1), 59060.12);
  const logarithmic = priceTicks(0.01, 90000, 700, true);
  assert.ok(logarithmic.includes(1) && logarithmic.includes(10000));
  assert.ok(logarithmic.every((value, index) => index === 0 || value / logarithmic[index - 1] > 2));
});
