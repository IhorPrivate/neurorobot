import { type KeyboardEvent, type MouseEvent, useMemo } from 'react';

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
import { type Box, centredBox, pickTarget, placeLabels, textWidth, TEXT_BOX_HEIGHT } from '@/utils/graphGeometry';
import {
  HEADING_BASELINE,
  idKey,
  INPUT_RADIUS,
  SELECTABLE_RADIUS,
  STATIC_RADIUS,
  TEXT_LINE,
  validateParameters,
} from '@/utils/networkLayout';
import { edgeLabel, edgeWidth, weightSign } from '@/utils/weightStyle';

/** Default drawing area. */
export const DEFAULT_GRAPH_SIZE: GraphSize = { width: 360, height: 280 };
/** Width of the transparent hit line of a selectable edge, in viewBox units (focus and keyboard; taps are picked by geometry). */
export const EDGE_HIT_WIDTH = 44;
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
  /** Key a tap resolves to (`data-target`). */
  target: string;
  onKeyDown: (event: KeyboardEvent<SVGElement>) => void;
}

/** One neuron ready to draw. */
export interface GraphNodeView {
  key: string;
  x: number;
  y: number;
  r: number;
  label: string;
  /** Title position: above the node, left-aligned in the input column, right-aligned in the output column. */
  labelX: number;
  labelY: number;
  labelAnchor: 'start' | 'middle' | 'end';
  /** Centre lines of the activation and the bias inside the circle. */
  activationY: number;
  biasY: number;
  /** Baseline of «Выбрано» below the circle. */
  chosenY: number;
  /** Bias with sign; null in the input layer and outside the full view. */
  bias: string | null;
  /** Activation from the trace; null without a trace. */
  activation: string | null;
  chosen: boolean;
  chosenText: string;
  /** The bias differs in the diff (`data-changed`); before and after are in `ariaLabel`. */
  changed: boolean;
  selectable: boolean;
  selected: boolean;
  ariaLabel: string;
  /** Key a tap resolves to (`data-target`). */
  target: string;
  onKeyDown: (event: KeyboardEvent<SVGElement>) => void;
}

/** Heading of one layer column. */
export interface GraphColumnView {
  key: string;
  x: number;
  y: number;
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
  /** Click handler of the drawing: selects the node, label or nearest edge under the pointer; null when read-only. */
  onPointerSelect: ((event: MouseEvent<SVGSVGElement>) => void) | null;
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
  onPointerSelect: null,
});

/** Box of a text drawn from `x` with an SVG text anchor, centred on `y`. */
function anchoredBox(x: number, y: number, width: number, anchor: 'start' | 'middle' | 'end'): Box {
  const left = anchor === 'start' ? x : anchor === 'end' ? x - width : x - width / 2;
  return { x: left, y: y - TEXT_BOX_HEIGHT / 2, width, height: TEXT_BOX_HEIGHT };
}

/** The element a click landed on, as a tap key (`data-target`), for environments without layout. */
function targetOf(event: MouseEvent<SVGSVGElement>): string | null {
  return event.target instanceof Element ? (event.target.closest('[data-target]')?.getAttribute('data-target') ?? null) : null;
}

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

function changedBiases(diff: ModelDiffResponse | null | undefined): Map<string, { before: number; after: number }> {
  const map = new Map<string, { before: number; after: number }>();
  if (!diff?.comparable) return map;
  // `BiasDiffDto.layer` indexes `parameters.biases`: the neuron's layer minus one.
  for (const b of diff.biases) {
    if (b.delta !== 0) map.set(idKey(b.layer + 1, b.index), { before: b.before, after: b.after });
  }
  return map;
}

/** `, было → стало +0,70 → +0,20` for the accessible name of a changed weight or bias. */
function changeText(change: { before: number; after: number } | undefined): string {
  return change ? `, ${NETWORK_TEXTS.BEFORE_AFTER.toLowerCase()} ${formatSigned(change.before, 2)} → ${formatSigned(change.after, 2)}` : '';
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
    // Only edges that carried a signal pulse (spec 5.2: no animation overload).
    const traced = new Set(trace?.edges.filter((e) => e.contribution !== 0).map(edgeKey));
    const changed = changedWeights(diff);
    const changedBias = changedBiases(diff);
    const select = (target: WeightTarget) => () => onSelect?.(target);
    const targets = new Map<string, () => void>();

    const nodes: GraphNodeView[] = layout.nodes.map((n) => {
      const bias = n.layer > 0 ? (parameters.biases[n.layer - 1]?.[n.index] ?? 0) : null;
      const neuron: NeuronRef = { layer: n.layer, index: n.index };
      const target: WeightTarget = { kind: 'bias', neuron };
      const traceNeuron = trace?.layers.find((l) => l.index === n.layer)?.neurons.find((x) => x.index === n.index);
      const key = traceNeuron?.key ?? null;
      const selectable = onSelect !== undefined && n.layer > 0;
      const r = n.layer === 0 ? INPUT_RADIUS : selectable ? SELECTABLE_RADIUS : STATIC_RADIUS;
      const biasText = bias !== null && view === 'full' ? formatSigned(bias, 1) : null;
      const activation = traceNeuron ? formatPlain(traceNeuron.activation, 1) : null;
      const both = biasText !== null && activation !== null;
      const labelAnchor = n.layer === 0 ? 'start' : n.layer === lastLayer ? 'end' : 'middle';
      const nodeKey = idKey(n.layer, n.index);
      const biasChange = changedBias.get(nodeKey);
      targets.set(`n:${nodeKey}`, select(target));
      return {
        key: nodeKey,
        x: n.x,
        y: n.y,
        r,
        label: n.label,
        labelX: labelAnchor === 'start' ? n.x - r : labelAnchor === 'end' ? n.x + r : n.x,
        labelY: n.y - r - 4,
        labelAnchor,
        activationY: both ? n.y - 7 : n.y,
        biasY: both ? n.y + 8 : n.y,
        chosenY: n.y + r + 12,
        bias: biasText,
        activation,
        chosen: chosenNode(trace, n.layer, key),
        chosenText: NETWORK_TEXTS.CHOSEN,
        selectable,
        selected: sameTarget(selected, target),
        changed: biasChange !== undefined,
        ariaLabel: `${NETWORK_TEXTS.BIAS} ${n.label}: ${formatSigned(bias ?? 0, 1)}${changeText(biasChange)}`,
        target: `n:${nodeKey}`,
        onKeyDown: keyHandler(select(target)),
      };
    });

    const columns: GraphColumnView[] = architecture.layers.map((_, layer) => ({
      key: String(layer),
      x: layout.nodes.find((n) => n.layer === layer)?.x ?? 0,
      y: HEADING_BASELINE,
      label:
        layer === 0 ? NETWORK_TEXTS.LAYER_INPUT : layer === lastLayer ? NETWORK_TEXTS.LAYER_OUTPUT : NETWORK_TEXTS.LAYER_HIDDEN,
    }));

    // Labels avoid the nodes, their titles and «Выбрано», and the column headings.
    const obstacles: Box[] = [
      ...nodes.map((n) => ({ x: n.x - n.r - 2, y: n.y - n.r - 2, width: 2 * n.r + 4, height: 2 * n.r + 4 })),
      ...nodes.map((n) => anchoredBox(n.labelX, n.labelY - TEXT_LINE / 2 + 3, textWidth(n.label), n.labelAnchor)),
      ...nodes.filter((n) => n.chosen).map((n) => centredBox(n.x, n.chosenY - 4, textWidth(n.chosenText))),
      ...columns.map((c) => centredBox(c.x, c.y - 4, textWidth(c.label))),
    ];

    const drawn = layout.edges.filter((e) => !shown || shown.has(edgeKey(e)));
    const texts = drawn.map((e) => {
      const weight = parameters.weights[e.layer]?.values[e.to * (parameters.weights[e.layer]?.cols ?? 0) + e.from] ?? 0;
      const change = changed.get(edgeKey(e));
      return { weight, change, text: change ? `${formatSigned(change.before, 2)} → ${formatSigned(change.after, 2)}` : edgeLabel(weight) };
    });
    let spots = placeLabels(drawn, texts.map((t) => textWidth(t.text)), obstacles, size);
    // A `before → after` label that finds no free place keeps only the new value (2 decimals);
    // both values stay in its accessible name.
    const shortened = (t: (typeof texts)[number]): string | null => (t.change ? formatSigned(t.change.after, 2) : null);
    for (let round = 0; round < 3; round += 1) {
      const crowded = texts.filter((t, i) => spots[i]?.clear === false && shortened(t) !== null && t.text !== shortened(t));
      if (crowded.length === 0) break;
      crowded.forEach((t) => {
        t.text = shortened(t) ?? t.text;
      });
      spots = placeLabels(drawn, texts.map((t) => textWidth(t.text)), obstacles, size);
    }

    const edges: GraphEdgeView[] = drawn.map((e, index) => {
      const key = edgeKey(e);
      const { weight, change, text } = texts[index] ?? { weight: 0, change: undefined, text: '' };
      const sign = weightSign(weight);
      const target: WeightTarget = { kind: 'weight', edge: { layer: e.layer, from: e.from, to: e.to } };
      const spot = spots[index] ?? { x: 0, y: 0 };
      targets.set(`e:${key}`, select(target));
      return {
        key,
        x1: e.x1,
        y1: e.y1,
        x2: e.x2,
        y2: e.y2,
        labelX: spot.x,
        labelY: spot.y,
        sign,
        width: edgeWidth(weight),
        label: text,
        ariaLabel: `${label.get(idKey(e.layer, e.from)) ?? ''} → ${label.get(idKey(e.layer + 1, e.to)) ?? ''}, ${NETWORK_TEXTS.WEIGHT.toLowerCase()} ${edgeLabel(weight)}, ${SIGN_TEXT[sign]}${changeText(change)}`,
        selectable: onSelect !== undefined,
        selected: sameTarget(selected, target),
        pulse: pulse && traced.has(key),
        changed: change !== undefined,
        hitWidth: EDGE_HIT_WIDTH,
        target: `e:${key}`,
        onKeyDown: keyHandler(select(target)),
      };
    });

    const pickNodes = nodes.filter((n) => n.selectable).map((n) => ({ key: n.target, x: n.x, y: n.y, r: n.r }));
    const pickEdges = edges.map((e) => ({
      key: e.target,
      segment: e,
      label: centredBox(e.labelX, e.labelY, textWidth(e.label)),
    }));
    const onPointerSelect = (event: MouseEvent<SVGSVGElement>): void => {
      const svg = event.currentTarget;
      const matrix = typeof svg.getScreenCTM === 'function' ? svg.getScreenCTM() : null;
      let key: string | null;
      if (matrix === null) key = targetOf(event);
      else {
        const point = new DOMPoint(event.clientX, event.clientY).matrixTransform(matrix.inverse());
        key = pickTarget(point.x, point.y, pickNodes, pickEdges);
      }
      if (key !== null) targets.get(key)?.();
    };

    return {
      invalid: null,
      notice: diff && !diff.comparable ? NETWORK_TEXTS.NOT_COMPARABLE : null,
      size,
      viewBox: viewBoxOf(size),
      role: onSelect ? 'group' : 'img',
      columns,
      edges,
      nodes,
      onPointerSelect: onSelect ? onPointerSelect : null,
    };
  }, [valid, size, architecture, layout, trace, view, diff, parameters, selected, onSelect, pulse]);
}
