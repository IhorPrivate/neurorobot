import { cleanup, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { ADMIN_TEXTS } from '@/constants/adminTexts';
import { ROUTES } from '@/constants/routes';
import { AdminRoutes } from '@/routes/AdminRoutes';
import { getAdminMe } from '@/services/authService';
import { listAdminSessions } from '@/services/sessionService';
import { listWorlds } from '@/services/worldService';
import { aDashboard, aMe, aSessionOf, aSummary, aWorldSummary } from '@/test/adminBuilders';
import { resetFakeRealtime } from '@/test/fakes/fakeRealtime';
import { openAdmin } from '@/test/renderAdmin';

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

beforeEach(() => {
  resetFakeRealtime();
  vi.mocked(getAdminMe).mockResolvedValue(aMe());
  vi.mocked(listWorlds).mockResolvedValue({ items: [aWorldSummary()] });
  vi.mocked(listAdminSessions).mockResolvedValue({ items: [] });
});

/** Where the class deck link leads: the state it carried. */
function Probe() {
  const state: unknown = useLocation().state;
  const from = typeof state === 'object' && state !== null && 'from' in state ? String(state.from) : 'none';
  return <p data-testid="from">{from}</p>;
}

describe('AdminHomePage guide links', () => {
  // Red when the links are rendered only when `showBoard` (no link without a session), when an href is wrong, when the class link carries no `state.from`
  // (the deck's exit would not lead back to /admin) or when the English labels are not the English dictionary's.
  it('L16 the two links without and with a session, English labels, and the class deck link carries state.from = /admin', async () => {
    const user = userEvent.setup();
    render(
      <MemoryRouter initialEntries={[ROUTES.ADMIN]}>
        <Routes>
          <Route path="/admin/*" element={<AdminRoutes />} />
          <Route path={ROUTES.GUIDE_LESSON} element={<Probe />} />
        </Routes>
      </MemoryRouter>,
    );

    const classDeck = await screen.findByRole('link', { name: ADMIN_TEXTS.GUIDE.CLASS_DECK });
    expect(classDeck).toHaveAttribute('href', ROUTES.GUIDE_LESSON);
    expect(screen.getByRole('link', { name: ADMIN_TEXTS.GUIDE.LECTURER })).toHaveAttribute('href', ROUTES.ADMIN_GUIDE);
    await user.click(classDeck);
    expect(screen.getByTestId('from')).toHaveTextContent(ROUTES.ADMIN);
    cleanup();

    const session = aSessionOf(5, { status: 'LOBBY', startedAt: null });
    vi.mocked(listAdminSessions).mockResolvedValue({ items: [aSummary(session)] });
    await openAdmin(aDashboard({ session }));
    await screen.findByRole('region', { name: ADMIN_TEXTS.CONTROLS.GROUP });
    expect(screen.getByRole('link', { name: ADMIN_TEXTS.GUIDE.CLASS_DECK })).toHaveAttribute('href', ROUTES.GUIDE_LESSON);
    expect(screen.getByRole('link', { name: ADMIN_TEXTS.GUIDE.LECTURER })).toHaveAttribute('href', ROUTES.ADMIN_GUIDE);
    cleanup();

    // English: the same page in a module graph loaded under the English language
    vi.resetModules();
    vi.doMock('@/utils/language', async (importOriginal) => ({ ...(await importOriginal<Record<string, unknown>>()), LANGUAGE: 'en' as const, DECIMAL_SEPARATOR: '.' }));
    const rtl = await import('@testing-library/react');
    const { renderAdmin } = await import('@/test/renderAdmin');
    const auth = await import('@/services/authService');
    const sessions = await import('@/services/sessionService');
    const worlds = await import('@/services/worldService');
    const builders = await import('@/test/adminBuilders');
    const english = await import('@/constants/texts/en/adminTexts');
    vi.mocked(auth.getAdminMe).mockResolvedValue(builders.aMe());
    vi.mocked(worlds.listWorlds).mockResolvedValue({ items: [builders.aWorldSummary()] });
    vi.mocked(sessions.listAdminSessions).mockResolvedValue({ items: [] });
    renderAdmin(ROUTES.ADMIN);

    await waitFor(() => { expect(rtl.screen.getByRole('link', { name: english.ADMIN_TEXTS.GUIDE.CLASS_DECK })).toHaveAttribute('href', ROUTES.GUIDE_LESSON); });
    expect(rtl.screen.getByRole('link', { name: english.ADMIN_TEXTS.GUIDE.LECTURER })).toHaveAttribute('href', ROUTES.ADMIN_GUIDE);
    rtl.cleanup();
    vi.doUnmock('@/utils/language');
    vi.resetModules();
  });
});
