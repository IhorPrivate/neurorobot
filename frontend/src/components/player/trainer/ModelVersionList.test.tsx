import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { MODEL_ORIGIN_TEXTS } from '@/constants/playerTexts';
import { TRAINER_TEXTS } from '@/constants/trainerTexts';
import { getModelDiff, listModelVersions, rollbackModel } from '@/services/modelService';
import { aModel, aPlayerSnapshot, renderWithPlayer } from '@/test/playerBuilders';
import { aDiff } from '@/test/uiKitBuilders';
import type { ModelVersionSummaryDto } from '@/types';

import { ModelVersionList } from './ModelVersionList';

vi.mock('@/services/modelService');

const CURRENT = aModel({ id: 'v3', revision: 3, origin: 'TRAINED' }, [4, 3, 3]);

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
  it('T75 ModelVersionList: rollback sends the chosen modelId; the current version has no rollback; "Сравнить" requests the diff from that version', async () => {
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
});
