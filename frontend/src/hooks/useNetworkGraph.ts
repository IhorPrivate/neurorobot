import { type KeyboardEvent, useMemo } from 'react';

import { NETWORK_TEXTS } from '@/constants/networkTexts';
import { useNetworkLayout } from '@/hooks/useNetworkLayout';
import type { DecisionTraceResponse, ModelDiffResponse } from '@/types';
import type {
  EdgeRef,
  GraphSize,
  NetworkGraphProps,
  NetworkView,
  NeuronRef,
  WeightSign,
  WeightTarget,
} from '@/types/network';
import { topContributions } from '@/utils/contribution';
import { formatPlain, formatSigned } from '@/utils/numberFormat';
import { idKey, validateParameters } from '@/utils/networkLayout';
import { edgeLabel, edgeWidth, weightSign } from '@/utils/weightStyle';

/** Default drawing area. */
export const DEFAULT_GRAPH_SIZE: GraphSize = { width: 360, height: 280 };
/** Width of the transparent hit line of a selectable edge, in viewBox units. */
export const EDGE_HIT_WIDTH = 44;
const NODE_RADIUS_SELECTABLE = 22;
const NODE_RADIUS_STATIC = 16;
const WHY_PER_NEURON = 2;

/** One edge ready to draw. */
export interface GraphEdgeView {
  key: string;
  x1: number;
  y1: number;
  x2: number;
  y2: number;
  labelX: number;
  labelY: number;
  sign: WeightSign;
  width: number;
  /** Weight with sign (`+0,7`), or `было → стало` for a changed weight of a diff. */
  label: string;
  ariaLabel: string;
  selectable: boolean;
  selected: boolean;
  pulse: boolean;
  changed: boolean;
  hitWidth: number;
  onClick: () => void;
  onKeyDown: (event: KeyboardEvent<SVGElement>) => void;
}

/** One neuron ready to draw. */
export interface GraphNodeView {
  key: string;
  x: number;
  y: number;
  r: number;
  label: string;
  /** Bias with sign; null in the input layer and outside the full view. */
  bias: string | null;
  /** Activation from the trace; null without a trace. */
  activation: string | null;
  chosen: boolean;
  chosenText: string;
  selectable: boolean;
  selected: boolean;
  ariaLabel: string;
  onClick: () => void;
  onKeyDown: (event: KeyboardEvent<SVGElement>) => void;
}

/** Heading of one layer column. */
export interface GraphColumnView {
  key: string;
  x: number;
  label: string;
}

/** View model of `NetworkGraph`. */
export interface NetworkGraphView {
  /** Why the drawing is not shown, or null. */
  invalid: string | null;
  /** Notice above the drawing (architectures differ), or null. */
  notice: string | null;
  size: GraphSize;
  viewBox: string;
  /** `group` when parts are buttons, `img` when read-only. */
  role: 'group' | 'img';
  columns: GraphColumnView[];
  edges: GraphEdgeView[];
  nodes: GraphNodeView[];
}

const SIGN_TEXT: Record<WeightSign, string> = {
  positive: NETWORK_TEXTS.SIGN_POSITIVE,
  negative: NETWORK_TEXTS.SIGN_NEGATIVE,
  neutral: NETWORK_TEXTS.SIGN_NEUTRAL,
};

function viewBoxOf(size: GraphSize): string {
  return ['0', '0', size.width, size.height].join(' ');
}

const EMPTY_VIEW = (size: GraphSize, invalid: string | null): NetworkGraphView => ({
  invalid,
  notice: null,
  size,
  viewBox: viewBoxOf(size),
  role: 'img',
  columns: [],
  edges: [],
  nodes: [],
});

function edgeKey(e: EdgeRef): string {
  return idKey(e.layer, e.from, e.to);
}

function sameTarget(a: WeightTarget | null | undefined, b: WeightTarget): boolean {
  if (a?.kind !== b.kind) return false;
  if (a.kind === 'weight' && b.kind === 'weight') return edgeKey(a.edge) === edgeKey(b.edge);
  if (a.kind === 'bias' && b.kind === 'bias') return a.neuron.layer === b.neuron.layer && a.neuron.index === b.neuron.index;
  return false;
}

function keyHandler(select: () => void): (event: KeyboardEvent<SVGElement>) => void {
  return (event) => {
    if (event.key === 'Enter' || event.key === ' ') {
      event.preventDefault();
      select();
    }
  };
}

function changedWeights(diff: ModelDiffResponse | null | undefined): Map<string, { before: number; after: number }> {
  const map = new Map<string, { before: number; after: number }>();
  if (!diff?.comparable) return map;
  for (const w of diff.weights) {
    if (w.delta !== 0) map.set(edgeKey({ layer: w.layer, from: w.from, to: w.to }), { before: w.before, after: w.after });
  }
  return map;
}

function chosenNode(trace: DecisionTraceResponse | null | undefined, layer: number, key: string | null): boolean {
  return key !== null && trace?.chosenAction === key && layer === trace.layers.length - 1;
}

/**
 * View model of `NetworkGraph`: layout, signs, labels, selection, diff and handlers.
 *
 * @param props - props of the component
 */
export function useNetworkGraph(props: NetworkGraphProps): NetworkGraphView {
  const { architecture, parameters, trace = null, diff = null, selected = null, onSelect, pulse = false } = props;
  const size = props.size ?? DEFAULT_GRAPH_SIZE;
  const layout = useNetworkLayout(architecture, size);
  const valid = validateParameters(architecture, parameters);
  const view: NetworkView = props.view === 'why' && trace ? 'why' : 'full';

  return useMemo(() => {
    if (!valid) return EMPTY_VIEW(size, NETWORK_TEXTS.NETWORK_INVALID);
    const lastLayer = architecture.layers.length - 1;
    const label = new Map(layout.nodes.map((n) => [idKey(n.layer, n.index), n.label]));
    const shown = trace && view === 'why' ? new Set(topContributions(trace, WHY_PER_NEURON).map(edgeKey)) : null;
    const traced = new Set(trace?.edges.map(edgeKey));
    const changed = changedWeights(diff);
    const select = (target: WeightTarget) => () => onSelect?.(target);

    const edges: GraphEdgeView[] = [];
    for (const e of layout.edges) {
      const key = edgeKey(e);
      if (shown && !shown.has(key)) continue;
      const weight = parameters.weights[e.layer]?.values[e.to * (parameters.weights[e.layer]?.cols ?? 0) + e.from] ?? 0;
      const sign = weightSign(weight);
      const change = changed.get(key);
      const target: WeightTarget = { kind: 'weight', edge: { layer: e.layer, from: e.from, to: e.to } };
      const choose = select(target);
      const text = edgeLabel(weight);
      edges.push({
        key,
        x1: e.x1,
        y1: e.y1,
        x2: e.x2,
        y2: e.y2,
        labelX: (e.x1 + e.x2) / 2,
        labelY: (e.y1 + e.y2) / 2,
        sign,
        width: edgeWidth(weight),
        label: change ? `${edgeLabel(change.before)} → ${edgeLabel(change.after)}` : text,
        ariaLabel: `${label.get(idKey(e.layer, e.from)) ?? ''} → ${label.get(idKey(e.layer + 1, e.to)) ?? ''}, ${NETWORK_TEXTS.WEIGHT.toLowerCase()} ${text}, ${SIGN_TEXT[sign]}`,
        selectable: onSelect !== undefined,
        selected: sameTarget(selected, target),
        pulse: pulse && traced.has(key),
        changed: change !== undefined,
        hitWidth: EDGE_HIT_WIDTH,
        onClick: choose,
        onKeyDown: keyHandler(choose),
      });
    }

    const nodes: GraphNodeView[] = layout.nodes.map((n) => {
      const bias = n.layer > 0 ? (parameters.biases[n.layer - 1]?.[n.index] ?? 0) : null;
      const neuron: NeuronRef = { layer: n.layer, index: n.index };
      const target: WeightTarget = { kind: 'bias', neuron };
      const choose = select(target);
      const traceNeuron = trace?.layers.find((l) => l.index === n.layer)?.neurons.find((x) => x.index === n.index);
      const key = traceNeuron?.key ?? null;
      const selectable = onSelect !== undefined && n.layer > 0;
      return {
        key: idKey(n.layer, n.index),
        x: n.x,
        y: n.y,
        r: selectable ? NODE_RADIUS_SELECTABLE : NODE_RADIUS_STATIC,
        label: n.label,
        bias: bias !== null && view === 'full' ? formatSigned(bias, 1) : null,
        activation: traceNeuron ? formatPlain(traceNeuron.activation, 1) : null,
        chosen: chosenNode(trace, n.layer, key),
        chosenText: NETWORK_TEXTS.CHOSEN,
        selectable,
        selected: sameTarget(selected, target),
        ariaLabel: `${NETWORK_TEXTS.BIAS} ${n.label}: ${formatSigned(bias ?? 0, 1)}`,
        onClick: choose,
        onKeyDown: keyHandler(choose),
      };
    });

    const columns: GraphColumnView[] = architecture.layers.map((_, layer) => ({
      key: String(layer),
      x: layout.nodes.find((n) => n.layer === layer)?.x ?? 0,
      label:
        layer === 0 ? NETWORK_TEXTS.LAYER_INPUT : layer === lastLayer ? NETWORK_TEXTS.LAYER_OUTPUT : NETWORK_TEXTS.LAYER_HIDDEN,
    }));

    return {
      invalid: null,
      notice: diff && !diff.comparable ? NETWORK_TEXTS.NOT_COMPARABLE : null,
      size,
      viewBox: viewBoxOf(size),
      role: onSelect ? 'group' : 'img',
      columns,
      edges,
      nodes,
    };
  }, [valid, size, architecture, layout, trace, view, diff, parameters, selected, onSelect, pulse]);
}
