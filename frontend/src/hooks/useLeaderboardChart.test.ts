import { describe, expect, it } from 'vitest';

import { ADMIN_BOARD_TEXTS } from '@/constants/adminBoardTexts';
import { aBoard, aBoardRow } from '@/test/uiKitBuilders';
import { formatScore } from '@/utils/scoreFormat';

import { useLeaderboardChart } from './useLeaderboardChart';

const T = ADMIN_BOARD_TEXTS.LEADERBOARD;

describe('useLeaderboardChart', () => {
  it('LC-01 draws one bar per participant in place order, with the formatted score and its share of 100', () => {
    const view = useLeaderboardChart(aBoard());

    expect(view.title).toBe(T.CHART_TITLE);
    expect(view.bars.map((bar) => bar.alias)).toEqual(['Zoya', 'Anna', 'Boris']);
    expect(view.bars.map((bar) => bar.position)).toEqual([1, 2, 3]);
    expect(view.bars.map((bar) => bar.percent)).toEqual([80, 60, 40]);
    expect(view.bars[0]?.score).toBe(formatScore(80));
    expect(view.bars[0]?.key).toBe('p-Zoya');
  });

  it('LC-02 keeps every bar inside the scale', () => {
    const view = useLeaderboardChart(aBoard({ overall: [aBoardRow(1, 'High', 130), aBoardRow(2, 'Low', -5)] }));

    expect(view.bars.map((bar) => bar.percent)).toEqual([100, 0]);
  });

  it('LC-03 draws only the first places up to the limit', () => {
    const overall = Array.from({ length: 12 }, (_, i) => aBoardRow(i + 1, `P${String(i + 1)}`, 90 - i));

    expect(useLeaderboardChart(aBoard({ overall })).bars).toHaveLength(10);
    expect(useLeaderboardChart(aBoard({ overall }), 2).bars.map((bar) => bar.alias)).toEqual(['P1', 'P2']);
  });

  it('LC-04 has no congratulations while the board is preliminary', () => {
    expect(useLeaderboardChart(aBoard({ final: false, preliminary: true })).congrats).toBeNull();
  });

  it('LC-05 congratulates the first three places once the board is final', () => {
    const overall = [aBoardRow(4, 'Dan', 10), ...aBoard().overall];
    const view = useLeaderboardChart(aBoard({ final: true, preliminary: false, overall }));

    expect(view.congrats?.title).toBe(T.CONGRATS_TITLE);
    expect(view.congrats?.winners).toEqual([
      { key: 'p-Zoya', place: T.PLACE(1), alias: 'Zoya', robotName: 'Robot Zoya' },
      { key: 'p-Anna', place: T.PLACE(2), alias: 'Anna', robotName: 'Robot Anna' },
      { key: 'p-Boris', place: T.PLACE(3), alias: 'Boris', robotName: 'Robot Boris' },
    ]);
  });

  it('LC-06 a final board without participants has neither bars nor congratulations', () => {
    const view = useLeaderboardChart(aBoard({ final: true, preliminary: false, overall: [] }));

    expect(view.bars).toEqual([]);
    expect(view.congrats).toBeNull();
  });
});
