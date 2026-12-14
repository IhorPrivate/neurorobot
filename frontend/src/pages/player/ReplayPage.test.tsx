import { act, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Route, Routes, useNavigate } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { ARCHITECT_TEXTS as T } from '@/constants/architectTexts';
import { NETWORK_TEXTS } from '@/constants/networkTexts';
import { UI_TEXTS } from '@/constants/uiTexts';
import { getAttemptReplay } from '@/services/attemptService';
import { getDecisionTrace } from '@/services/modelService';
import { aModel, aProblem, anAttempt, renderWithPlayer } from '@/test/playerBuilders';
import { aScene, aState, aStep, aTrace } from '@/test/uiKitBuilders';
import type { AttemptReplay } from '@/types';

import { ReplayPage } from './ReplayPage';

vi.mock('@/services/attemptService');
vi.mock('@/services/modelService');

const MODEL = aModel({ revision: 3, origin: 'MANUAL_WEIGHTS' }, [4, 3, 3]);
const STEPS = [1, 2, 3, 4].map((k) =>
  aStep({
    stepNo: k,
    action: k === 3 ? 'act2' : 'act0',
    qValues: [0.1 * k, 0.25, k === 3 ? 0.9 : -0.2],
    events: k === 3 ? ['COLLISION', 'REGRESS'] : ['PROGRESS'],
    mistakesDelta: k === 3 ? 1 : 0,
    state: aState({ x: 0, y: 4 - k, visited: Array.from({ length: k + 1 }, (_v, i) => 20 - 5 * i) }, k),
  }),
);
const REPLAY: AttemptReplay = {
  attempt: anAttempt({ id: 'a1', attemptNo: 2 }),
  model: MODEL,
  worldKey: 'robotics',
  worldVersion: '1.0.0',
  environmentSeed: 1,
  environmentDigest: 'digest',
  tickIntervalMs: 400,
  theoreticalMinTicks: 8,
  scene: { ...aScene() },
  initialState: aState({}, 0),
  steps: STEPS,
};

function renderReplay(attemptId = 'a1'): ReturnType<typeof renderWithPlayer> {
  return renderWithPlayer(
    <Routes>
      <Route path="/player/history/:attemptId" element={<ReplayPage />} />
    </Routes>,
    { path: `/player/history/${attemptId}` },
  );
}

async function openLoaded(fakeTimers = false): Promise<ReturnType<typeof userEvent.setup>> {
  const user = fakeTimers ? userEvent.setup({ advanceTimers: vi.advanceTimersByTime }) : userEvent.setup();
  renderReplay();
  await screen.findByRole('heading', { name: T.ATTEMPT.NUMBER(2), level: 1 });
  return user;
}

beforeEach(() => {
  vi.mocked(getAttemptReplay).mockResolvedValue(REPLAY);
  vi.mocked(getDecisionTrace).mockResolvedValue(aTrace(MODEL.architecture, MODEL.parameters));
});

afterEach(() => {
  vi.useRealTimers();
});

describe('ReplayPage', () => {
  // Red when step k is read from index k - 1 (step 1 taken from index 0), or play ignores the level's pace.
  it('T58 ReplayPage: seeking to step 3 shows its action, events and Q values; play advances one step per tickIntervalMs', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    const user = await openLoaded(true);
    expect(screen.getByText(T.REPLAY.START)).toBeVisible();
    expect(screen.getByText(T.REPLAY.MODEL(3, 'Веса изменены вручную'))).toBeVisible();

    const next = screen.getByRole('button', { name: UI_TEXTS.REPLAY.NEXT });
    await user.click(next);
    await user.click(next);
    await user.click(next);

    const step = screen.getByRole('region', { name: T.ATTEMPT.STEP(3) });
    expect(within(step).getByText(T.REPLAY.ACTION('Ход 3'))).toBeVisible();
    expect(within(step).getByText('Столкновение')).toBeVisible();
    expect(within(step).getByText('Дальше от финиша')).toBeVisible();
    expect(within(step).getByText(T.REPLAY.MISTAKES(1))).toBeVisible();
    expect(within(step).getByText('0,30')).toBeVisible();
    expect(within(step).getByText(`0,90 (${T.REPLAY.CHOSEN})`)).toBeVisible();
    expect(screen.getByText(UI_TEXTS.REPLAY.STEP(3, 4))).toBeVisible();

    await user.click(screen.getByRole('slider'));
    await user.click(screen.getByRole('button', { name: UI_TEXTS.REPLAY.PREV }));
    await user.click(screen.getByRole('button', { name: UI_TEXTS.REPLAY.PREV }));
    await user.click(screen.getByRole('button', { name: UI_TEXTS.REPLAY.PREV }));
    expect(screen.getByText(T.REPLAY.START)).toBeVisible();

    await user.click(screen.getByRole('button', { name: UI_TEXTS.REPLAY.PLAY }));
    act(() => {
      vi.advanceTimersByTime(400);
    });
    expect(await screen.findByText(UI_TEXTS.REPLAY.STEP(1, 4))).toBeVisible();
    act(() => {
      vi.advanceTimersByTime(400);
    });
    expect(await screen.findByText(UI_TEXTS.REPLAY.STEP(2, 4))).toBeVisible();
  });

  // Red when the math is open by default, requests a trace at index 0, or asks for another step than the shown one.
  it('T59 ReplayPage: "Показать математику" is closed by default; opening it at step 3 requests the trace { attemptId, stepNo: 3 } and shows the chosen action; at index 0 nothing is requested', async () => {
    const user = await openLoaded();
    const toggle = screen.getByRole('button', { name: NETWORK_TEXTS.SHOW_MATH });
    expect(toggle).toHaveAttribute('aria-expanded', 'false');
    expect(screen.queryByText(T.REPLAY.MATH_NO_STEP)).not.toBeInTheDocument();

    await user.click(toggle);

    expect(screen.getByRole('button', { name: NETWORK_TEXTS.HIDE_MATH })).toHaveAttribute('aria-expanded', 'true');
    expect(screen.getByText(T.REPLAY.MATH_NO_STEP)).toBeVisible();
    expect(getDecisionTrace).not.toHaveBeenCalled();

    const next = screen.getByRole('button', { name: UI_TEXTS.REPLAY.NEXT });
    await user.click(next);
    await user.click(next);
    await user.click(next);

    expect(await screen.findByRole('img', { name: T.REPLAY.MATH_GRAPH_TITLE(3) })).toBeVisible();
    expect(getDecisionTrace).toHaveBeenLastCalledWith({ attemptId: 'a1', stepNo: 3 });
    const scores = screen.getByRole('heading', { name: T.REPLAY.MATH_SCORES }).nextElementSibling as HTMLElement;
    expect(within(scores).getByText(`Ход 1: 1,00 (${T.REPLAY.CHOSEN})`)).toBeVisible();
    expect(within(scores).getByText('Ход 2: 0,00')).toBeVisible();

    await user.click(screen.getByRole('button', { name: NETWORK_TEXTS.HIDE_MATH }));
    await waitFor(() => {
      expect(screen.queryByRole('img', { name: T.REPLAY.MATH_GRAPH_TITLE(3) })).not.toBeInTheDocument();
    });
  });

  // Red when a 404 is thrown (blank page) or the page loses its text or the way back to the list.
  it('T60 ReplayPage: ATTEMPT_NOT_FOUND shows its text and the back link', async () => {
    vi.mocked(getAttemptReplay).mockRejectedValue(aProblem(404, 'ATTEMPT_NOT_FOUND'));

    renderReplay('missing');

    expect(await screen.findByRole('alert')).toHaveTextContent(T.REPLAY.NOT_FOUND);
    expect(screen.getByRole('link', { name: T.REPLAY.BACK })).toHaveAttribute('href', '/player/history');
    expect(getAttemptReplay).toHaveBeenCalledWith('missing');
  });

  // Red when any error is shown as "not found" or silently ignored, or the math shows nothing while loading or after a failure.
  it('T118 ReplayPage: a network error and a non-404 problem show REPLAY.ERROR; a failed trace shows MATH_ERROR, a slow one MATH_LOADING', async () => {
    const user = userEvent.setup();
    vi.mocked(getAttemptReplay).mockRejectedValueOnce(new Error('offline'));
    const first = renderReplay();
    expect(await screen.findByRole('alert')).toHaveTextContent(T.REPLAY.ERROR);
    first.unmount();

    vi.mocked(getAttemptReplay).mockRejectedValueOnce(aProblem(500, 'INTERNAL_ERROR'));
    const second = renderReplay();
    expect(await screen.findByRole('alert')).toHaveTextContent(T.REPLAY.ERROR);
    second.unmount();

    let fail: (reason: unknown) => void = () => undefined;
    vi.mocked(getDecisionTrace).mockImplementationOnce(() => new Promise((_resolve, reject) => { fail = reject; }));
    await openLoaded();
    await user.click(screen.getByRole('button', { name: NETWORK_TEXTS.SHOW_MATH }));
    await user.click(screen.getByRole('button', { name: UI_TEXTS.REPLAY.NEXT }));
    expect(await screen.findByText(T.REPLAY.MATH_LOADING)).toBeVisible();
    await act(async () => {
      fail(aProblem(404, 'ATTEMPT_NOT_FOUND'));
      await Promise.resolve();
    });
    expect(await screen.findByText(T.REPLAY.MATH_ERROR)).toBeVisible();
  });

  // Red when a page without an id requests something or shows a blank, or an older answer overwrites the attempt moved to.
  it('T125 ReplayPage: without an attempt id in the route it shows not found and requests nothing; moving to another attempt ignores the older answer', async () => {
    const bare = renderWithPlayer(<ReplayPage />);
    expect(screen.getByRole('alert')).toHaveTextContent(T.REPLAY.NOT_FOUND);
    expect(getAttemptReplay).not.toHaveBeenCalled();
    bare.unmount();

    let late: (replay: AttemptReplay) => void = () => undefined;
    vi.mocked(getAttemptReplay)
      .mockImplementationOnce(() => new Promise((resolve) => { late = resolve; }))
      .mockResolvedValueOnce({ ...REPLAY, attempt: anAttempt({ id: 'a2', attemptNo: 5 }) });
    let go: (to: string) => void = () => undefined;
    function Navigator(): null {
      const navigate = useNavigate();
      go = (to) => {
        void navigate(to);
      };
      return null;
    }
    renderWithPlayer(
      <>
        <Routes>
          <Route path="/player/history/:attemptId" element={<ReplayPage />} />
        </Routes>
        <Navigator />
      </>,
      { path: '/player/history/a1' },
    );
    act(() => {
      go('/player/history/a2');
    });
    expect(await screen.findByRole('heading', { name: T.ATTEMPT.NUMBER(5), level: 1 })).toBeVisible();
    await act(async () => {
      late(REPLAY);
      await Promise.resolve();
    });
    expect(screen.getByRole('heading', { name: T.ATTEMPT.NUMBER(5), level: 1 })).toBeVisible();
  });
});
