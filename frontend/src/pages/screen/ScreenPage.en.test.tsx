import { act, render, screen, waitFor } from '@testing-library/react';
import { BrowserRouter } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { ScreenProvider } from '@/context/ScreenContext';
import { getLeaderboard, getScreenSession, openScreenAccess } from '@/services/screenService';
import { fakeClients, lastFakeClient, resetFakeRealtime } from '@/test/fakes/fakeRealtime';
import { aProblem, aScreenSession, SESSION_ID, TOKEN } from '@/test/screenBuilders';
import type { LeaderboardView, ScreenSessionResponse } from '@/types';

import { ScreenPage } from './ScreenPage';

vi.mock(import('@/utils/language'), async (orig) => ({ ...(await orig()), LANGUAGE: 'en' as const, DECIMAL_SEPARATOR: '.' }));
vi.mock('@/services/screenService');
vi.mock('@/services/realtimeClient', async (importOriginal) => {
  const original = await importOriginal<Record<string, unknown>>();
  const fakes = await import('@/test/fakes/fakeRealtime');
  return { ...original, createRealtimeClient: fakes.createFakeRealtimeClient };
});

/** What the backend answers; a test changes it before it emits the event that goes with the change. */
const server: { screen: ScreenSessionResponse; board: LeaderboardView | null } = { screen: aScreenSession('LOBBY'), board: null };

/** Opens the page as the teacher's link does and brings the socket online. */
async function mount(screenSession: ScreenSessionResponse, board: LeaderboardView | null): Promise<void> {
  server.screen = screenSession;
  server.board = board;
  window.history.replaceState(null, '', `/screen/${SESSION_ID}#token=${TOKEN}`);
  render(
    <BrowserRouter>
      <ScreenProvider sessionId={SESSION_ID}>
        <ScreenPage />
      </ScreenProvider>
    </BrowserRouter>,
  );
  await waitFor(() => { expect(fakeClients).toHaveLength(1); });
  act(() => { lastFakeClient().setStatus('online'); });
}

beforeEach(() => {
  vi.useFakeTimers({ shouldAdvanceTime: true });
  resetFakeRealtime();
  vi.mocked(openScreenAccess).mockResolvedValue({} as never);
  vi.mocked(getScreenSession).mockImplementation(() => Promise.resolve(server.screen));
  vi.mocked(getLeaderboard).mockImplementation(() =>
    server.board === null ? Promise.reject(aProblem(501, 'INTERNAL_ERROR')) : Promise.resolve(server.board),
  );
});
afterEach(() => {
  vi.useRealTimers();
  window.history.replaceState(null, '', '/');
});

describe('ScreenPage in English', () => {
  // Red when `const D = uk` is left in `screenTexts.ts`: the projector would show Ukrainian.
  it('P03e lobby: «Lesson code», the head count and the waiting text are English; no Ukrainian letter on the page', async () => {
    await mount(aScreenSession('LOBBY', { worldTitle: 'Robotics' }), null);

    expect(await screen.findByText('Lesson code')).toBeInTheDocument();
    expect(screen.getByText('Joined: 3')).toBeInTheDocument();
    expect(screen.getByText('Waiting for the lesson to start')).toBeInTheDocument();
    expect(screen.getByText('Robotics')).toBeInTheDocument();
    expect(document.body.textContent).not.toMatch(/[а-яіїєґ]/i);
  });
});
