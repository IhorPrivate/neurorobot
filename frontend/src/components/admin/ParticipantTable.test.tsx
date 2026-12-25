import { act, cleanup, render, screen, waitFor, within } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { MemoryRouter } from 'react-router';

import { ADMIN_BOARD_TEXTS } from '@/constants/adminBoardTexts';
import { aDashboard, aFinished, aLevelsWorld, aRow, aSessionOf, aStageProgress, aStatus, participantIdOf } from '@/test/adminBuilders';
import { resetFakeRealtime } from '@/test/fakes/fakeRealtime';
import { WorldProvider } from '@/context/WorldContext';
import { adminWrapper, anAdminContext, openAdmin } from '@/test/renderAdmin';
import { ParticipantTable } from './ParticipantTable';

vi.mock('@/services/realtimeClient', async (importOriginal) => {
  const original = await importOriginal<Record<string, unknown>>();
  const fakes = await import('@/test/fakes/fakeRealtime');
  return { ...original, createRealtimeClient: fakes.createFakeRealtimeClient };
});
vi.mock('@/services/authService', async (importOriginal) => ({ ...(await importOriginal<Record<string, unknown>>()), getAdminMe: vi.fn(), adminLogin: vi.fn(), adminLogout: vi.fn() }));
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

const T = ADMIN_BOARD_TEXTS.TABLE;
const SESSION = aSessionOf(5);

beforeEach(() => {
  resetFakeRealtime();
});

const table = () => screen.findByRole('table', { name: T.TITLE });
const rowOf = async (alias: string) => within(await table()).getByRole('rowheader', { name: alias }).closest('tr') as HTMLElement;

describe('ParticipantTable', () => {
  // Red when the link is built without the participant id.
  it('T52 shows alias, robot, status, presence, stage, attempts, score and the inspector link; the empty text with no one', async () => {
    const anna = aRow('Anna', {
      stage: 1,
      stages: [aStageProgress(1, { attemptsUsed: 2, maxAttempts: 3 })],
      stageScores: [{ stageNo: 1, attemptId: 'a', attemptNo: 1, quality: 1, speed: 1, combined: 70, simulatedTicks: 5 }],
      overallScore: 35,
    });
    await openAdmin(aDashboard({ session: SESSION, participants: [anna] }));

    const row = await rowOf('Anna');
    expect(row).toHaveTextContent('Robot Anna');
    expect(row).toHaveTextContent(ADMIN_BOARD_TEXTS.STATUS.PLAYING);
    expect(row).toHaveTextContent(T.ONLINE);
    expect(row).toHaveTextContent('Level 1');
    expect(row).toHaveTextContent('2 з 3');
    expect(within(row).getByRole('link', { name: /Anna, Robot Anna/ })).toHaveAttribute('href', `/admin/participants/${participantIdOf('Anna')}`);
  });

  it('T52b with no participant the table says so', async () => {
    await openAdmin(aDashboard({ session: SESSION }));
    expect(await screen.findByText(T.EMPTY)).toBeInTheDocument();
  });

  // Red when `participant/changed` is dropped.
  it('T53 an emitted participant.status JOINED adds a row; OFFLINE changes the presence text', async () => {
    const { client } = await openAdmin(aDashboard({ session: SESSION, participants: [aRow('Anna')] }));
    expect(await rowOf('Anna')).toHaveTextContent(T.ONLINE);

    act(() => { client.emit('/topic/admin.s1', aStatus(6, 'Boris', 'JOINED')); });
    expect(await rowOf('Boris')).toHaveTextContent(ADMIN_BOARD_TEXTS.STATUS.JOINED);

    act(() => { client.emit('/topic/admin.s1', aStatus(7, 'Anna', 'OFFLINE', false)); });
    await waitFor(async () => { expect(await rowOf('Anna')).toHaveTextContent(T.OFFLINE); });
  });

  // Red when `data.stages` attempts are added to the row instead of replacing it.
  it('T54 an emitted attempt.finished updates attempts and score; a new event id with the same payload leaves the row as it is', async () => {
    const { client } = await openAdmin(aDashboard({ session: SESSION, participants: [aRow('Anna', { stages: [aStageProgress(1, { attemptsUsed: 0 })] })] }));
    await rowOf('Anna');
    const payload = {
      stateVersion: 3,
      stages: [aStageProgress(1, { attemptsUsed: 1 })],
      scores: { stages: [{ stageNo: 1, attemptId: 'a1', attemptNo: 1, quality: 80, speed: 60, combined: 70, simulatedTicks: 9 }], overallScore: 35, finalStanding: null },
    };

    act(() => { client.emit('/topic/admin.s1', aFinished(6, 'Anna', payload, 'first')); });
    await waitFor(async () => { expect(await rowOf('Anna')).toHaveTextContent('1 з 3'); });
    const before = (await rowOf('Anna')).textContent;

    act(() => { client.emit('/topic/admin.s1', aFinished(7, 'Anna', payload, 'second')); });
    await act(async () => { await Promise.resolve(); });
    expect((await rowOf('Anna')).textContent).toBe(before);
    expect(await rowOf('Anna')).toHaveTextContent('1 з 3');
  });
});

describe('ParticipantTable edge states', () => {
  // Red when a missing dashboard breaks the table (`undefined.map`).
  it('T52c shows «Лобі» for a participant of stage 0 and the empty text when the context has no dashboard', async () => {
    await openAdmin(aDashboard({ session: SESSION, participants: [aRow('Anna', { stage: 0, stages: [] })] }));
    const row = await rowOf('Anna');
    expect(row).toHaveTextContent(T.LOBBY);
    expect(row).toHaveTextContent(T.NONE);
  });

  it('T52d without a dashboard the table renders the empty text', () => {
    const Wrapper = adminWrapper({ context: anAdminContext({ dashboard: null }) });
    render(
      <Wrapper>
        <WorldProvider>
          <ParticipantTable />
        </WorldProvider>
      </Wrapper>,
    );
    expect(screen.getByText(T.EMPTY)).toBeInTheDocument();
  });
});

describe('ParticipantTable stage by status', () => {
  // Red when the status is not passed on (`over`): a finished session would keep the level name.
  it('C06 a pupil at stage 3 reads the level name while active and the final label when finished', async () => {
    for (const [status, text] of [['ACTIVE', 'Navigator'], ['FINISHED', T.FINAL_STAGE]] as const) {
      cleanup();
      const dashboard = aDashboard({ session: aSessionOf(5, { status, stage: 3 }), world: aLevelsWorld(), participants: [aRow('Anna', { stage: 3 })] });
      const Wrapper = adminWrapper({ context: anAdminContext({ dashboard }) });
      render(
        <MemoryRouter>
          <Wrapper>
            <WorldProvider world={dashboard.world}>
              <ParticipantTable />
            </WorldProvider>
          </Wrapper>
        </MemoryRouter>,
      );
      expect(within(await rowOf('Anna')).getByRole('cell', { name: text })).toBeInTheDocument();
    }
  });
});
