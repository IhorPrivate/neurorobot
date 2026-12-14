import { screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { SHELL_TEXTS } from '@/constants/playerTexts';
import { getPlayerSnapshot } from '@/services/participantService';
import { resetFakeRealtime } from '@/test/fakes/fakeRealtime';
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
});

describe('PlayerRoutes', () => {
  // Red when every route is wrapped in `PlayerProvider`: join and recovery would fetch a snapshot and get a 401.
  it('T38 /player/join and /player/recover render without a snapshot request', async () => {
    const join = renderPlayerApp('/player/join');
    expect(await screen.findByRole('heading', { level: 1, name: SHELL_TEXTS.JOIN.HEADING })).toBeVisible();
    join.unmount();

    renderPlayerApp('/player/recover');
    expect(await screen.findByRole('heading', { level: 1, name: SHELL_TEXTS.RECOVER.HEADING })).toBeVisible();

    await new Promise((resolve) => setTimeout(resolve, 50));
    expect(getPlayerSnapshot).not.toHaveBeenCalled();
  });

  // Red when the `Navigate` of the session gate is removed: a pupil without a cookie would stay on a page of errors.
  it('T39 /player/play with a 401 snapshot lands on /player/join', async () => {
    vi.mocked(getPlayerSnapshot).mockRejectedValue(aProblem(401, 'UNAUTHENTICATED'));

    renderPlayerApp('/player/play');

    expect(await screen.findByRole('heading', { level: 1, name: SHELL_TEXTS.JOIN.HEADING })).toBeVisible();
    await waitFor(() => {
      expect(screen.getByLabelText(SHELL_TEXTS.JOIN.CODE)).toBeVisible();
    });
    expect(getPlayerSnapshot).toHaveBeenCalledTimes(1);
  });

  it.each(['/player', '/player/unknown'])('T108 shows the not-found page for %s', async (path) => {
    renderPlayerApp(path);

    expect(await screen.findByRole('heading', { name: 'Page not found' })).toBeVisible();
  });
});
