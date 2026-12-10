import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import type { ReactElement } from 'react';
import { describe, expect, it, vi } from 'vitest';

import { NETWORK_TEXTS } from '@/constants/networkTexts';
import { WorldProvider } from '@/context/WorldContext';
import { anArchitecture, aDiff, aTrace, aWorld, someParameters } from '@/test/uiKitBuilders';
import type { NetworkGraphProps } from '@/types/network';

import { NetworkGraph } from './NetworkGraph';

const arch = anArchitecture([4, 3, 3]);
/** Edge input 0 -> hidden 0 is +0.7, input 1 -> hidden 0 is -0.4, every other weight is almost 0. */
const parameters = someParameters(arch, (layer, to, from) => (layer === 0 && to === 0 ? [0.7, -0.4][from] ?? 0.03 : 0.03), 0.9);
const TITLE = 'Сеть робота';

function renderGraph(props: Partial<NetworkGraphProps> = {}): ReturnType<typeof render> {
  const element: ReactElement = (
    <WorldProvider world={aWorld()}>
      <NetworkGraph architecture={arch} parameters={parameters} title={TITLE} {...props} />
    </WorldProvider>
  );
  return render(element);
}

const edgeButtons = (): HTMLElement[] => screen.queryAllByRole('button', { name: /вес/ });

describe('NetworkGraph', () => {
  // Red when the label is drawn without its sign, or without data-sign.
  it('T40 NetworkGraph shows one edge per weight, each with a signed number text and data-sign; colour is not the only signal', () => {
    renderGraph({ onSelect: vi.fn() });

    expect(edgeButtons()).toHaveLength(21);
    const positive = screen.getByText('+0,7');
    const negative = screen.getByText('−0,4');
    expect(positive).toHaveAttribute('data-sign', 'positive');
    expect(negative).toHaveAttribute('data-sign', 'negative');
    expect(screen.getAllByText('0,0').some((el) => el.getAttribute('data-sign') === 'neutral')).toBe(true);
    expect(screen.getByRole('button', { name: new RegExp(`${NETWORK_TEXTS.SIGN_POSITIVE}$`) })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: new RegExp(`${NETWORK_TEXTS.SIGN_NEGATIVE}$`) })).toBeInTheDocument();
    expect(screen.getByRole('group', { name: TITLE })).toBeInTheDocument();
  });

  // Red when the key handler is dropped or the click gives another target.
  it('T41 click and keyboard Enter on an edge call onSelect({kind:weight, edge}); the selected edge is aria-pressed; a node gives a bias target', async () => {
    const user = userEvent.setup();
    const onSelect = vi.fn();
    renderGraph({ onSelect, selected: { kind: 'weight', edge: { layer: 0, from: 1, to: 0 } } });
    const strong = screen.getByRole('button', { name: /вес \+0,7/ });
    const weak = screen.getByRole('button', { name: /вес −0,4/ });

    await user.click(strong);
    weak.focus();
    await user.keyboard('{Enter}');
    await user.click(screen.getAllByRole('button', { name: new RegExp(`^${NETWORK_TEXTS.BIAS}`) })[0] ?? document.body);

    expect(onSelect).toHaveBeenNthCalledWith(1, { kind: 'weight', edge: { layer: 0, from: 0, to: 0 } });
    expect(onSelect).toHaveBeenNthCalledWith(2, { kind: 'weight', edge: { layer: 0, from: 1, to: 0 } });
    expect(onSelect).toHaveBeenNthCalledWith(3, { kind: 'bias', neuron: { layer: 1, index: 0 } });
    expect(weak).toHaveAttribute('aria-pressed', 'true');
    expect(strong).toHaveAttribute('aria-pressed', 'false');
  });

  // Red when a selected bias is not shown on its node, or a selected weight marks nodes.
  it('T41c a selected bias target marks only its node aria-pressed; a selected weight marks no node', () => {
    const nodes = (): HTMLElement[] => screen.getAllByRole('button', { name: new RegExp(`^${NETWORK_TEXTS.BIAS}`) });
    const bias = renderGraph({ onSelect: vi.fn(), selected: { kind: 'bias', neuron: { layer: 1, index: 1 } } });

    expect(nodes().map((n) => n.getAttribute('aria-pressed'))).toEqual(['false', 'true', 'false', 'false', 'false', 'false']);
    expect(edgeButtons().every((edge) => edge.getAttribute('aria-pressed') === 'false')).toBe(true);
    bias.unmount();

    renderGraph({ onSelect: vi.fn(), selected: { kind: 'weight', edge: { layer: 0, from: 0, to: 0 } } });
    expect(nodes().every((n) => n.getAttribute('aria-pressed') === 'false')).toBe(true);
  });

  // Red when the space key and the other keys are not told apart.
  it('T41b the space key selects an edge and another key does not', async () => {
    const user = userEvent.setup();
    const onSelect = vi.fn();
    renderGraph({ onSelect });
    const edge = screen.getByRole('button', { name: /вес \+0,7/ });
    edge.focus();

    await user.keyboard('a');
    expect(onSelect).not.toHaveBeenCalled();
    await user.keyboard(' ');

    expect(onSelect).toHaveBeenCalledTimes(1);
  });

  // Red when buttons are rendered without a handler.
  it('T42 without onSelect no element has the role button', () => {
    renderGraph();

    expect(screen.queryAllByRole('button')).toHaveLength(0);
    expect(screen.getByRole('img', { name: TITLE })).toBeInTheDocument();
  });

  // Red when the hit line is as thin as the visible edge.
  it('T43 selectable edges carry a transparent hit line with stroke-width >= 44', () => {
    renderGraph({ onSelect: vi.fn() });

    edgeButtons().forEach((hit) => {
      expect(Number(hit.getAttribute('stroke-width'))).toBeGreaterThanOrEqual(44);
    });
  });

  // Red when the view is ignored: the why view must hide the weak edges and keep the chosen action.
  it("T44 view='why' shows only top contributions and «Выбрано» on the chosen action; full shows all edges, biases, activations; why without trace is full", () => {
    const trace = aTrace(arch, parameters);
    const { unmount } = renderGraph({ onSelect: vi.fn(), trace, view: 'why' });

    expect(edgeButtons()).toHaveLength(12);
    expect(screen.getAllByText(NETWORK_TEXTS.CHOSEN)).toHaveLength(1);
    expect(screen.queryByText('+0,9')).not.toBeInTheDocument();
    unmount();

    const full = renderGraph({ onSelect: vi.fn(), trace, view: 'full' });
    expect(edgeButtons()).toHaveLength(21);
    expect(screen.getAllByText('+0,9')).toHaveLength(6);
    expect(screen.getAllByRole('button', { name: new RegExp(`^${NETWORK_TEXTS.BIAS}`) })).toHaveLength(6);
    expect(screen.getAllByText(/^\d,\d$/).length).toBeGreaterThan(0);
    full.unmount();

    renderGraph({ onSelect: vi.fn(), view: 'why' });
    expect(edgeButtons()).toHaveLength(21);
    expect(screen.queryByText(NETWORK_TEXTS.CHOSEN)).not.toBeInTheDocument();
  });

  // Red when every edge is marked as changed.
  it('T45 diff marks the changed edges with before and after values; comparable=false shows the notice', () => {
    const { container, unmount } = renderGraph({ onSelect: vi.fn(), diff: aDiff() });

    expect(screen.getByText('+0,70 → +0,20')).toBeInTheDocument();
    expect(container.querySelectorAll('line[data-changed="true"]')).toHaveLength(1);
    expect(screen.queryByText(NETWORK_TEXTS.NOT_COMPARABLE)).not.toBeInTheDocument();
    unmount();

    renderGraph({ diff: aDiff({ comparable: false }) });
    expect(screen.getByRole('note')).toHaveTextContent(NETWORK_TEXTS.NOT_COMPARABLE);
  });

  // Red when a weight that did not change is marked, or the changed one loses its marker.
  it('T45b a weight with delta 0 in the diff is not marked as changed', () => {
    const { container } = renderGraph({ diff: aDiff({ weights: [{ layer: 0, to: 0, from: 0, before: 0.7, after: 0.7, delta: 0 }] }) });

    expect(container.querySelectorAll('line[data-changed="true"]')).toHaveLength(0);
    expect(screen.getByText('+0,7')).toBeInTheDocument();
  });

  // Red when every edge pulses instead of the trace edges only; or a bad shape is drawn.
  it('T46 pulse with a trace sets data-pulse on the trace edges only; mismatched parameters show «Схему сети не удалось построить»', () => {
    const trace = aTrace(arch, parameters);
    const partial = { ...trace, edges: trace.edges.slice(0, 2) };
    const { container, unmount } = renderGraph({ trace: partial, pulse: true });

    expect(container.querySelectorAll('line[data-pulse="true"]')).toHaveLength(2);
    unmount();
    const idle = renderGraph({ trace: partial, pulse: false });
    expect(idle.container.querySelectorAll('line[data-pulse="true"]')).toHaveLength(0);
    idle.unmount();

    renderGraph({ parameters: someParameters(anArchitecture([4, 2, 3])) });
    expect(screen.getByRole('alert')).toHaveTextContent(NETWORK_TEXTS.NETWORK_INVALID);
    expect(within(document.body).queryByRole('img')).not.toBeInTheDocument();
  });
});
