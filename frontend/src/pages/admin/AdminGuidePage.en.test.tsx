import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { LESSON_GUIDE_SECONDS, LESSON_GUIDE_SLIDES } from '@/constants/guideLesson';
import { GUIDE_LESSON_TEXTS as EN_LESSON } from '@/constants/texts/en/guideLessonTexts';
import { GUIDE_NOTES_TEXTS as EN } from '@/constants/texts/en/guideNotesTexts';
import { getAdminMe } from '@/services/authService';
import { listAdminSessions } from '@/services/sessionService';
import { listWorlds } from '@/services/worldService';
import { aMe, aWorldSummary } from '@/test/adminBuilders';
import { resetFakeRealtime } from '@/test/fakes/fakeRealtime';
import { renderAdmin } from '@/test/renderAdmin';
import { formatClock } from '@/utils/lessonClock';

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

beforeEach(() => {
  resetFakeRealtime();
  vi.mocked(getAdminMe).mockResolvedValue(aMe());
  vi.mocked(listWorlds).mockResolvedValue({ items: [aWorldSummary()] });
  vi.mocked(listAdminSessions).mockResolvedValue({ items: [] });
});

describe('AdminGuidePage in English', () => {
  // Red when `const D = uk` stays in `constants/guideNotesTexts.ts`: the tabs, the list headings, the timer labels and the note would be Ukrainian.
  it('L15 the tabs, the list headings, the timer labels and state and the note of slide 1 are English', async () => {
    const user = userEvent.setup();
    renderAdmin('/admin/guide');

    expect(await screen.findByRole('heading', { level: 1, name: EN_LESSON.SLIDES.hello.TITLE })).toBeInTheDocument();
    const tabs = within(screen.getByRole('tablist', { name: EN.VIEW.TABS }));
    expect(tabs.getByRole('tab', { name: EN.VIEW.TAB_NOTES })).toHaveAttribute('aria-selected', 'true');
    expect(tabs.getByRole('tab', { name: EN.VIEW.TAB_SLIDE })).toHaveAttribute('aria-selected', 'false');
    for (const [title, items] of [[EN.VIEW.SAY, EN.NOTES.hello.SAY], [EN.VIEW.ASK, EN.NOTES.hello.ASK], [EN.VIEW.SHOW, EN.NOTES.hello.SHOW]] as const) {
      const section = screen.getByRole('heading', { level: 2, name: title }).closest('section');
      if (section === null) throw new Error(`no section for ${title}`);
      expect(within(section).getAllByRole('listitem').map((item) => item.textContent)).toEqual([...items]);
    }

    const timer = screen.getByRole('timer', { name: EN.TIMER.LABEL });
    expect(timer).toHaveAttribute('data-state', 'idle');
    expect(within(timer).getByRole('status')).toHaveTextContent(EN.TIMER.IDLE);
    expect(screen.getByTestId('guide-timer-elapsed')).toHaveTextContent(`${EN.TIMER.TOTAL} ${formatClock(0)} / ${formatClock(LESSON_GUIDE_SECONDS * 1000)}`);
    expect(screen.getByTestId('guide-timer-slide')).toHaveTextContent(`${EN.TIMER.SLIDE} ${formatClock(0)} / ${formatClock(LESSON_GUIDE_SLIDES[0].seconds * 1000)}`);
    expect(screen.getByRole('button', { name: EN.TIMER.RESET })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: EN.TIMER.START }));
    expect(screen.getByRole('button', { name: EN.TIMER.PAUSE })).toBeInTheDocument();
    expect(timer).toHaveAttribute('data-state', 'on-time');
    expect(within(timer).getByRole('status')).toHaveTextContent(EN.TIMER.ON_TIME);
  });
});
