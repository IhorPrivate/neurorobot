import { act, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { ADMIN_TEXTS } from '@/constants/adminTexts';
import { LESSON_GUIDE_SECONDS, LESSON_GUIDE_SLIDES } from '@/constants/guideLesson';
import { GUIDE_LESSON_TEXTS } from '@/constants/guideLessonTexts';
import { GUIDE_NOTES_TEXTS } from '@/constants/guideNotesTexts';
import { GUIDE_TEXTS } from '@/constants/guideTexts';
import { ROUTES } from '@/constants/routes';
import { adminLogin, getAdminMe } from '@/services/authService';
import { listAdminSessions } from '@/services/sessionService';
import { listWorlds } from '@/services/worldService';
import { aMe, aProblem, aWorldSummary } from '@/test/adminBuilders';
import { resetFakeRealtime } from '@/test/fakes/fakeRealtime';
import { renderAdmin } from '@/test/renderAdmin';
import { formatClock } from '@/utils/lessonClock';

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

const { VIEW, TIMER, NOTES } = GUIDE_NOTES_TEXTS;
type Id = keyof typeof NOTES;
const idOf = (index: number): Id => (LESSON_GUIDE_SLIDES[index]?.id ?? 'hello') as Id;
const titleOf = (index: number): string => GUIDE_LESSON_TEXTS.SLIDES[idOf(index)].TITLE;
const budgetOf = (index: number): string => formatClock((LESSON_GUIDE_SLIDES[index]?.seconds ?? 0) * 1000);
const COUNT = LESSON_GUIDE_SLIDES.length;
const SECOND = 1000;

beforeEach(() => {
  resetFakeRealtime();
  vi.mocked(getAdminMe).mockResolvedValue(aMe());
  vi.mocked(listWorlds).mockResolvedValue({ items: [aWorldSummary()] });
  vi.mocked(listAdminSessions).mockResolvedValue({ items: [] });
});

afterEach(() => {
  vi.useRealTimers();
});

/** The items of the list under the heading `title` of the notes. */
function itemsUnder(title: string): string[] {
  const section = screen.getByRole('heading', { level: 2, name: title }).closest('section');
  if (section === null) throw new Error(`no section for ${title}`);
  return within(section).getAllByRole('listitem').map((item) => item.textContent);
}

/** The note of a slide is on the screen: every item under its own heading. */
function expectNote(id: Id): void {
  expect(itemsUnder(VIEW.SAY)).toEqual([...NOTES[id].SAY]);
  expect(itemsUnder(VIEW.ASK)).toEqual([...NOTES[id].ASK]);
  expect(itemsUnder(VIEW.SHOW)).toEqual([...NOTES[id].SHOW]);
}

/** The timer shows `elapsed / 15:00` and `slide / budget of the slide`. */
function expectTimes(elapsed: string, slide: string, budget: string): void {
  expect(screen.getByTestId('guide-timer-elapsed')).toHaveTextContent(`${TIMER.TOTAL} ${elapsed} / ${formatClock(LESSON_GUIDE_SECONDS * SECOND)}`);
  expect(screen.getByTestId('guide-timer-slide')).toHaveTextContent(`${TIMER.SLIDE} ${slide} / ${budget}`);
}

describe('AdminGuidePage', () => {
  // Red when the note is shown under every heading (`note.SAY` three times), when the budget stays that of slide 1 after «Далі» or a key, when a tab shows the
  // wrong panel or the slide's widget does not work inside the lecturer's view.
  it('L11 /admin/guide shows 1 / 13, the title, the three lists, the timer; Далі and ArrowRight move note and budget; tab Слайд shows the working slide', async () => {
    const user = userEvent.setup();
    renderAdmin('/admin/guide');

    expect(await screen.findByRole('heading', { level: 1, name: titleOf(0) })).toBeInTheDocument();
    expect(screen.getByTestId('guide-lecturer')).toBeInTheDocument();
    expect(screen.getByTestId('guide-position')).toHaveTextContent(`1 / ${String(COUNT)}`);
    expectNote('hello');
    expect(screen.getByRole('link', { name: GUIDE_LESSON_TEXTS.EXIT })).toHaveAttribute('href', ROUTES.ADMIN);
    expect(screen.getByRole('timer', { name: TIMER.LABEL })).toHaveAttribute('data-state', 'idle');
    expectTimes(formatClock(0), formatClock(0), budgetOf(0));

    await user.click(screen.getByRole('button', { name: GUIDE_TEXTS.DECK.NEXT }));
    expect(screen.getByRole('heading', { level: 1, name: titleOf(1) })).toBeInTheDocument();
    expect(screen.getByTestId('guide-position')).toHaveTextContent(`2 / ${String(COUNT)}`);
    expectNote('join');

    await user.keyboard('{ArrowRight}{ArrowRight}');
    expect(screen.getByRole('heading', { level: 1, name: titleOf(3) })).toBeInTheDocument();
    expectNote('sensors');
    for (let index = 4; index < COUNT; index += 1) {
      await user.click(screen.getByRole('button', { name: GUIDE_TEXTS.DECK.NEXT }));
      expect(screen.getByRole('heading', { level: 1, name: titleOf(index) }), `slide ${String(index + 1)}`).toBeInTheDocument();
      expectNote(idOf(index));
    }
    for (let index = COUNT - 1; index > 3; index -= 1) await user.click(screen.getByRole('button', { name: GUIDE_TEXTS.DECK.PREV }));
    expectNote('sensors');
    expectTimes(formatClock(0), formatClock(0), budgetOf(3));

    expect(screen.getByRole('tab', { name: VIEW.TAB_NOTES })).toHaveAttribute('aria-selected', 'true');
    await user.click(screen.getByRole('tab', { name: VIEW.TAB_SLIDE }));
    const panel = screen.getByRole('tabpanel');
    expect(screen.queryByTestId('guide-notes')).not.toBeInTheDocument();
    expect(within(panel).getByTestId('guide-slide')).toHaveAttribute('data-slide-id', 'sensors');
    const wall = within(panel).getByRole('button', { name: GUIDE_TEXTS.SENSORS.SENSOR.wall_ahead });
    expect(wall).toHaveAttribute('aria-pressed', 'false');
    await user.click(wall);
    expect(wall).toHaveAttribute('aria-pressed', 'true');
    expect(within(panel).getByTestId('guide-sensors-result')).toHaveTextContent(GUIDE_TEXTS.SENSORS.CHOSEN(GUIDE_TEXTS.SENSORS.ACTION.left));

    await user.click(screen.getByRole('tab', { name: VIEW.TAB_NOTES }));
    expect(screen.getByRole('tab', { name: VIEW.TAB_NOTES })).toHaveAttribute('aria-selected', 'true');
    expectNote('sensors');
  });

  // Red when the route is moved out of `<Route element={<AdminGate />}>`: a stranger would see the notes, and a login would not return to /admin/guide.
  it('L12 a 401 on the identity check lands on the login page without a note; a login returns to /admin/guide; a later 401 of the session list shows the login page', async () => {
    let calls = 0;
    vi.mocked(getAdminMe).mockImplementation(() => (++calls <= 2 ? Promise.reject(aProblem('UNAUTHENTICATED', 401)) : Promise.resolve(aMe())));
    vi.mocked(adminLogin).mockResolvedValue(aMe());
    const user = userEvent.setup();
    const first = renderAdmin('/admin/guide');

    expect(await screen.findByRole('heading', { level: 1, name: ADMIN_TEXTS.LOGIN.TITLE })).toBeInTheDocument();
    expect(screen.queryByTestId('guide-notes')).not.toBeInTheDocument();
    expect(screen.queryByTestId('guide-lecturer')).not.toBeInTheDocument();
    expect(screen.queryByRole('heading', { level: 2, name: VIEW.SAY })).not.toBeInTheDocument();

    await user.type(screen.getByLabelText(ADMIN_TEXTS.LOGIN.USERNAME), 'teacher');
    await user.type(screen.getByLabelText(ADMIN_TEXTS.LOGIN.PASSWORD), 'long-enough-password');
    await user.click(screen.getByRole('button', { name: ADMIN_TEXTS.LOGIN.SUBMIT }));

    expect(await screen.findByRole('heading', { level: 1, name: titleOf(0) })).toBeInTheDocument();
    expect(screen.getByTestId('guide-notes')).toBeInTheDocument();
    first.unmount();

    vi.mocked(getAdminMe).mockReset().mockResolvedValueOnce(aMe()).mockRejectedValue(aProblem('UNAUTHENTICATED', 401));
    vi.mocked(listAdminSessions).mockRejectedValue(aProblem('UNAUTHENTICATED', 401));
    renderAdmin('/admin/guide');

    expect(await screen.findByRole('heading', { level: 1, name: ADMIN_TEXTS.LOGIN.TITLE })).toBeInTheDocument();
    expect(screen.queryByTestId('guide-notes')).not.toBeInTheDocument();
  });

  // Red when `data-state` is never set or the state text is not rendered (the state would be told by colour alone), or when a new slide keeps the old slide time.
  it('L13 the timer in the view: start, 10 s, next slide, 61 s over its budget, 50 s more behind the plan, pause freezes, reset returns to idle', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime });
    renderAdmin('/admin/guide');
    await screen.findByRole('heading', { level: 1, name: titleOf(0) });
    const timer = screen.getByRole('timer', { name: TIMER.LABEL });

    await user.click(screen.getByRole('button', { name: TIMER.START }));
    act(() => { vi.advanceTimersByTime(10 * SECOND); });
    await user.click(screen.getByRole('button', { name: GUIDE_TEXTS.DECK.NEXT }));
    expectTimes(formatClock(10 * SECOND), formatClock(0), budgetOf(1));
    expect(timer).toHaveAttribute('data-state', 'on-time');
    expect(within(timer).getByRole('status')).toHaveTextContent(TIMER.ON_TIME);

    act(() => { vi.advanceTimersByTime(61 * SECOND); });
    expectTimes(formatClock(71 * SECOND), formatClock(61 * SECOND), budgetOf(1));
    expect(timer).toHaveAttribute('data-state', 'slide-over');
    expect(within(timer).getByRole('status')).toHaveTextContent(TIMER.SLIDE_OVER);

    act(() => { vi.advanceTimersByTime(50 * SECOND); });
    expectTimes(formatClock(121 * SECOND), formatClock(111 * SECOND), budgetOf(1));
    expect(timer).toHaveAttribute('data-state', 'behind');
    expect(within(timer).getByRole('status')).toHaveTextContent(TIMER.BEHIND);

    await user.click(screen.getByRole('button', { name: TIMER.PAUSE }));
    act(() => { vi.advanceTimersByTime(20 * SECOND); });
    expectTimes(formatClock(121 * SECOND), formatClock(111 * SECOND), budgetOf(1));
    expect(screen.getByRole('button', { name: TIMER.START })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: TIMER.RESET }));
    await waitFor(() => { expect(timer).toHaveAttribute('data-state', 'idle'); });
    expectTimes(formatClock(0), formatClock(0), budgetOf(1));
    expect(within(timer).getByRole('status')).toHaveTextContent(TIMER.IDLE);
  });
  // Red when the Escape listener is removed, or its `defaultPrevented` check (an already handled key would leave) or its `TYPING` check (Escape in a field would leave).
  it('L27 Escape leads to /admin; not with focus in an input, not when the key was already handled; the exit link leads there too', async () => {
    const user = userEvent.setup();
    const first = renderAdmin('/admin/guide');
    await screen.findByRole('heading', { level: 1, name: titleOf(0) });

    const field = document.createElement('input');
    document.body.append(field);
    field.focus();
    await user.keyboard('{Escape}');
    expect(screen.getByTestId('guide-lecturer'), 'Escape in an input stays').toBeInTheDocument();
    field.remove();

    const handled = (event: KeyboardEvent): void => { event.preventDefault(); };
    document.addEventListener('keydown', handled, true);
    await user.keyboard('{Escape}');
    document.removeEventListener('keydown', handled, true);
    expect(screen.getByTestId('guide-lecturer'), 'a handled Escape stays').toBeInTheDocument();

    await user.keyboard('{Escape}');
    expect(await screen.findByRole('heading', { name: ADMIN_TEXTS.PANEL.NEW_SESSION })).toBeInTheDocument();
    expect(screen.queryByTestId('guide-lecturer')).not.toBeInTheDocument();
    first.unmount();

    renderAdmin('/admin/guide');
    await user.click(await screen.findByRole('link', { name: GUIDE_LESSON_TEXTS.EXIT }));
    expect(await screen.findByRole('heading', { name: ADMIN_TEXTS.PANEL.NEW_SESSION })).toBeInTheDocument();
  });

  // Red when `inertBehind` is not called, when its undo is not returned (the frame stays inert after leaving), or when the layer's own branch gets `inert`.
  it('L28 the siblings of the layer along its path are inert while it is mounted, the layer is not, and nothing is inert after leaving', async () => {
    const user = userEvent.setup();
    renderAdmin('/admin/guide');
    const layer = await screen.findByTestId('guide-lecturer');

    const siblings: Element[] = [];
    for (let parent = layer.parentElement; parent !== null; parent = parent.parentElement) {
      for (const child of parent.children) if (!child.contains(layer)) siblings.push(child);
    }
    expect(siblings.length, 'the layer has siblings (the frame header)').toBeGreaterThan(0);
    const frameHeaders = [...document.querySelectorAll('header')].filter((header) => !layer.contains(header));
    expect(frameHeaders.length, 'the frame has a header').toBeGreaterThan(0);
    for (const header of frameHeaders) expect(header.closest('[inert]'), 'the frame header is inert').not.toBeNull();
    for (const sibling of siblings) expect(sibling, sibling.tagName).toHaveAttribute('inert');
    for (let node: Element | null = layer; node !== null; node = node.parentElement) expect(node, 'the layer and its ancestors').not.toHaveAttribute('inert');

    await user.keyboard('{Escape}');
    expect(await screen.findByRole('heading', { name: ADMIN_TEXTS.PANEL.NEW_SESSION })).toBeInTheDocument();
    expect(document.querySelectorAll('[inert]')).toHaveLength(0);
  });

  // Red when the panel is not put back at its top for a new slide or tab (`scrollTop` stays 120 after «Далі», after «Слайд» or after «Нотатки»).
  it('L29 the tab panel is back at its top after Далі, after a tab switch and after the way back', async () => {
    const user = userEvent.setup();
    renderAdmin('/admin/guide');
    await screen.findByRole('heading', { level: 1, name: titleOf(0) });
    const panel = screen.getByRole('tabpanel');
    let top = 0;
    Object.defineProperty(panel, 'scrollTop', { configurable: true, get: () => top, set: (value: number) => { top = value; } });

    top = 120;
    await user.click(screen.getByRole('button', { name: GUIDE_TEXTS.DECK.NEXT }));
    expect(screen.getByRole('tabpanel'), 'the panel is the same node').toBe(panel);
    expect(top, 'after «Далі»').toBe(0);

    top = 120;
    await user.click(screen.getByRole('tab', { name: VIEW.TAB_SLIDE }));
    expect(top, 'after the tab «Слайд»').toBe(0);

    top = 120;
    await user.click(screen.getByRole('button', { name: GUIDE_TEXTS.DECK.NEXT }));
    expect(top, 'after «Далі» on the slide tab').toBe(0);

    top = 120;
    await user.click(screen.getByRole('tab', { name: VIEW.TAB_NOTES }));
    expect(top, 'after the tab «Нотатки»').toBe(0);
  });

  // Red when ArrowLeft / ArrowRight, Home or End in the tablist also turn the deck, when they do not switch the tab, do not wrap, do not move the focus with the tab, or when
  // elsewhere (the exit link) the arrows stop stepping the deck.
  it('L30 in the tablist ArrowLeft and ArrowRight switch the tabs with wrap, Home and End take the first and the last, and the slide stays; elsewhere they step the deck', async () => {
    const user = userEvent.setup();
    renderAdmin('/admin/guide');
    await screen.findByRole('heading', { level: 1, name: titleOf(0) });
    const notesTab = screen.getByRole('tab', { name: VIEW.TAB_NOTES });
    const slideTab = screen.getByRole('tab', { name: VIEW.TAB_SLIDE });
    const position = screen.getByTestId('guide-position');

    act(() => { notesTab.focus(); });
    await user.keyboard('{ArrowRight}');
    expect(slideTab).toHaveAttribute('aria-selected', 'true');
    expect(slideTab).toHaveFocus();
    await user.keyboard('{ArrowRight}');
    expect(notesTab, 'ArrowRight wraps to the first tab').toHaveAttribute('aria-selected', 'true');
    expect(notesTab).toHaveFocus();
    await user.keyboard('{ArrowLeft}');
    expect(slideTab, 'ArrowLeft wraps to the last tab').toHaveAttribute('aria-selected', 'true');
    expect(slideTab).toHaveFocus();
    expect(position, 'the tab keys never turn the deck').toHaveTextContent(`1 / ${String(COUNT)}`);

    // On slide 2 both keys would turn the deck: Home to slide 1, End to the last one.
    await user.click(screen.getByRole('button', { name: GUIDE_TEXTS.DECK.NEXT }));
    act(() => { slideTab.focus(); });
    await user.keyboard('{Home}');
    expect(notesTab, 'Home selects the first tab').toHaveAttribute('aria-selected', 'true');
    expect(notesTab).toHaveFocus();
    await user.keyboard('{End}');
    expect(slideTab, 'End selects the last tab').toHaveAttribute('aria-selected', 'true');
    expect(slideTab).toHaveFocus();
    expect(position, 'Home and End of the tablist never turn the deck').toHaveTextContent(`2 / ${String(COUNT)}`);
    await user.click(screen.getByRole('button', { name: GUIDE_TEXTS.DECK.PREV }));
    act(() => { slideTab.focus(); });

    for (const keys of ['{Control>}{ArrowRight}{/Control}', '{Alt>}{ArrowLeft}{/Alt}', '{Meta>}{ArrowRight}{/Meta}', '{ArrowDown}', 'a']) {
      await user.keyboard(keys);
      expect(slideTab, `${keys} leaves the tab alone`).toHaveAttribute('aria-selected', 'true');
      expect(slideTab).toHaveFocus();
    }

    act(() => { screen.getByRole('link', { name: GUIDE_LESSON_TEXTS.EXIT }).focus(); });
    await user.keyboard('{ArrowRight}');
    expect(position, 'the arrows outside the tablist step the deck').toHaveTextContent(`2 / ${String(COUNT)}`);
    await user.keyboard('{ArrowLeft}');
    expect(position).toHaveTextContent(`1 / ${String(COUNT)}`);
  });

  // Red when the position text is read out (`aria-label` or no `aria-hidden`), when the live region is missing, doubled or not the status of the slide, or when the
  // tab «Слайд» leaves two level-1 headings in the accessibility tree.
  it('L32 one announcement with the slide number and title; the position is hidden; one accessible h1 on both tabs', async () => {
    const user = userEvent.setup();
    renderAdmin('/admin/guide');
    await screen.findByRole('heading', { level: 1, name: titleOf(0) });

    const position = screen.getByTestId('guide-position');
    expect(position).toHaveAttribute('aria-hidden', 'true');
    expect(position).not.toHaveAttribute('aria-label');
    const announce = screen.getByTestId('guide-announce');
    expect(announce).toHaveAttribute('role', 'status');
    expect(announce).toHaveTextContent(`${GUIDE_TEXTS.DECK.POSITION(1, COUNT)}. ${titleOf(0)}`);
    expect(screen.getAllByRole('heading', { level: 1 })).toHaveLength(1);

    await user.click(screen.getByRole('tab', { name: VIEW.TAB_SLIDE }));
    await user.click(screen.getByRole('button', { name: GUIDE_TEXTS.DECK.NEXT }));
    expect(screen.getAllByRole('heading', { level: 1 }), 'one h1 on the tab «Слайд»').toHaveLength(1);
    expect(screen.getAllByTestId('guide-announce')).toHaveLength(1);
    expect(screen.getByTestId('guide-announce')).toHaveTextContent(`${GUIDE_TEXTS.DECK.POSITION(2, COUNT)}. ${titleOf(1)}`);
  });
});
