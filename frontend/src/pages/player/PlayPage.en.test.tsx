import { act, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { listAttempts } from '@/services/attemptService';
import { listModelVersions } from '@/services/modelService';
import { getPlayerSnapshot } from '@/services/participantService';
import { getShopCatalogue, getWalletHistory } from '@/services/walletService';
import { lastFakeClient, resetFakeRealtime } from '@/test/fakes/fakeRealtime';
import { aPlayerSnapshot, renderPlayerApp } from '@/test/playerBuilders';
import { aSession, anEvent } from '@/test/uiKitBuilders';
import type { PlayerSnapshot } from '@/types';

vi.mock(import('@/utils/language'), async (orig) => ({ ...(await orig()), LANGUAGE: 'en' as const, DECIMAL_SEPARATOR: '.' }));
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

/** The pupil of the snapshot with English data, so that the page holds no Ukrainian builder text. */
function lobbySnapshot(): PlayerSnapshot {
  const base = aPlayerSnapshot();
  return { ...base, stage: 0, session: { ...aSession(5), status: 'LOBBY', stage: 0 }, participant: { ...base.participant, alias: 'Mouse', robotName: 'Robik' } };
}

let server: PlayerSnapshot;

beforeEach(() => {
  resetFakeRealtime();
  server = lobbySnapshot();
  vi.mocked(getPlayerSnapshot).mockImplementation(() => Promise.resolve(server));
  vi.mocked(listAttempts).mockResolvedValue({ items: [] });
  vi.mocked(getShopCatalogue).mockResolvedValue({ stage: 2, walletBalance: 100, items: [] });
  vi.mocked(listModelVersions).mockResolvedValue({ items: [] });
  vi.mocked(getWalletHistory).mockResolvedValue({ balance: 100, transactions: [] });
});

describe('PlayPage in English', () => {
  // Red when `const D = uk` is left in `uiTexts.ts`: the tabs and the robot state would read Ukrainian.
  it('P04e the lobby is English; after the start the tabs read Map, Brain, History and the robot state reads Waiting', async () => {
    renderPlayerApp('/player/play');

    expect(await screen.findByRole('heading', { name: 'Waiting for the lesson to start' })).toBeVisible();
    expect(screen.getByRole('button', { name: 'I’m ready' })).toBeVisible();
    await waitFor(() => { expect(lastFakeClient()).toBeDefined(); });
    const client = lastFakeClient();
    act(() => { client.setStatus('online'); });
    await waitFor(() => { expect(getPlayerSnapshot).toHaveBeenCalledTimes(2); });

    server = { ...aPlayerSnapshot(), participant: { ...server.participant } };
    act(() => {
      client.emit(`/topic/session.${server.sessionId}`, anEvent('session.updated', 6, { session: server.session, change: 'STARTED' }));
    });

    expect(await screen.findByRole('tab', { name: 'Map' })).toBeVisible();
    expect(screen.getByRole('tab', { name: 'Brain' })).toBeVisible();
    expect(screen.getByRole('tab', { name: 'History' })).toBeVisible();
    expect(screen.getByRole('img', { name: /Robik: Waiting/ })).toBeVisible();
  });
});
