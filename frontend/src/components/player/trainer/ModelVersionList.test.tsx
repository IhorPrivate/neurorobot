import { act, render, screen, within } from '@testing-library/react';
import type { ReactElement, ReactNode } from 'react';
import { MemoryRouter } from 'react-router';

import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { ConnectionProvider, type ConnectionContextValue } from '@/context/ConnectionContext';
import { PlayerContext, type PlayerContextValue } from '@/context/PlayerContext';
import { WorldProvider } from '@/context/WorldContext';
import { MODEL_ORIGIN_TEXTS, PROBLEM_TEXTS } from '@/constants/playerTexts';
import { TRAINER_TEXTS } from '@/constants/trainerTexts';
import { getModelDiff, listModelVersions, rollbackModel } from '@/services/modelService';
import { aModel, aPermissions, aPlayerSnapshot, aProblem, renderWithPlayer } from '@/test/playerBuilders';
import { aDiff } from '@/test/uiKitBuilders';
import type { ModelDiffResponse, ModelVersionSummaryDto, PlayerSnapshot } from '@/types';

import { ModelVersionList } from './ModelVersionList';

vi.mock('@/services/modelService');

const CURRENT = aModel({ id: 'v3', revision: 3, origin: 'TRAINED' }, [4, 3, 3]);

/** All providers around the subject; a rerender with another snapshot changes the state version the hooks watch. */
function Versioned({ snapshot, children }: { snapshot: PlayerSnapshot; children: ReactNode }): ReactElement {
  const player: PlayerContextValue = { snapshot, liveAttempt: null, liveTraining: null, loading: false, error: null, dispatch: vi.fn(), refresh: () => Promise.resolve() };
  const connection: ConnectionContextValue = { status: 'online', syncing: false, lastSyncAt: null, resync: () => Promise.resolve(), noteVersions: vi.fn() };
  return (
    <MemoryRouter>
      <ConnectionProvider value={connection}>
        <PlayerContext value={player}>
          <WorldProvider world={snapshot.world}>{children}</WorldProvider>
        </PlayerContext>
      </ConnectionProvider>
    </MemoryRouter>
  );
}

function aVersion(overrides: Partial<ModelVersionSummaryDto>): ModelVersionSummaryDto {
  return {
    id: 'v1',
    revision: 1,
    parentModelId: null,
    sourceModelId: null,
    stageNo: 1,
    origin: 'INITIAL',
    hiddenLayerSizes: [],
    observationKeys: ['obs0', 'obs1', 'obs2', 'obs3'],
    current: false,
    createdAt: '2026-12-10T09:00:00Z',
    ...overrides,
  };
}

const VERSIONS = [
  aVersion({ id: 'v3', revision: 3, origin: 'TRAINED', hiddenLayerSizes: [3], current: true }),
  aVersion({ id: 'v2', revision: 2, origin: 'MANUAL_WEIGHTS', hiddenLayerSizes: [3], parentModelId: 'v1' }),
  aVersion({ id: 'v1', revision: 1, origin: 'INITIAL' }),
];

function row(title: string): HTMLElement {
  const item = screen.getByText(title).closest('li');
  if (item === null) throw new Error(`no row ${title}`);
  return item;
}

beforeEach(() => {
  vi.mocked(listModelVersions).mockResolvedValue({ items: VERSIONS });
});

describe('ModelVersionList', () => {
  // Red when the current version offers a rollback, rollback sends another id, or compare asks for a diff not from that version.
  it('T75 ModelVersionList: rollback sends the chosen modelId; the current version has no rollback; "Порівняти" requests the diff from that version', async () => {
    const user = userEvent.setup();
    vi.mocked(rollbackModel).mockResolvedValue({ stateVersion: 8, model: aModel({ id: 'v4', revision: 4, origin: 'ROLLBACK' }) });
    vi.mocked(getModelDiff).mockResolvedValue(aDiff({ fromModelId: 'v2', toModelId: 'v3', changedCount: 3 }));
    const view = renderWithPlayer(<ModelVersionList />, { snapshot: aPlayerSnapshot({ currentModel: CURRENT }) });

    await screen.findByText(TRAINER_TEXTS.VERSIONS.REVISION(2));
    const current = row(TRAINER_TEXTS.VERSIONS.REVISION(3));
    expect(current).toHaveTextContent(TRAINER_TEXTS.VERSIONS.CURRENT);
    expect(within(current).queryByRole('button')).not.toBeInTheDocument();
    expect(row(TRAINER_TEXTS.VERSIONS.REVISION(2))).toHaveTextContent(MODEL_ORIGIN_TEXTS.MANUAL_WEIGHTS);
    expect(screen.getAllByRole('button', { name: TRAINER_TEXTS.VERSIONS.ROLLBACK })).toHaveLength(2);
    expect(getModelDiff).not.toHaveBeenCalled();

    await user.click(within(row(TRAINER_TEXTS.VERSIONS.REVISION(2))).getByRole('button', { name: TRAINER_TEXTS.VERSIONS.COMPARE }));

    expect(await screen.findByText(TRAINER_TEXTS.TRAINING.CHANGED(3))).toBeVisible();
    expect(getModelDiff).toHaveBeenCalledWith({ from: 'v2' });
    expect(screen.getByRole('img', { name: TRAINER_TEXTS.VERSIONS.COMPARE_GRAPH_TITLE })).toBeVisible();
    expect(within(row(TRAINER_TEXTS.VERSIONS.REVISION(2))).getByRole('button', { name: TRAINER_TEXTS.VERSIONS.HIDE_COMPARE })).toBeVisible();

    await user.click(within(row(TRAINER_TEXTS.VERSIONS.REVISION(2))).getByRole('button', { name: TRAINER_TEXTS.VERSIONS.ROLLBACK }));

    expect(rollbackModel).toHaveBeenCalledTimes(1);
    expect(rollbackModel).toHaveBeenCalledWith({ commandId: expect.stringMatching(/^[0-9a-f-]{36}$/) as string, expectedStateVersion: 7, modelId: 'v2' });
    await vi.waitFor(() => {
      expect(view.dispatch).toHaveBeenCalledWith(expect.objectContaining({ type: 'state/patched', stateVersion: 8 }));
    });
  });

  // Red when a failed rollback or compare is silent, the second tap does not close the comparison,
  // or the answer of an older compare overwrites the newer one.
  it('T115 ModelVersionList: failed rollback text, failed compare DIFF_ERROR, second tap closes, older compare ignored', async () => {
    const user = userEvent.setup();
    const slow = (): { promise: Promise<ModelDiffResponse>; resolve: (diff: ModelDiffResponse) => void } => {
      let resolve: (diff: ModelDiffResponse) => void = () => undefined;
      const promise = new Promise<ModelDiffResponse>((done) => { resolve = done; });
      return { promise, resolve };
    };
    const first = slow();
    vi.mocked(getModelDiff)
      .mockImplementationOnce(() => first.promise)
      .mockResolvedValueOnce(aDiff({ fromModelId: 'v1', toModelId: 'v3', changedCount: 4 }))
      .mockRejectedValueOnce(aProblem(404, 'MODEL_NOT_FOUND'))
      .mockRejectedValueOnce(new Error('offline'));
    vi.mocked(rollbackModel).mockRejectedValue(aProblem(422, 'ROLLBACK_TARGET_INVALID'));
    renderWithPlayer(<ModelVersionList />, { snapshot: aPlayerSnapshot({ currentModel: CURRENT }) });
    const compare = (n: number): HTMLElement => within(row(TRAINER_TEXTS.VERSIONS.REVISION(n))).getByRole('button', { name: /Порівняти|Сховати порівняння/ });

    await screen.findByText(TRAINER_TEXTS.VERSIONS.REVISION(2));
    await user.click(compare(2));
    await user.click(compare(1));
    expect(await screen.findByText(TRAINER_TEXTS.TRAINING.CHANGED(4))).toBeVisible();
    await act(async () => {
      first.resolve(aDiff({ fromModelId: 'v2', toModelId: 'v3', changedCount: 99 }));
      await Promise.resolve();
    });
    expect(screen.queryByText(TRAINER_TEXTS.TRAINING.CHANGED(99))).not.toBeInTheDocument();

    await user.click(compare(1));
    expect(screen.queryByText(TRAINER_TEXTS.TRAINING.CHANGED(4))).not.toBeInTheDocument();
    await user.click(compare(2));
    expect(await screen.findByRole('alert')).toHaveTextContent(TRAINER_TEXTS.VERSIONS.DIFF_ERROR);
    await user.click(compare(2));
    await user.click(compare(1));
    await vi.waitFor(() => {
      expect(screen.queryByText(TRAINER_TEXTS.VERSIONS.LOADING_DIFF)).not.toBeInTheDocument();
    });
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();

    await user.click(within(row(TRAINER_TEXTS.VERSIONS.REVISION(2))).getByRole('button', { name: TRAINER_TEXTS.VERSIONS.ROLLBACK }));
    expect(await screen.findByRole('alert')).toHaveTextContent(PROBLEM_TEXTS.ROLLBACK_TARGET_INVALID);
  });

  // Red when the loading text is missing, a failed list leaves the panel loading, or an older list overwrites the newer one.
  it('T121 ModelVersionList: loading text, failed list shows the empty text, an older list is ignored', async () => {
    let late: (value: { items: ModelVersionSummaryDto[] }) => void = () => undefined;
    vi.mocked(listModelVersions)
      .mockImplementationOnce(() => new Promise((resolve) => { late = resolve; }))
      .mockResolvedValueOnce({ items: VERSIONS.slice(0, 1) })
      .mockRejectedValueOnce(new Error('offline'));
    const at = (version: number): ReactElement => (
      <Versioned snapshot={aPlayerSnapshot({ version, currentModel: CURRENT })}>
        <ModelVersionList />
      </Versioned>
    );
    const view = render(at(7));
    expect(screen.getByText(TRAINER_TEXTS.VERSIONS.LOADING)).toBeVisible();
    view.rerender(at(8));
    expect(await screen.findByText(TRAINER_TEXTS.VERSIONS.REVISION(3))).toBeVisible();
    await act(async () => {
      late({ items: VERSIONS });
      await Promise.resolve();
    });
    expect(screen.queryByText(TRAINER_TEXTS.VERSIONS.REVISION(2))).not.toBeInTheDocument();
    view.rerender(at(9));
    await vi.waitFor(() => {
      expect(listModelVersions).toHaveBeenCalledTimes(3);
    });
    await act(async () => {
      await Promise.resolve();
    });
    expect(screen.getByText(TRAINER_TEXTS.VERSIONS.REVISION(3))).toBeVisible();
    view.unmount();

    vi.mocked(listModelVersions).mockRejectedValue(new Error('offline'));
    renderWithPlayer(<ModelVersionList />);
    expect(await screen.findByText(TRAINER_TEXTS.VERSIONS.EMPTY)).toBeVisible();
  });

  // Red when the versions are requested before a snapshot exists.
  it('T124 ModelVersionList: without a snapshot nothing is requested and the empty text shows', () => {
    renderWithPlayer(<ModelVersionList />, { snapshot: null });

    expect(listModelVersions).not.toHaveBeenCalled();
    expect(screen.getByText(TRAINER_TEXTS.VERSIONS.EMPTY)).toBeVisible();
  });

  // Red when `comparable: false` reads as "weights did not change".
  it('T134 ModelVersionList: "Порівняти" with a comparable: false answer shows NOT_COMPARABLE and never "Ваги не змінилися"', async () => {
    const user = userEvent.setup();
    vi.mocked(getModelDiff).mockResolvedValue(aDiff({ comparable: false, changedCount: 0, weights: [], biases: [], fromModelId: 'v2', toModelId: 'v3' }));
    renderWithPlayer(<ModelVersionList />, { snapshot: aPlayerSnapshot({ currentModel: CURRENT }) });
    await screen.findByText(TRAINER_TEXTS.VERSIONS.REVISION(2));

    await user.click(within(row(TRAINER_TEXTS.VERSIONS.REVISION(2))).getByRole('button', { name: TRAINER_TEXTS.VERSIONS.COMPARE }));

    expect(await screen.findByText(TRAINER_TEXTS.TRAINING.NOT_COMPARABLE)).toBeVisible();
    expect(screen.queryByText(TRAINER_TEXTS.TRAINING.NOTHING_CHANGED)).not.toBeInTheDocument();
  });

  // Red when rollback is gated by canEditWeights instead of canEditArchitecture.
  it('T141 ModelVersionList: rollback off with the text of a denied canEditArchitecture; on when only canEditWeights is denied', async () => {
    const architectureDenied = aPermissions({ canEditArchitecture: { allowed: false, reason: 'TRAINING_ACTIVE' } });
    const first = renderWithPlayer(<ModelVersionList />, { snapshot: aPlayerSnapshot({ currentModel: CURRENT, permissions: architectureDenied }) });
    await screen.findByText(TRAINER_TEXTS.VERSIONS.REVISION(2));
    const off = within(row(TRAINER_TEXTS.VERSIONS.REVISION(2))).getByRole('button', { name: TRAINER_TEXTS.VERSIONS.ROLLBACK });
    expect(off).toBeDisabled();
    expect(off).toHaveAccessibleDescription(PROBLEM_TEXTS.TRAINING_ACTIVE);
    first.unmount();

    const weightsDenied = aPermissions({ canEditWeights: { allowed: false, reason: 'WEIGHT_NOT_EDITABLE' } });
    renderWithPlayer(<ModelVersionList />, { snapshot: aPlayerSnapshot({ currentModel: CURRENT, permissions: weightsDenied }) });
    await screen.findByText(TRAINER_TEXTS.VERSIONS.REVISION(2));
    expect(within(row(TRAINER_TEXTS.VERSIONS.REVISION(2))).getByRole('button', { name: TRAINER_TEXTS.VERSIONS.ROLLBACK })).toBeEnabled();
  });
});
