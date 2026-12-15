import { render, screen, within } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { ADMIN_BOARD_TEXTS } from '@/constants/adminBoardTexts';
import { aDashboard, anAnalytics, aRow, aSessionOf } from '@/test/adminBuilders';
import { resetFakeRealtime } from '@/test/fakes/fakeRealtime';
import { adminWrapper, anAdminContext, openAdmin } from '@/test/renderAdmin';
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
