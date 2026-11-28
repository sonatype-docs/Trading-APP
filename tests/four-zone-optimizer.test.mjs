import test from 'node:test';
import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import {
  CURRENT_PRESET,
  PERIODS,
  geometrySpace,
  presetKey,
  robustScore,
  tradeMetrics,
} from '../dist/four-zone-engine.mjs';

test('approved optimizer geometry covers 270 valid combinations per zone', () => {
  for (let zoneIndex = 0; zoneIndex < 4; zoneIndex += 1) {
    const rows = geometrySpace(zoneIndex);
    assert.equal(rows.length, 270);
    assert.equal(new Set(rows.map(row => `${row.entry}|${row.stop}|${row.target}`)).size, 270);
    for (const row of rows) {
      assert.ok(row.dir * (row.entry - row.stop) > 0, 'stop must remain behind entry');
      assert.ok(row.dir * (row.target - row.entry) > 0, 'target must remain beyond entry');
      assert.ok(Math.abs(row.entry - row.stop) >= .3 - 1e-9);
      assert.ok(Math.abs(row.entry - row.stop) <= .8 + 1e-9);
    }
  }
});

test('trade metrics reconcile P&L, drawdown, win rate and streaks', () => {
  const trades = [100, -40, -60, 50].map((pnl, index) => ({pnl, year: index < 3 ? 0 : 1}));
  const metrics = tradeMetrics(trades, 2);
  assert.equal(metrics.trades, 4);
  assert.equal(metrics.wins, 2);
  assert.equal(metrics.winRate, 50);
  assert.equal(metrics.pnl, 50);
  assert.equal(metrics.dd, 100);
  assert.equal(metrics.gain, 150);
  assert.equal(metrics.loss, 100);
  assert.equal(metrics.profitFactor, 1.5);
  assert.equal(metrics.maxLossStreak, 2);
  assert.equal(metrics.profitableYears, 1);
  assert.equal(metrics.years, 2);
});

test('robust score rewards profitable consistent train and validation periods', () => {
  const strong = {trades: 500, pnl: 40000, dd: 10000, profitFactor: 1.5, r2: .8, profitableYears: 3, years: 3};
  const validation = {...strong, trades: 180, pnl: 12000, dd: 5000, profitableYears: 1, years: 1};
  const weak = {...strong, pnl: -10000, profitFactor: .8, r2: -.5, profitableYears: 0};
  assert.ok(robustScore(strong, validation) > robustScore(weak, validation));
  assert.ok(robustScore(strong, validation) > robustScore(strong, weak));
});

test('preset identity includes every global and zone parameter', () => {
  const first = presetKey(CURRENT_PRESET);
  const changed = structuredClone(CURRENT_PRESET);
  changed.zones[3].target = -.2;
  assert.notEqual(presetKey(changed), first);
  assert.deepEqual(PERIODS.map(period => period.name), ['Training', 'Validation', 'Holdout']);
});

test('active strategy and optimizer keep risk fixed at 100 without equity compounding', async () => {
  assert.equal(CURRENT_PRESET.riskAmount, 100);
  assert.equal('riskPct' in CURRENT_PRESET, false);

  const pine = await readFile(new URL('../strategies/Tokyo-London-Four-Zone.pine', import.meta.url), 'utf8');
  const quantityFunction = pine.match(/f_qty\(float entry, float stop\) =>([\s\S]*?)\n\n/)?.[1] ?? '';
  assert.match(pine, /riskAmount\s*=\s*input\.float\(100,/);
  assert.match(quantityFunction, /strategy\.convert_to_symbol\(riskAmount\)/);
  assert.doesNotMatch(quantityFunction, /strategy\.equity/);
});
