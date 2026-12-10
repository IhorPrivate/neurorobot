import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';

import { NETWORK_TEXTS } from '@/constants/networkTexts';
import { WorldProvider } from '@/context/WorldContext';
import { anArchitecture, aTrace, aWorld, moveSlider, someParameters } from '@/test/uiKitBuilders';
import type { WeightEditorProps } from '@/types/network';

import { WeightEditor } from './WeightEditor';

const arch = anArchitecture([4, 3, 3]);
const trace = aTrace(arch, someParameters(arch, 0.5), 0.5);
const hidden1 = NETWORK_TEXTS.HIDDEN_NEURON.replace('{n}', '1');

function renderEditor(props: Partial<WeightEditorProps> = {}): ReturnType<typeof render> & { onChange: ReturnType<typeof vi.fn> } {
  const onChange = vi.fn();
  const result = render(
    <WorldProvider world={aWorld()}>
      <WeightEditor
        architecture={arch}
        target={{ kind: 'weight', edge: { layer: 0, from: 0, to: 0 } }}
        savedValue={0.7}
        value={0.7}
        step={0.05}
        trace={trace}
        dirty={false}
        onChange={onChange}
        onCommit={vi.fn()}
        onDiscard={vi.fn()}
        {...props}
      />
    </WorldProvider>,
  );
  return { ...result, onChange };
}

describe('WeightEditor', () => {
  // Red when the string value of the slider is passed on instead of a number.
  it('T47 WeightEditor shows source → target names, +0,70, the range and a slider with step; moving the slider calls onChange with a number', () => {
    const { onChange } = renderEditor();
    const heading = `${NETWORK_TEXTS.WEIGHT}: Датчик 1 → ${hidden1}`;

    expect(screen.getByRole('heading', { name: heading })).toBeInTheDocument();
    expect(screen.getByRole('status')).toHaveTextContent(`+0,70 (${NETWORK_TEXTS.SIGN_POSITIVE})`);
    expect(screen.getByText(new RegExp(`^${NETWORK_TEXTS.RANGE}`))).toHaveTextContent('−1,00 … +1,00');
    const slider = screen.getByRole('slider', { name: heading });
    expect(slider).toHaveAttribute('step', '0.05');

    moveSlider(slider, 0.3);

    expect(onChange).toHaveBeenCalledWith(0.3);
    moveSlider(slider, 7);
    expect(onChange).toHaveBeenLastCalledWith(1);
  });

  // Red when the math is open by default, or the toggle does not reveal input and contribution.
  it('T48 math is hidden by default; «Показать математику» reveals input, contribution and, for a bias, the sum line', async () => {
    const user = userEvent.setup();
    const { unmount } = renderEditor();
    expect(screen.queryByText(NETWORK_TEXTS.INPUT_SIGNAL)).not.toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: NETWORK_TEXTS.SHOW_MATH }));

    expect(screen.getByText(NETWORK_TEXTS.INPUT_SIGNAL)).toBeInTheDocument();
    expect(screen.getByText(NETWORK_TEXTS.CONTRIBUTION)).toBeInTheDocument();
    expect(screen.getByText('0,50', { selector: 'dd' })).toBeInTheDocument();
    expect(screen.getByText('+0,35', { selector: 'dd' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: NETWORK_TEXTS.HIDE_MATH })).toHaveAttribute('aria-expanded', 'true');
    await user.click(screen.getByRole('button', { name: NETWORK_TEXTS.HIDE_MATH }));
    expect(screen.queryByText(NETWORK_TEXTS.INPUT_SIGNAL)).not.toBeInTheDocument();
    unmount();

    renderEditor({ target: { kind: 'bias', neuron: { layer: 1, index: 0 } }, savedValue: 0.5, value: 0.5 });
    await user.click(screen.getByRole('button', { name: NETWORK_TEXTS.SHOW_MATH }));
    expect(screen.getByText(NETWORK_TEXTS.WEIGHTED_SUM)).toBeInTheDocument();
    expect(screen.getByText(NETWORK_TEXTS.ACTIVATION)).toBeInTheDocument();
    expect(screen.getByText(/× \(\+0,50\).* = \+/)).toBeInTheDocument();
  });

  // Red when a missing trace crashes the editor or the bias target is named like a weight.
  it('T49 without a trace «Нет данных проверочного шага»; a bias target uses the «Смещение» wording', async () => {
    const user = userEvent.setup();
    const { unmount } = renderEditor({ trace: null });
    await user.click(screen.getByRole('button', { name: NETWORK_TEXTS.SHOW_MATH }));
    expect(screen.getByText(NETWORK_TEXTS.NO_TRACE)).toBeInTheDocument();
    unmount();

    const bias = renderEditor({ trace: { ...trace, layers: [], edges: [] }, target: { kind: 'bias', neuron: { layer: 2, index: 1 } } });
    expect(screen.getByRole('heading', { name: `${NETWORK_TEXTS.BIAS}: Ход 2` })).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: NETWORK_TEXTS.SHOW_MATH }));
    expect(screen.getByText(NETWORK_TEXTS.NO_TRACE)).toBeInTheDocument();
    bias.unmount();

    renderEditor({ trace: { ...trace, edges: [] } });
    await user.click(screen.getByRole('button', { name: NETWORK_TEXTS.SHOW_MATH }));
    expect(screen.getByText(NETWORK_TEXTS.NO_TRACE)).toBeInTheDocument();
  });

  // Red when disabledReason is ignored: slider and save must stay locked and the reason visible.
  it('T50 disabledReason disables slider and save and shows the reason; save is disabled when not dirty; pending disables the controls', () => {
    const reason = 'Сессия на паузе';
    const locked = renderEditor({ dirty: true, disabledReason: reason, error: 'Не сохранилось' });

    expect(screen.getByRole('slider')).toBeDisabled();
    expect(screen.getByRole('button', { name: NETWORK_TEXTS.SAVE })).toBeDisabled();
    expect(screen.getByRole('note')).toHaveTextContent(reason);
    expect(screen.getByRole('alert')).toHaveTextContent('Не сохранилось');
    locked.unmount();

    const clean = renderEditor({ dirty: false });
    expect(screen.getByRole('slider')).toBeEnabled();
    expect(screen.getByRole('button', { name: NETWORK_TEXTS.SAVE })).toBeDisabled();
    expect(screen.getByRole('button', { name: NETWORK_TEXTS.DISCARD })).toBeDisabled();
    clean.unmount();

    const dirty = renderEditor({ dirty: true });
    expect(screen.getByRole('button', { name: NETWORK_TEXTS.SAVE })).toBeEnabled();
    expect(screen.getByRole('button', { name: NETWORK_TEXTS.DISCARD })).toBeEnabled();
    dirty.unmount();

    renderEditor({ dirty: true, pending: true });
    expect(screen.getByRole('slider')).toBeDisabled();
    expect(screen.getByRole('button', { name: NETWORK_TEXTS.SAVE })).toBeDisabled();
    expect(screen.getByRole('button', { name: NETWORK_TEXTS.DISCARD })).toBeDisabled();
  });
});
