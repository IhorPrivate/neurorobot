import { renderHook } from '@testing-library/react';
import { createElement, type ReactNode } from 'react';
import { describe, expect, it, vi } from 'vitest';

import { SHELL_TEXTS } from '@/constants/playerTexts';
import { PlayerContext } from '@/context/PlayerContext';
import { aLevelsSnapshot } from '@/test/levelsFixtures';
import { aPlayerSnapshot, aTrainingJob } from '@/test/playerBuilders';
import type { PlayerSnapshot } from '@/types';
import { stageTitle } from '@/utils/playerScreen';

import { learnedLine, noSuccessPercent, useFinalResult } from './useFinalResult';

const summary = (first: number | null, last: number | null) => ({ meanReward: 0.1, successRate: 0.5, firstQuarterSuccessRate: first, lastQuarterSuccessRate: last, meanSteps: 9 });
const rated = (successRate: number | null): PlayerSnapshot =>
  aPlayerSnapshot({ lastTraining: aTrainingJob({ summary: { meanReward: 0.1, successRate, firstQuarterSuccessRate: null, lastQuarterSuccessRate: null, meanSteps: 9 } }) });
const STANDING = { participantCount: 20, overallPosition: 3, qualityPosition: 3, speedPosition: 3 };
const resultOf = (snapshot: PlayerSnapshot) => {
  const value = { snapshot, liveAttempt: null, liveTraining: null, loading: false, error: null, dispatch: vi.fn(), refresh: vi.fn(() => Promise.resolve()) };
  const wrapper = ({ children }: { children: ReactNode }) => createElement(PlayerContext, { value }, children);
  return renderHook(() => useFinalResult(), { wrapper }).result.current;
};
/** A snapshot whose session is finished at `stage`, over the stage rows of a pupil whose last level was `level`. */
const finishedAt = (stage: number, level: number): PlayerSnapshot => {
  const snapshot = aLevelsSnapshot(level);
  return { ...snapshot, stage, session: { ...snapshot.session, status: 'FINISHED', stage } };
};

describe('learnedLine', () => {
  // Red when a lower or equal rate is called an improvement: the line must stay honest.
  it('T100 an improved rate gives the "was X %, now Y %" text; an equal or lower rate and null rates give the flat text; no summary gives null', () => {
    expect(learnedLine(summary(0.2, 0.6))).toBe(SHELL_TEXTS.FINAL.LEARNED_UP(20, 60));
    expect(learnedLine(summary(0.5, 0.5))).toBe(SHELL_TEXTS.FINAL.LEARNED_FLAT);
    expect(learnedLine(summary(0.6, 0.2))).toBe(SHELL_TEXTS.FINAL.LEARNED_FLAT);
    expect(learnedLine(summary(null, 0.6))).toBe(SHELL_TEXTS.FINAL.LEARNED_FLAT);
    expect(learnedLine(summary(0.2, null))).toBe(SHELL_TEXTS.FINAL.LEARNED_FLAT);
    expect(learnedLine(null)).toBeNull();
  });
});

describe('noSuccessPercent', () => {
  // Red when `Math.floor` replaces `Math.round`: 0.375 would read 37 instead of 38.
  it('F01 noSuccessPercent: 0.375 -> 38, 0 -> 0, 1 -> 100; summary rate null, no training, no snapshot -> null', () => {
    expect(noSuccessPercent(rated(0.375))).toBe(38);
    expect(noSuccessPercent(rated(0))).toBe(0);
    expect(noSuccessPercent(rated(1))).toBe(100);
    expect(noSuccessPercent(rated(null))).toBeNull();
    expect(noSuccessPercent(aPlayerSnapshot({ lastTraining: null }))).toBeNull();
    expect(noSuccessPercent(null)).toBeNull();
  });
});

describe('useFinalResult places', () => {
  // Red when the three places are kept for everyone: a pupil without a success would read a place instead of the percent.
  it('F02 finished, no scored stage, standing present, rate 0.37: places is one row PERCENT_LABEL / PERCENT(37)', () => {
    const snapshot = { ...rated(0.37), scores: { stages: [], overallScore: 0, finalStanding: STANDING } };

    expect(resultOf(snapshot).places).toEqual([{ label: SHELL_TEXTS.FINAL.PERCENT_LABEL, text: SHELL_TEXTS.FINAL.PERCENT(37) }]);
  });

  // Red when the `stages.length === 0` test is inverted: a pupil with a success would lose the places.
  it('F03 finished with one successful stage: the three places "N з M" as before', () => {
    const stage = { stageNo: 1 as const, attemptId: 'a1', attemptNo: 1, quality: 80, speed: 60, combined: 70, simulatedTicks: 12 };
    const snapshot = { ...rated(0.37), scores: { stages: [stage], overallScore: 35, finalStanding: STANDING } };

    expect(resultOf(snapshot).places).toEqual([
      { label: SHELL_TEXTS.FINAL.PLACE_OVERALL, text: '3 з 20' },
      { label: SHELL_TEXTS.FINAL.PLACE_QUALITY, text: '3 з 20' },
      { label: SHELL_TEXTS.FINAL.PLACE_SPEED, text: '3 з 20' },
    ]);
  });
});

describe('useFinalResult rows', () => {
  // Red when two rows are built whatever the number of levels run.
  it('C01 FINISHED at stage 4 with a score at level 3 only gives three rows titled stageTitle(1..3), the third with the score; stage 6 gives five rows; stage 2 one row; no snapshot none', () => {
    const score = { stageNo: 3 as const, attemptId: 'a1', attemptNo: 1, quality: 80, speed: 60, combined: 70, simulatedTicks: 12 };
    const three = resultOf({ ...finishedAt(4, 3), scores: { stages: [score], overallScore: 23, finalStanding: null } }).stages;

    expect(three.map((row) => row.title)).toEqual([1, 2, 3].map(stageTitle));
    expect(three.map((row) => row.combined)).toEqual([null, null, 70]);
    expect(resultOf(finishedAt(6, 5)).stages).toHaveLength(5);
    expect(resultOf(finishedAt(2, 1)).stages).toHaveLength(1);
    expect(resultOf(null as unknown as PlayerSnapshot).stages).toEqual([]);
  });

  // Red when the rows follow `session.stage` and not the levels run: FINISHED at stage 3 would give three rows for two levels.
  it.each([[2, 1], [3, 2], [6, 5]])('K02 FINISHED at stage %i has %i rows, as many as the stage rows that are not LOCKED', (stage, levels) => {
    const snapshot = finishedAt(stage, levels);

    expect(resultOf(snapshot).stages).toHaveLength(levels);
    expect(snapshot.stages.filter((row) => row.status !== 'LOCKED')).toHaveLength(levels);
  });
});
