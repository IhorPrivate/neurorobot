import { act, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { ADMIN_TEXTS } from '@/constants/adminTexts';
import { getAdminMe } from '@/services/authService';
import { createSession, getAdminDashboard, listAdminSessions } from '@/services/sessionService';
import { listWorlds } from '@/services/worldService';
import { aDashboard, aLevelsWorld, aMe, aSessionOf, aSummary, aWorldSummary } from '@/test/adminBuilders';
import { lastFakeClient, resetFakeRealtime } from '@/test/fakes/fakeRealtime';
import { renderAdmin } from '@/test/renderAdmin';

vi.mock(import('@/utils/language'), async (orig) => ({ ...(await orig()), LANGUAGE: 'en' as const, DECIMAL_SEPARATOR: '.' }));
vi.mock('@/services/realtimeClient', async (importOriginal) => {
  const original = await importOriginal<Record<string, unknown>>();
  const fakes = await import('@/test/fakes/fakeRealtime');
  return { ...original, createRealtimeClient: fakes.createFakeRealtimeClient };
});
vi.mock('@/services/authService', async (importOriginal) => ({
  ...(await importOriginal<Record<string, unknown>>()),
  getAdminMe: vi.fn(),
  adminLogin: vi.fn(),
  adminLogout: vi.fn(),
}));
vi.mock('@/services/sessionService', () => ({
  listAdminSessions: vi.fn(),
  getAdminDashboard: vi.fn(),
  createSession: vi.fn(),
  startSession: vi.fn(),
  pauseSession: vi.fn(),
  resumeSession: vi.fn(),
  unlockStage: vi.fn(),
  finishSession: vi.fn(),
  cancelSession: vi.fn(),
  rotateScreenToken: vi.fn(),
}));
vi.mock('@/services/worldService', () => ({ listWorlds: vi.fn() }));

const LOBBY = aSessionOf(5, { status: 'LOBBY', startedAt: null, stage: 0 });

beforeEach(() => {
  resetFakeRealtime();
  vi.mocked(getAdminMe).mockResolvedValue(aMe());
  vi.mocked(listWorlds).mockResolvedValue({ items: [aWorldSummary()] });
  vi.mocked(listAdminSessions).mockResolvedValue({ items: [] });
  vi.mocked(getAdminDashboard).mockImplementation(() => Promise.resolve(aDashboard({ session: LOBBY })));
});

describe('SessionPanel in English', () => {
  // Red when the language of the link is a constant (`withLanguage(url, 'uk')`): an English teacher would open a Ukrainian projector.
  it('K02 the projector link carries lang=en before #token=', async () => {
    const user = userEvent.setup();
    vi.mocked(createSession).mockImplementation(() => {
      vi.mocked(listAdminSessions).mockResolvedValue({ items: [aSummary(LOBBY)] });
      return Promise.resolve({ session: LOBBY, joinUrl: 'u', screenUrl: 'https://neurorobot.test/screen/s1#token=SECRET', screenToken: 'SECRET' });
    });
    renderAdmin('/admin');
    await user.click(await screen.findByRole('button', { name: ADMIN_TEXTS.PANEL.CREATE }));
    await waitFor(() => { expect(lastFakeClient()).toBeDefined(); });
    act(() => { lastFakeClient().setStatus('online'); });

    expect(await screen.findByRole('link', { name: /token=SECRET/ })).toHaveAttribute('href', 'https://neurorobot.test/screen/s1?lang=en#token=SECRET');
    expect(ADMIN_TEXTS.PANEL.CREATE).toBe('Create lesson');
  });

  // Red when the language of the pupil link is a constant (`withLanguage(url, 'uk')`).
  it('J03 LOBBY: the pupil link carries lang=en and keeps the code', async () => {
    vi.mocked(listAdminSessions).mockResolvedValue({ items: [aSummary(LOBBY)] });
    renderAdmin('/admin');
    await waitFor(() => { expect(lastFakeClient()).toBeDefined(); });
    act(() => { lastFakeClient().setStatus('online'); });

    const link = await screen.findByRole('link', { name: /player\/join/ });
    expect(link).toHaveAttribute('href', 'https://neurorobot.test/player/join?code=ABC234&lang=en');
    expect(link).toHaveTextContent('https://neurorobot.test/player/join?code=ABC234&lang=en');
  });
});

describe('SessionPanel unlock in English', () => {
  // Red when the button's text is not the English one of the next level.
  it('C09b at stage 2 the button reads «Open stage 3 — Navigator» from the dictionary', async () => {
    const session = aSessionOf(5, { stage: 2 });
    vi.mocked(listAdminSessions).mockResolvedValue({ items: [aSummary(session)] });
    vi.mocked(getAdminDashboard).mockResolvedValue(aDashboard({ session, world: aLevelsWorld() }));
    renderAdmin('/admin');
    await waitFor(() => { expect(lastFakeClient()).toBeDefined(); });
    act(() => { lastFakeClient().setStatus('online'); });

    const unlock = await screen.findByRole('button', { name: ADMIN_TEXTS.CONTROLS.UNLOCK(3, 'Navigator') });
    expect(unlock).toBeEnabled();
    expect(unlock).not.toHaveTextContent(/[а-яіїєґ]/i);
  });
});
