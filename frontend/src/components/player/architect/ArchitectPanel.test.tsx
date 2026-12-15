import { act, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { ARCHITECT_TEXTS as T } from '@/constants/architectTexts';
import { NETWORK_TEXTS } from '@/constants/networkTexts';
import { COMMAND_TEXTS, LOCK, PROBLEM_TEXTS, SHELL_TEXTS } from '@/constants/playerTexts';
import { PlayerProvider } from '@/context/PlayerContext';
import { changeArchitecture, getDecisionTrace } from '@/services/modelService';
import { getPlayerSnapshot } from '@/services/participantService';
import { fakeClients, lastFakeClient, resetFakeRealtime } from '@/test/fakes/fakeRealtime';
import { aModel, aPermissions, aPlayerSnapshot, aPlayerWorld, aProblem, renderWithPlayer } from '@/test/playerBuilders';
import { aTrace } from '@/test/uiKitBuilders';
import type { PlayerSnapshot } from '@/types';

import { ArchitectPanel } from './ArchitectPanel';

vi.mock('@/services/modelService');
vi.mock('@/services/participantService');
vi.mock('@/services/realtimeClient', async (importOriginal) => {
  const original = await importOriginal<Record<string, unknown>>();
  const fakes = await import('@/test/fakes/fakeRealtime');
  return { ...original, createRealtimeClient: fakes.createFakeRealtimeClient };
});

const APPLY = T.ARCHITECT.APPLY;
const hiddenNeuron = (n: number): string => NETWORK_TEXTS.HIDDEN_NEURON.replace('{n}', String(n));

/** The real provider (reducer, sync, fake socket) around the panel; the server answers with `server.snapshot`. */
async function renderLive(server: { snapshot: PlayerSnapshot }): Promise<void> {
  vi.mocked(getPlayerSnapshot).mockImplementation(() => Promise.resolve(server.snapshot));
  render(
    <MemoryRouter initialEntries={['/player/play']}>
      <PlayerProvider>
        <ArchitectPanel />
      </PlayerProvider>
    </MemoryRouter>,
  );
  await screen.findByRole('button', { name: APPLY });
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

describe('ArchitectPanel', () => {
  // Red when apply sends the current sizes instead of the chosen option, omits the expected version,
  // or the graph keeps the old model after the answer.
  it('T62 ArchitectPanel: level options listed, current marked; "Зібрати мережу" sends [2] with the expected version; the graph shows the answer\'s model', async () => {
    const user = userEvent.setup();
    const answer = aModel({ id: 'model-2', revision: 2, origin: 'ARCHITECTURE' }, [4, 2, 3]);
    const server = { snapshot: aPlayerSnapshot() };
    vi.mocked(changeArchitecture).mockImplementation(() => {
      server.snapshot = aPlayerSnapshot({ version: 8, currentModel: answer });
      return Promise.resolve({ stateVersion: 8, model: answer });
    });
    await renderLive(server);

    const radios = screen.getAllByRole('radio');
    expect(radios.map((radio) => radio.closest('label')?.textContent)).toEqual([
      `${T.ARCHITECT.DIRECT} (${T.ARCHITECT.CURRENT})`,
      T.ARCHITECT.ONE_HIDDEN(`2 ${T.ARCHITECT.NEURON_FEW}`),
      T.ARCHITECT.ONE_HIDDEN(`3 ${T.ARCHITECT.NEURON_FEW}`),
    ]);
    expect(radios[0]).toBeChecked();
    expect(screen.queryByText(hiddenNeuron(1))).not.toBeInTheDocument();
    expect(screen.getByText(T.ARCHITECT.NOTE)).toBeVisible();

    await user.click(screen.getByRole('radio', { name: new RegExp(`^${T.ARCHITECT.ONE_HIDDEN('2')}`) }));
    await user.click(screen.getByRole('button', { name: APPLY }));

    await waitFor(() => {
      expect(changeArchitecture).toHaveBeenCalledTimes(1);
    });
    expect(changeArchitecture).toHaveBeenCalledWith({ commandId: expect.stringMatching(/^[0-9a-f-]{36}$/) as string, expectedStateVersion: 7, hiddenLayerSizes: [2] });
    expect(await screen.findByText(hiddenNeuron(2))).toBeVisible();
    expect(screen.queryByText(hiddenNeuron(3))).not.toBeInTheDocument();
    await waitFor(() => {
      expect(screen.getAllByRole('radio')[1]).toBeChecked();
    });
    expect(screen.getAllByRole('radio')[1]?.closest('label')).toHaveTextContent(`(${T.ARCHITECT.CURRENT})`);
  });

  // Red when a denied permission leaves apply enabled, or a 409 neither shows the notice nor resyncs.
  it('T63 ArchitectPanel: denied canEditArchitecture (TRAINING_ACTIVE) disables apply with its text; a 409 conflict shows the notice and resyncs', async () => {
    const user = userEvent.setup();
    const denied = aPlayerSnapshot({ permissions: aPermissions({ canEditArchitecture: { allowed: false, reason: 'TRAINING_ACTIVE' } }) });
    const first = renderWithPlayer(<ArchitectPanel />, { snapshot: denied });
    const apply = screen.getByRole('button', { name: APPLY });
    expect(apply).toBeDisabled();
    expect(apply).toHaveAccessibleDescription(PROBLEM_TEXTS.TRAINING_ACTIVE);
    screen.getAllByRole('radio').forEach((radio) => {
      expect(radio).toBeDisabled();
    });
    first.unmount();

    vi.mocked(changeArchitecture).mockRejectedValueOnce(aProblem(409, 'STATE_VERSION_CONFLICT'));
    const view = renderWithPlayer(<ArchitectPanel />);
    await user.click(screen.getByRole('radio', { name: new RegExp(`^${T.ARCHITECT.ONE_HIDDEN('3')}`) }));
    await user.click(screen.getByRole('button', { name: APPLY }));

    expect(await screen.findByRole('alert')).toHaveTextContent(COMMAND_TEXTS.CONFLICT);
    expect(view.resync).toHaveBeenCalledTimes(1);
    expect(changeArchitecture).toHaveBeenCalledTimes(1);
    expect(view.dispatch).not.toHaveBeenCalled();
  });

  // Red when apply stays enabled without a snapshot or without any option, or the drawing is built from nothing.
  it('T110 ArchitectPanel: without a snapshot or level options there is no drawing and no choice, and apply is off with the reason', () => {
    const loading = renderWithPlayer(<ArchitectPanel />, { snapshot: null });
    expect(screen.queryByRole('img')).not.toBeInTheDocument();
    expect(screen.queryAllByRole('radio')).toHaveLength(0);
    expect(screen.getByRole('button', { name: APPLY })).toBeDisabled();
    expect(screen.getByRole('button', { name: APPLY })).toHaveAccessibleDescription(LOCK.LOADING);
    loading.unmount();

    renderWithPlayer(<ArchitectPanel />, { snapshot: aPlayerSnapshot({ world: aPlayerWorld({ levels: [] }) }) });
    expect(screen.queryAllByRole('radio')).toHaveLength(0);
    expect(screen.getByRole('button', { name: APPLY })).toBeDisabled();
    expect(screen.getByRole('button', { name: APPLY })).toHaveAccessibleDescription(T.ARCHITECT.CHOOSE);
  });

  // Red when the check's trace is not passed to the graph (no chosen action on it) or the scores use a decimal point.
  it('T145 ArchitectPanel: after "Перевірити" the graph marks the chosen action and the scores use a decimal comma', async () => {
    const user = userEvent.setup();
    const snapshot = aPlayerSnapshot();
    const trace = aTrace(snapshot.currentModel.architecture, snapshot.currentModel.parameters);
    const actionKeys = snapshot.currentModel.architecture.actionKeys;
    vi.mocked(getDecisionTrace).mockResolvedValue({
      ...trace,
      actionScores: actionKeys.map((actionKey, i) => ({ actionKey, value: 0.5 - i * 0.25 })),
      chosenAction: actionKeys[0] ?? '',
    });
    const { container } = renderWithPlayer(<ArchitectPanel />, { snapshot });
    expect(container.querySelectorAll('circle[data-chosen="true"]')).toHaveLength(0);

    await user.click(screen.getByRole('button', { name: SHELL_TEXTS.STATIC_CHECK.CHECK }));

    expect(await screen.findByText('Хід 1: 0,50')).toBeVisible();
    expect(screen.getByText('Хід 2: 0,25')).toBeVisible();
    expect(container.querySelectorAll('circle[data-chosen="true"]')).toHaveLength(1);
    expect(screen.getByText(NETWORK_TEXTS.CHOSEN)).toBeVisible();
  });
});
