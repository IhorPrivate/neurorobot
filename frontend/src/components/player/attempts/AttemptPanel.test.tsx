import { act, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import type { ReactElement } from 'react';
import { MemoryRouter } from 'react-router';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { ARCHITECT_TEXTS as T } from '@/constants/architectTexts';
import { LOCK, PROBLEM_TEXTS } from '@/constants/playerTexts';
import { PlayerProvider } from '@/context/PlayerContext';
import { MAP_CELL } from '@/hooks/useGameMap';
import { getAttemptReplay, listAttempts, startAttempt } from '@/services/attemptService';
import { getPlayerSnapshot } from '@/services/participantService';
import { PLAYER_QUEUE } from '@/services/realtimeClient';
import { fakeClients, lastFakeClient, resetFakeRealtime } from '@/test/fakes/fakeRealtime';
import { aPermissions, aPlayerSnapshot, aPlayerWorld, aStageProgress, anAttempt, renderWithPlayer } from '@/test/playerBuilders';
import { aModel } from '@/test/playerBuilders';
import { aScene, aState, aStep, anEvent } from '@/test/uiKitBuilders';
import type { AttemptReplay, PlayerSnapshot } from '@/types';

import { AttemptPanel } from './AttemptPanel';
import { AttemptStartAction } from './AttemptStartAction';

/** The map panel and its start button, which the page keeps in the action slot (R1-09). */
function Both(): ReactElement {
  return (
    <>
      <AttemptPanel />
      <AttemptStartAction />
    </>
  );
}

vi.mock('@/services/attemptService');
vi.mock('@/services/participantService');
vi.mock('@/services/realtimeClient', async (importOriginal) => {
  const original = await importOriginal<Record<string, unknown>>();
  const fakes = await import('@/test/fakes/fakeRealtime');
  return { ...original, createRealtimeClient: fakes.createFakeRealtimeClient };
});

const START = new RegExp(`^${T.ATTEMPT.START}`);
const RUNNING_ATTEMPT = anAttempt({ id: 'a1', status: 'RUNNING', endReason: null, qualityScore: null, speedScore: null, combinedScore: null, best: false, coinsEarned: 0 });

/** Where the robot stands, read from the transform of its group on the map. */
function robotAt(container: HTMLElement, x: number, y: number): boolean {
  const robot = container.querySelector<SVGGElement>('svg g[style*="translate"]');
  return robot?.style.transform === `translate(${String(x * MAP_CELL)}px, ${String(y * MAP_CELL)}px)`;
}

/** A step that moves the robot up the first column of the test scene: step k stands at (0, 4 - k). */
function stepTo(k: number): ReturnType<typeof aStep> {
  return aStep({ stepNo: k, action: 'act1', state: aState({ x: 0, y: 4 - k, visited: Array.from({ length: k + 1 }, (_v, i) => 20 - 5 * i) }, k) });
}

function replayOf(steps: number): AttemptReplay {
  return {
    attempt: RUNNING_ATTEMPT,
    model: aModel(),
    worldKey: 'robotics',
    worldVersion: '1.0.0',
    environmentSeed: 1,
    environmentDigest: 'digest',
    tickIntervalMs: 400,
    theoreticalMinTicks: 8,
    scene: { ...aScene() },
    initialState: aState({}, 0),
    steps: Array.from({ length: steps }, (_v, i) => stepTo(i + 1)),
  };
}

/** The real provider (reducer, sync, fake socket) around the panel; the server answers with `server.snapshot`. */
async function renderLive(server: { snapshot: PlayerSnapshot }): Promise<ReturnType<typeof render>> {
  vi.mocked(getPlayerSnapshot).mockImplementation(() => Promise.resolve(server.snapshot));
  const view = render(
    <MemoryRouter initialEntries={['/player/play']}>
      <PlayerProvider>
        <Both />
      </PlayerProvider>
    </MemoryRouter>,
  );
  await screen.findByRole('button', { name: START });
  await waitFor(() => {
    expect(fakeClients).not.toHaveLength(0);
  });
  act(() => {
    lastFakeClient().setStatus('online');
  });
  await waitFor(() => {
    expect(getPlayerSnapshot).toHaveBeenCalledTimes(2);
  });
  return view;
}

beforeEach(() => {
  resetFakeRealtime();
  vi.mocked(listAttempts).mockResolvedValue({ items: [] });
});

describe('AttemptPanel', () => {
  // Red when the rules use fixed numbers (12/6/3) instead of the world's penalties and weights.
  it('T51 AttemptPanel: before the first attempt the scoring rules show the world\'s penalties and the 50/50 weights', () => {
    renderWithPlayer(<Both />);

    const rules = screen.getByText(T.RULES.TITLE).closest('details');
    expect(rules).toHaveAttribute('open');
    expect(screen.getByText(T.RULES.QUALITY('10', '5', '2'))).toBeVisible();
    expect(screen.getByText(T.RULES.COMBINED('50', '50'))).toBeVisible();
    expect(screen.getByText(T.RULES.SPEED(8))).toBeVisible();
    expect(screen.getByRole('button', { name: T.ATTEMPT.START_LEFT(3) })).toBeEnabled();
  });

  // Red when the live run is drawn from anything but the server's step and finish events
  // (the result must come from `attempt.finished`, the map and the step line from `attempt.step`).
  it('T52 AttemptPanel: after start, attempt.step events advance the step line and the map; attempt.finished shows quality, speed, combined and coins', async () => {
    const user = userEvent.setup();
    const server = { snapshot: aPlayerSnapshot() };
    vi.mocked(startAttempt).mockImplementation(() => {
      server.snapshot = aPlayerSnapshot({ version: 8, activeAttempt: { id: 'a1', stageNo: 1, attemptNo: 1, modelId: RUNNING_ATTEMPT.modelId, stepNo: 0, state: aState({}, 0) } });
      return Promise.resolve({ stateVersion: 8, attempt: RUNNING_ATTEMPT, initialState: aState({}, 0), tickIntervalMs: 400 });
    });
    const { container } = await renderLive(server);
    const participantId = server.snapshot.participantId;

    await user.click(screen.getByRole('button', { name: START }));

    expect(await screen.findByText(T.ATTEMPT.RUNNING)).toBeVisible();
    expect(screen.getByText(T.ATTEMPT.STEP(0))).toBeVisible();
    expect(robotAt(container, 0, 4)).toBe(true);
    expect(screen.queryByText(T.RESULT.SCORE)).not.toBeInTheDocument();

    act(() => {
      lastFakeClient().emit(PLAYER_QUEUE, anEvent('attempt.step', 5, { participantId, attemptId: 'a1', stageNo: 1, attemptNo: 1, step: stepTo(1) }));
    });
    expect(await screen.findByText(new RegExp(`^${T.ATTEMPT.STEP(1)}`))).toHaveTextContent(T.ATTEMPT.LAST_ACTION('Ход 2'));
    expect(robotAt(container, 0, 3)).toBe(true);
    act(() => {
      lastFakeClient().emit(PLAYER_QUEUE, anEvent('attempt.step', 5, { participantId, attemptId: 'a1', stageNo: 1, attemptNo: 1, step: stepTo(2) }));
    });
    expect(await screen.findByText(new RegExp(`^${T.ATTEMPT.STEP(2)}`))).toBeVisible();
    expect(robotAt(container, 0, 2)).toBe(true);

    const finished = anAttempt({ id: 'a1', status: 'SUCCESS', qualityScore: 80, speedScore: 60, combinedScore: 70, coinsEarned: 40, best: true });
    act(() => {
      lastFakeClient().emit(
        PLAYER_QUEUE,
        anEvent('attempt.finished', 5, {
          participantId,
          stateVersion: 9,
          attempt: finished,
          newBest: true,
          coinsEarned: 40,
          walletBalance: 140,
          stages: [aStageProgress(1, { attemptsUsed: 1 }), aStageProgress(2)],
          scores: { stages: [], overallScore: 35, finalStanding: null },
        }),
      );
    });

    const card = await screen.findByRole('region', { name: T.ATTEMPT.NUMBER(1) });
    expect(card).toHaveTextContent(`80,0${T.RESULT.QUALITY}`);
    expect(card).toHaveTextContent(`60,0${T.RESULT.SPEED}`);
    expect(card).toHaveTextContent(`70,0${T.RESULT.SCORE}`);
    expect(card).toHaveTextContent(T.RESULT.COINS(40));
    expect(card).toHaveTextContent(T.RESULT.NEW_BEST);
    expect(screen.getByRole('button', { name: T.ATTEMPT.START_LEFT(2) })).toBeEnabled();
    expect(startAttempt).toHaveBeenCalledTimes(1);
  });

  // Red when `disabledReason` is ignored: the button stays enabled or says nothing about why.
  it('T53 AttemptPanel: start disabled with the permission text (ATTEMPT_LIMIT_REACHED) and with LOCK.PAUSED', async () => {
    const user = userEvent.setup();
    const denied = aPlayerSnapshot({ permissions: aPermissions({ canStartAttempt: { allowed: false, reason: 'ATTEMPT_LIMIT_REACHED' } }) });
    const first = renderWithPlayer(<Both />, { snapshot: denied });
    const button = screen.getByRole('button', { name: START });
    expect(button).toBeDisabled();
    expect(button).toHaveAccessibleDescription(PROBLEM_TEXTS.ATTEMPT_LIMIT_REACHED);
    await user.click(button);
    first.unmount();

    const base = aPlayerSnapshot();
    const paused = aPlayerSnapshot({ session: { ...base.session, paused: true, pauseMessage: 'Перерыв' } });
    renderWithPlayer(<Both />, { snapshot: paused });
    const pausedButton = screen.getByRole('button', { name: START });
    expect(pausedButton).toBeDisabled();
    expect(pausedButton).toHaveAccessibleDescription(LOCK.PAUSED);
    await user.click(pausedButton);

    expect(startAttempt).not.toHaveBeenCalled();
  });

  // Red when a reload starts a new attempt or leaves the replayed steps out of the live state.
  it('T54 AttemptPanel: reload with activeAttempt.stepNo 2: the replay fills steps 1-2, the map shows step 2, startAttempt is never called', async () => {
    const active = { id: 'a1', stageNo: 1, attemptNo: 1, modelId: RUNNING_ATTEMPT.modelId, stepNo: 2, state: stepTo(2).state };
    const server = { snapshot: aPlayerSnapshot({ activeAttempt: active }) };
    vi.mocked(getAttemptReplay).mockResolvedValue(replayOf(2));

    const { container } = await renderLive(server);

    expect(await screen.findByText(new RegExp(`^${T.ATTEMPT.STEP(2)}`))).toBeVisible();
    expect(getAttemptReplay).toHaveBeenCalledWith('a1');
    expect(robotAt(container, 0, 2)).toBe(true);
    expect(screen.getByText(T.ATTEMPT.RUNNING)).toBeVisible();
    expect(startAttempt).not.toHaveBeenCalled();
  });

  // Red when the result is shown only from events: after a reconnect the settled run must come from the attempt list.
  it('T55 AttemptPanel: a run settled while offline (no active attempt, newest attempt in the list) shows that result', async () => {
    vi.mocked(listAttempts).mockResolvedValue({
      items: [anAttempt({ id: 'old', attemptNo: 1, combinedScore: 10 }), anAttempt({ id: 'new', attemptNo: 2, combinedScore: 90, qualityScore: 95, speedScore: 85 })],
    });

    renderWithPlayer(<Both />, { snapshot: aPlayerSnapshot({ attemptsUsed: 2, activeAttempt: null }) });

    const card = await screen.findByRole('region', { name: T.ATTEMPT.NUMBER(2) });
    expect(card).toHaveTextContent(`90,0${T.RESULT.SCORE}`);
    expect(screen.queryByRole('region', { name: T.ATTEMPT.NUMBER(1) })).not.toBeInTheDocument();
    expect(screen.getByText(T.RULES.TITLE).closest('details')).not.toHaveAttribute('open');
  });

  // Red when aria-live goes back onto the step line (a screen reader would read every step) or the result sits outside the one polite region.
  it('T144 AttemptPanel: the step line is not a live region; the result card sits inside the only aria-live="polite" region', async () => {
    const active = { id: 'a1', stageNo: 1, attemptNo: 1, modelId: RUNNING_ATTEMPT.modelId, stepNo: 2, state: stepTo(2).state };
    const server = { snapshot: aPlayerSnapshot({ activeAttempt: active }) };
    vi.mocked(getAttemptReplay).mockResolvedValue(replayOf(2));
    await renderLive(server);

    const step = await screen.findByText(new RegExp(`^${T.ATTEMPT.STEP(2)}`));
    expect(step.closest('[aria-live]')).toBeNull();

    const finished = anAttempt({ id: 'a1', status: 'SUCCESS', qualityScore: 80, speedScore: 60, combinedScore: 70, coinsEarned: 40, best: true });
    vi.mocked(listAttempts).mockResolvedValue({ items: [finished] });
    server.snapshot = aPlayerSnapshot({ version: 9, attemptsUsed: 1, activeAttempt: null });
    act(() => {
      lastFakeClient().emit(
        PLAYER_QUEUE,
        anEvent('attempt.finished', 5, {
          participantId: server.snapshot.participantId,
          stateVersion: 9,
          attempt: finished,
          newBest: true,
          coinsEarned: 40,
          walletBalance: 140,
          stages: [aStageProgress(1, { attemptsUsed: 1 }), aStageProgress(2)],
          scores: { stages: [], overallScore: 35, finalStanding: null },
        }),
      );
    });

    const card = await screen.findByRole('region', { name: T.ATTEMPT.NUMBER(1) });
    const region = card.closest('[aria-live="polite"]');
    expect(region).not.toBeNull();
    expect(region).toHaveAttribute('aria-live', 'polite');
  });

  // Red when a missing snapshot or level still draws rules or a map, or start works with no attempts left.
  it('T120 AttemptPanel: without a snapshot or level there are no rules and no map (NO_LEVEL); with no attempts left start is off with NO_ATTEMPTS_LEFT', () => {
    const none = renderWithPlayer(<Both />, { snapshot: null });
    expect(screen.getByText(T.ATTEMPT.NO_LEVEL)).toBeVisible();
    expect(screen.queryByText(T.RULES.TITLE)).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: START })).toBeDisabled();
    none.unmount();

    const levelless = renderWithPlayer(<Both />, { snapshot: aPlayerSnapshot({ world: aPlayerWorld({ levels: [] }) }) });
    expect(screen.queryByText(T.RULES.TITLE)).not.toBeInTheDocument();
    levelless.unmount();

    const spent = aPlayerSnapshot({ attemptsUsed: 3, stages: [aStageProgress(1, { attemptsUsed: 3 }), aStageProgress(2)] });
    renderWithPlayer(<Both />, { snapshot: spent });
    expect(screen.getByRole('button', { name: START })).toBeDisabled();
    expect(screen.getByRole('button', { name: START })).toHaveAccessibleDescription(T.ATTEMPT.NO_ATTEMPTS_LEFT);
  });
});
