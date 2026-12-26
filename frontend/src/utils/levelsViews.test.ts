import { renderHook } from '@testing-library/react';
import { describe, expect, it } from 'vitest';

import { ADMIN_BOARD_TEXTS } from '@/constants/adminBoardTexts';
import { SCREEN_TEXTS } from '@/constants/screenTexts';
import { useAdminAnalytics } from '@/hooks/useAdminAnalytics';
import { aDashboard, aLevelsWorld, anAnalytics, aSessionOf } from '@/test/adminBuilders';
import { adminWrapper, anAdminContext } from '@/test/renderAdmin';
import type { SessionStatus } from '@/types';

import { stageLabel } from './screenView';

/** The table of `L` of feature 25: status, stage, levels run. */
const LEVELS_RUN: ReadonlyArray<readonly [SessionStatus, number, number]> = [
  ['LOBBY', 0, 0],
  ['ACTIVE', 1, 1],
  ['ACTIVE', 5, 5],
  ['FINISHED', 2, 1],
  ['FINISHED', 3, 2],
  ['FINISHED', 6, 5],
  ['CANCELLED', 0, 0],
  ['CANCELLED', 3, 3],
];

const successLabels = [1, 2, 3, 4, 5].map((n) => ADMIN_BOARD_TEXTS.ANALYTICS.STAGE_SUCCESS(n));

describe('admin and projector read one snapshot the same way', () => {
  // Red when the teacher's page counts a different number of levels than `levelsRun` (`levelsRun(status, stage) + 1`).
  it.each(LEVELS_RUN)('K01 %s at stage %i: %i analytics rows and, when finished, the same number on the projector', (status, stage, run) => {
    const dashboard = aDashboard({ session: aSessionOf(5, { status, stage }), world: aLevelsWorld(), analytics: anAnalytics({ stageSuccessCounts: [0, 0, 0, 0, 0] }) });
    const { result } = renderHook(useAdminAnalytics, { wrapper: adminWrapper({ context: anAdminContext({ dashboard }) }) });

    expect(result.current.items.filter((item) => successLabels.includes(item.label))).toHaveLength(run);
    if (status === 'FINISHED') expect(stageLabel(status, stage)).toBe(SCREEN_TEXTS.FINAL(run));
  });
});
