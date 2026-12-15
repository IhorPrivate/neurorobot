import { screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { SHELL_TEXTS } from '@/constants/playerTexts';
import { getPlayerSnapshot } from '@/services/participantService';
import { fakeClients, resetFakeRealtime } from '@/test/fakes/fakeRealtime';
import { aProblem, renderPlayerApp } from '@/test/playerBuilders';

vi.mock('@/services/participantService');
vi.mock('@/services/attemptService');
vi.mock('@/services/modelService');
vi.mock('@/services/trainingService');
vi.mock('@/services/walletService');
vi.mock('@/services/realtimeClient', async (importOriginal) => {
  const original = await importOriginal<Record<string, unknown>>();
  const fakes = await import('@/test/fakes/fakeRealtime');
  return { ...original, createRealtimeClient: fakes.createFakeRealtimeClient };
});

beforeEach(() => {
  resetFakeRealtime();
  // A pupil without a cookie unless a row says otherwise.
  vi.mocked(getPlayerSnapshot).mockReset().mockRejectedValue(aProblem(401, 'UNAUTHENTICATED'));
});

describe('PlayerRoutes', () => {
  // Red when every route is wrapped in `PlayerProvider` (a socket opens), or when the recovery page reads the snapshot twice or not at all (FF-1).
  it('T38 /player/join reads the snapshot once and opens no socket; /player/recover reads it once and opens no socket', async () => {
    const join = renderPlayerApp('/player/join');
    expect(await screen.findByRole('heading', { level: 1, name: SHELL_TEXTS.JOIN.HEADING })).toBeVisible();
    await new Promise((resolve) => setTimeout(resolve, 50));
    expect(getPlayerSnapshot).toHaveBeenCalledTimes(1);
    expect(fakeClients).toHaveLength(0);
    join.unmount();
    vi.mocked(getPlayerSnapshot).mockClear();

    renderPlayerApp('/player/recover');
    expect(await screen.findByRole('heading', { level: 1, name: SHELL_TEXTS.RECOVER.HEADING })).toBeVisible();

    await new Promise((resolve) => setTimeout(resolve, 50));
    expect(getPlayerSnapshot).toHaveBeenCalledTimes(1);
    expect(fakeClients).toHaveLength(0);
  });

  // Red when the `Navigate` of the session gate is removed: a pupil without a cookie would stay on a page of errors.
  it('T39 /player/play with a 401 snapshot lands on /player/join', async () => {
    renderPlayerApp('/player/play');

    expect(await screen.findByRole('heading', { level: 1, name: SHELL_TEXTS.JOIN.HEADING })).toBeVisible();
    await waitFor(() => {
      expect(screen.getByLabelText(SHELL_TEXTS.JOIN.CODE)).toBeVisible();
    });
    // the gate reads it once and the join page it lands on reads it again (R1-12)
    expect(getPlayerSnapshot).toHaveBeenCalledTimes(2);
  });

  it.each(['/player', '/player/unknown'])('T108 shows the not-found page for %s', async (path) => {
    renderPlayerApp(path);

    expect(await screen.findByRole('heading', { name: 'Сторінку не знайдено' })).toBeVisible();
  });
});
