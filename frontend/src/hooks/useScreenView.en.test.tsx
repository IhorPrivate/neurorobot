import { act, renderHook, waitFor } from '@testing-library/react';
import type { ReactElement, ReactNode } from 'react';
import { MemoryRouter } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { ScreenProvider } from '@/context/ScreenContext';
import { getLeaderboard, getScreenSession, openScreenAccess } from '@/services/screenService';
import { fakeClients, lastFakeClient, resetFakeRealtime } from '@/test/fakes/fakeRealtime';
import { aLongBoard, aScreenSession, SESSION_ID, TOKEN } from '@/test/screenBuilders';

import { useScreenView } from './useScreenView';

vi.mock(import('@/utils/language'), async (orig) => ({ ...(await orig()), LANGUAGE: 'en' as const, DECIMAL_SEPARATOR: '.' }));
vi.mock('@/services/screenService');
vi.mock('@/services/realtimeClient', async (importOriginal) => {
  const original = await importOriginal<Record<string, unknown>>();
  const fakes = await import('@/test/fakes/fakeRealtime');
  return { ...original, createRealtimeClient: fakes.createFakeRealtimeClient };
});

const wrapper = ({ children }: { children: ReactNode }): ReactElement => (
  <MemoryRouter initialEntries={[`/screen/${SESSION_ID}#token=${TOKEN}`]}>
    <ScreenProvider sessionId={SESSION_ID}>{children}</ScreenProvider>
  </MemoryRouter>
);

beforeEach(() => {
  vi.useFakeTimers({ shouldAdvanceTime: true });
  resetFakeRealtime();
  vi.mocked(openScreenAccess).mockResolvedValue({} as never);
});
afterEach(() => {
  vi.useRealTimers();
});

describe('useScreenView in English', () => {
  // Red when the language of the join URL is a constant `uk`.
  it('J04e joinUrl in the lobby carries lang=en', async () => {
    vi.mocked(getScreenSession).mockResolvedValue(aScreenSession('LOBBY'));
    vi.mocked(getLeaderboard).mockResolvedValue(aLongBoard(3, { final: false, preliminary: true }));
    const { result } = renderHook(useScreenView, { wrapper });
    await waitFor(() => { expect(fakeClients).toHaveLength(1); });
    act(() => { lastFakeClient().setStatus('online'); });
    await waitFor(() => { expect(result.current.phase).not.toBe('connecting'); });

    expect(result.current.joinUrl).toBe(`${aScreenSession('LOBBY').joinUrl}&lang=en`);
  });
});
