import { cleanup, render, screen, within } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { ADMIN_BOARD_TEXTS } from '@/constants/adminBoardTexts';
import { aDashboard, aLevelsWorld, anAnalytics, aRow, aSessionOf } from '@/test/adminBuilders';
import { resetFakeRealtime } from '@/test/fakes/fakeRealtime';
import { adminWrapper, anAdminContext, openAdmin } from '@/test/renderAdmin';
import type { AdminDashboard, SessionStatus } from '@/types';
import type { components } from '@/types/api';
import { aWorld } from '@/test/uiKitBuilders';
import { AnalyticsPanel } from './AnalyticsPanel';

vi.mock('@/services/realtimeClient', async (importOriginal) => {
  const original = await importOriginal<Record<string, unknown>>();
  const fakes = await import('@/test/fakes/fakeRealtime');
  return { ...original, createRealtimeClient: fakes.createFakeRealtimeClient };
});
vi.mock('@/services/authService', async (importOriginal) => ({ ...(await importOriginal<Record<string, unknown>>()), getAdminMe: vi.fn(), adminLogin: vi.fn(), adminLogout: vi.fn() }));
vi.mock('@/services/sessionService', () => ({ listAdminSessions: vi.fn(), getAdminDashboard: vi.fn() }));
vi.mock('@/services/worldService', () => ({ listWorlds: vi.fn() }));

const T = ADMIN_BOARD_TEXTS.ANALYTICS;

beforeEach(() => {
  resetFakeRealtime();
});

const valueOf = (panel: HTMLElement, label: string): string | null => within(panel).getByText(label).nextElementSibling?.textContent ?? null;

describe('AnalyticsPanel', () => {
  // Red when zero totals are hidden instead of being shown with the waiting text.
  it('T55 shows the counts, the three mistake kinds and the strategies', async () => {
    const analytics = anAnalytics({ attemptsTotal: 12, attemptsSuccessful: 5, collisionsTotal: 4, dangerousDecisionsTotal: 3, otherMistakesTotal: 2, trainingJobsCompleted: 6, strategyCounts: { EXPLORER: 1, CAUTIOUS: 2, REWARD_SEEKER: 3 } });
    await openAdmin(aDashboard({ session: aSessionOf(5), participants: [aRow('Anna'), aRow('Boris', { participant: { ...aRow('Boris').participant, online: false } })], analytics }));

    const panel = await screen.findByRole('region', { name: T.TITLE });
    expect(valueOf(panel, T.PARTICIPANTS)).toBe('2');
    expect(valueOf(panel, T.ONLINE)).toBe('1');
    expect(valueOf(panel, T.ATTEMPTS_TOTAL)).toBe('12');
    expect(valueOf(panel, T.COLLISIONS)).toBe('4');
    expect(valueOf(panel, T.DANGEROUS)).toBe('3');
    expect(valueOf(panel, T.OTHER_MISTAKES)).toBe('2');
    expect(valueOf(panel, ADMIN_BOARD_TEXTS.STRATEGY.CAUTIOUS)).toBe('2');
    expect(valueOf(panel, ADMIN_BOARD_TEXTS.STRATEGY.REWARD_SEEKER)).toBe('3');
    expect(within(panel).queryByText(T.EMPTY)).not.toBeInTheDocument();
  });

  it('T55b zero totals still show every figure, with the waiting text', async () => {
    await openAdmin(aDashboard({ session: aSessionOf(5) }));
    const panel = await screen.findByRole('region', { name: T.TITLE });

    expect(within(panel).getByText(T.EMPTY)).toBeInTheDocument();
    expect(valueOf(panel, T.ATTEMPTS_TOTAL)).toBe('0');
    expect(valueOf(panel, ADMIN_BOARD_TEXTS.STRATEGY.EXPLORER)).toBe('0');
  });
});

describe('AnalyticsPanel before load', () => {
  // Red when the panel is drawn with zero counts for a null dashboard.
  it('T55c draws nothing while the context has no dashboard', () => {
    const Wrapper = adminWrapper({ context: anAdminContext({ dashboard: null }) });
    const { container } = render(
      <Wrapper>
        <AnalyticsPanel />
      </Wrapper>,
    );
    expect(container).toBeEmptyDOMElement();
  });
});

/** One pupil per count: the first `n` of the four have a score of each level. */
const scored = () =>
  [3, 2, 2, 1].map((levels, i) =>
    aRow(`P${String(i)}`, {
      stageScores: Array.from({ length: levels }, (_v, n) => ({ stageNo: n + 1, attemptId: 'a', attemptNo: 1, quality: 1, speed: 1, combined: 1, simulatedTicks: 1 })),
    }),
  );

/** The panel of one dashboard, drawn alone. */
function panelOf(dashboard: AdminDashboard): HTMLElement {
  cleanup();
  const Wrapper = adminWrapper({ context: anAdminContext({ dashboard }) });
  render(
    <Wrapper>
      <AnalyticsPanel />
    </Wrapper>,
  );
  return screen.getByRole('region', { name: T.TITLE });
}

/** The «passed stage n» figures of a panel, from stage 1 to 5; null when the row is absent. */
const successes = (panel: HTMLElement): Array<string | null> =>
  [1, 2, 3, 4, 5].map((n) => (within(panel).queryByText(T.STAGE_SUCCESS(n)) === null ? null : valueOf(panel, T.STAGE_SUCCESS(n))));

const levelsDashboard = (status: SessionStatus, stage: number) =>
  aDashboard({ session: aSessionOf(5, { status, stage }), world: aLevelsWorld(), participants: scored(), analytics: anAnalytics({ stageSuccessCounts: [0, 0, 0, 0, 0] }) });

describe('AnalyticsPanel per stage', () => {
  // Red when only two rows are kept (`slice(0, 2)`), or a level that was not run is shown.
  it('C05 one «passed stage» row per level that was run, none in the lobby', () => {
    expect(successes(panelOf(levelsDashboard('ACTIVE', 3)))).toEqual(['4', '3', '1', null, null]);
    expect(successes(panelOf(levelsDashboard('FINISHED', 6)))).toEqual(['4', '3', '1', '0', '0']);
    expect(successes(panelOf(levelsDashboard('LOBBY', 0)))).toEqual([null, null, null, null, null]);
    const twoLevels = aDashboard({ session: aSessionOf(5, { stage: 2 }), world: aWorld(), participants: scored() });
    expect(successes(panelOf(twoLevels))).toEqual(['4', '3', null, null, null]);
  });

  // Red when the rows are built from the old `stage1SuccessCount` and `stage2SuccessCount`.
  it('K02 the rows come from the scores of the participants per level; the old counters are not read', () => {
    const dashboard: components['schemas']['AdminDashboard'] = {
      ...levelsDashboard('FINISHED', 6),
      analytics: anAnalytics({ stageSuccessCounts: [7, 7, 7, 7, 7], stage1SuccessCount: 9 }),
    };

    const panel = panelOf(dashboard);
    expect(successes(panel)).toEqual(['4', '3', '1', '0', '0']);
    expect(within(panel).queryByText('9')).not.toBeInTheDocument();
  });
});
