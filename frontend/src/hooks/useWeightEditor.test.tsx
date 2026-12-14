import { act } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';

import * as modelService from '@/services/modelService';
import { aModel, aPlayerSnapshot, renderWithPlayer } from '@/test/playerBuilders';

import { type UseWeightEditorResult, useWeightEditor } from './useWeightEditor';

vi.mock('@/services/modelService');

const WEIGHT = { kind: 'weight', edge: { layer: 0, from: 1, to: 2 } } as const;
const BIAS = { kind: 'bias', neuron: { layer: 2, index: 0 } } as const;

function renderEditor(): ReturnType<typeof renderWithPlayer> & { out: { current: UseWeightEditorResult | null } } {
  const out: { current: UseWeightEditorResult | null } = { current: null };
  function Probe(): null {
    out.current = useWeightEditor();
    return null;
  }
  const snapshot = aPlayerSnapshot({ currentModel: aModel({}, [4, 3, 3]) });
  return Object.assign(renderWithPlayer(<Probe />, { snapshot }), { out });
}

describe('useWeightEditor', () => {
  // Red when selecting another parameter clears the draft, commit sends one request per entry, or discard keeps the draft.
  it('T66 useWeightEditor: select, setValue, dirty; the draft survives another selection; commit sends one PATCH with every draft entry; discard clears', async () => {
    const answer = aModel({ id: 'new-model', revision: 2, origin: 'MANUAL_WEIGHTS' }, [4, 3, 3]);
    vi.mocked(modelService.patchWeights).mockResolvedValueOnce({ stateVersion: 8, model: answer });
    const view = renderEditor();
    const hook = (): UseWeightEditorResult => {
      if (view.out.current === null) throw new Error('hook not rendered');
      return view.out.current;
    };
    expect(hook()).toMatchObject({ dirty: false, selected: null });

    act(() => {
      hook().select(WEIGHT);
    });
    act(() => {
      hook().setValue(0.7);
    });
    expect(hook()).toMatchObject({ selected: WEIGHT, dirty: true });
    expect(hook().draft.get('w:0:1:2')).toBe(0.7);

    act(() => {
      hook().select(BIAS);
    });
    expect(hook().selected).toEqual(BIAS);
    expect(hook().draft.get('w:0:1:2')).toBe(0.7);
    act(() => {
      hook().setValue(-0.3);
    });
    expect(hook().draft.size).toBe(2);

    await act(async () => {
      await hook().commit();
    });

    expect(modelService.patchWeights).toHaveBeenCalledTimes(1);
    expect(modelService.patchWeights).toHaveBeenCalledWith({
      commandId: expect.any(String) as unknown,
      expectedStateVersion: 7,
      changes: [{ layer: 0, to: 2, from: 1, value: 0.7 }],
      biasChanges: [{ layer: 1, index: 0, value: -0.3 }],
    });
    expect(view.dispatch).toHaveBeenCalledWith({ type: 'state/patched', stateVersion: 8, patch: { currentModel: answer } });
    expect(hook().dirty).toBe(false);

    act(() => {
      hook().select(WEIGHT);
    });
    act(() => {
      hook().setValue(0.4);
    });
    expect(hook().dirty).toBe(true);
    act(() => {
      hook().discard();
    });
    expect(hook()).toMatchObject({ dirty: false });
    expect(hook().draft.size).toBe(0);
    await act(async () => {
      await hook().commit();
    });
    expect(modelService.patchWeights).toHaveBeenCalledTimes(1);
  });
});
