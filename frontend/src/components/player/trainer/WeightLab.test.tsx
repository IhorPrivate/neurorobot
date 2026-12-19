import { act, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { LOCK } from '@/constants/playerTexts';
import { NETWORK_TEXTS } from '@/constants/networkTexts';
import { TRAINER_TEXTS } from '@/constants/trainerTexts';
import { PlayerProvider } from '@/context/PlayerContext';
import { patchWeights } from '@/services/modelService';
import { getPlayerSnapshot } from '@/services/participantService';
import { sessionTopic } from '@/services/realtimeClient';
import { fakeClients, lastFakeClient, resetFakeRealtime } from '@/test/fakes/fakeRealtime';
import { aModel, aPlayerSnapshot, aStageProgress } from '@/test/playerBuilders';
import { anArchitecture, anEvent, moveSlider, someParameters } from '@/test/uiKitBuilders';
import type { PlayerSnapshot } from '@/types';

import { WeightLab } from './WeightLab';

vi.mock('@/services/modelService');
vi.mock('@/services/participantService');
vi.mock('@/services/realtimeClient', async (importOriginal) => {
  const original = await importOriginal<Record<string, unknown>>();
  const fakes = await import('@/test/fakes/fakeRealtime');
  return { ...original, createRealtimeClient: fakes.createFakeRealtimeClient };
});

const ARCH = anArchitecture([4, 3, 3]);
/** Every weight is 0.1 except the one of `Датчик 2 → Н3`, which is 0.3. */
function modelWith(value: number, id = 'model-1'): ReturnType<typeof aModel> {
  const parameters = someParameters(ARCH, (layer, to, from) => (layer === 0 && to === 2 && from === 1 ? value : 0.1));
  return aModel({ id, parameters }, [4, 3, 3]);
}
const EDGE = /^Датчик 2 → Н3, вага/;

function stage2(overrides: Partial<PlayerSnapshot> = {}): PlayerSnapshot {
  return aPlayerSnapshot({
    stage: 2,
    stages: [aStageProgress(1, { status: 'CLOSED' }), aStageProgress(2, { status: 'OPEN' })],
    currentModel: modelWith(0.3),
    ...overrides,
  });
}

/** The real provider (reducer, sync, fake socket) around the lab; the server answers with `server.snapshot`. */
async function renderLive(server: { snapshot: PlayerSnapshot }): Promise<void> {
  vi.mocked(getPlayerSnapshot).mockImplementation(() => Promise.resolve(server.snapshot));
  render(
    <MemoryRouter initialEntries={['/player/play']}>
      <PlayerProvider>
        <WeightLab />
      </PlayerProvider>
    </MemoryRouter>,
  );
  await screen.findByRole('button', { name: EDGE });
  await waitFor(() => {
    expect(fakeClients).not.toHaveLength(0);
  });
  act(() => {
    lastFakeClient().setStatus('online');
  });
  await waitFor(() => {
    expect(getPlayerSnapshot).toHaveBeenCalledTimes(2);
  });
}

beforeEach(() => {
  resetFakeRealtime();
});

describe('WeightLab', () => {
  // Red when the patch carries `from` and `to` swapped, or the shown value does not come from the saved model.
  it('T67 WeightLab: tap an edge, move the slider, save: patchWeights gets the change; the new model\'s value is shown', async () => {
    const user = userEvent.setup();
    const server = { snapshot: stage2() };
    vi.mocked(patchWeights).mockImplementation(() => {
      const model = modelWith(0.8, 'model-2');
      server.snapshot = stage2({ version: 8, currentModel: model });
      return Promise.resolve({ stateVersion: 8, model });
    });
    await renderLive(server);
    expect(screen.getByText(TRAINER_TEXTS.LAB.NO_DRAFT)).toBeVisible();
    expect(screen.getByRole('button', { name: /^Датчик 2 → Н3, вага \+0,3/ })).toBeVisible();

    await user.click(screen.getByRole('button', { name: EDGE }));
    const dialog = await screen.findByRole('dialog', { name: TRAINER_TEXTS.LAB.SHEET_TITLE });
    expect(within(dialog).getByRole('heading', { name: `${NETWORK_TEXTS.WEIGHT}: Датчик 2 → Н3` })).toBeVisible();
    moveSlider(within(dialog).getByRole('slider'), 0.8);

    expect(await screen.findByText(TRAINER_TEXTS.LAB.DRAFT(1))).toBeVisible();
    expect(patchWeights).not.toHaveBeenCalled();
    await user.click(within(dialog).getByRole('button', { name: NETWORK_TEXTS.SAVE }));

    await waitFor(() => {
      expect(patchWeights).toHaveBeenCalledTimes(1);
    });
    expect(patchWeights).toHaveBeenCalledWith({
      commandId: expect.stringMatching(/^[0-9a-f-]{36}$/) as string,
      expectedStateVersion: 7,
      changes: [{ layer: 0, to: 2, from: 1, value: 0.8 }],
      biasChanges: [],
    });
    expect(await screen.findByText(TRAINER_TEXTS.LAB.NO_DRAFT)).toBeVisible();
    expect(screen.getByRole('button', { name: /^Датчик 2 → Н3, вага \+0,8/ })).toBeVisible();
  });

  // Red when the pause lets the slider or save work, or when the pause throws the draft away.
  it('T68 WeightLab: paused disables slider and save with LOCK.PAUSED; the draft is still there after resume', async () => {
    const user = userEvent.setup();
    const server = { snapshot: stage2() };
    await renderLive(server);
    const base = server.snapshot;
    await user.click(screen.getByRole('button', { name: EDGE }));
    const dialog = await screen.findByRole('dialog', { name: TRAINER_TEXTS.LAB.SHEET_TITLE });
    moveSlider(within(dialog).getByRole('slider'), 0.8);
    expect(await screen.findByText(TRAINER_TEXTS.LAB.DRAFT(1))).toBeVisible();
    expect(within(dialog).getByRole('button', { name: NETWORK_TEXTS.SAVE })).toBeEnabled();

    const session = (paused: boolean, version: number) => ({ ...base.session, paused, pauseMessage: paused ? 'Перерва' : null, version });
    server.snapshot = { ...base, session: session(true, 6) };
    act(() => {
      lastFakeClient().emit(sessionTopic(base.sessionId), anEvent('session.paused', 6, { session: session(true, 6) }));
    });

    await waitFor(() => {
      expect(within(dialog).getByRole('slider')).toBeDisabled();
    });
    expect(within(dialog).getByRole('button', { name: NETWORK_TEXTS.SAVE })).toBeDisabled();
    expect(within(dialog).getAllByText(LOCK.PAUSED).length).toBeGreaterThan(0);
    expect(screen.getByText(TRAINER_TEXTS.LAB.DRAFT(1))).toBeVisible();

    server.snapshot = { ...base, session: session(false, 7) };
    act(() => {
      lastFakeClient().emit(sessionTopic(base.sessionId), anEvent('session.resumed', 7, { session: session(false, 7) }));
    });

    await waitFor(() => {
      expect(within(dialog).getByRole('slider')).toBeEnabled();
    });
    expect(within(dialog).getByRole('slider')).toHaveValue('0.8');
    expect(within(dialog).getByRole('button', { name: NETWORK_TEXTS.SAVE })).toBeEnabled();
    expect(screen.getByText(TRAINER_TEXTS.LAB.DRAFT(1))).toBeVisible();
    expect(patchWeights).not.toHaveBeenCalled();
  });
});
