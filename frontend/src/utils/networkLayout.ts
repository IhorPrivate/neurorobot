import { NETWORK_TEXTS } from '@/constants/networkTexts';
import type { ModelArchitecture, ModelParameters } from '@/types';
import type { GraphSize, LayoutEdge, LayoutNode, NetworkLayout } from '@/types/network';

/**
 * Stable key of an id made of numbers, `3-0-1`.
 *
 * @param parts - the numbers of the id
 */
export function idKey(...parts: number[]): string {
  return parts.join('-');
}

const MARGIN = 32;
const MAX_NODE_GAP = 80;
/** Band above the nodes for the column headings (baseline at `HEADING_BASELINE`). */
export const HEADING_BAND = 20;
export const HEADING_BASELINE = 14;
/** One line of node text (title above a node, «Выбрано» below an output node). */
export const TEXT_LINE = 14;
/** Radius of an input neuron (never selectable; holds only the activation). */
export const INPUT_RADIUS = 12;
/** Radius of a hidden or output neuron that can be tapped (44 px target). */
export const SELECTABLE_RADIUS = 22;
/** Radius of a read-only hidden or output neuron (room for activation and bias inside). */
export const STATIC_RADIUS = 20;

/** Titles of the world for the input and output neurons. */
export interface NeuronTitles {
  observationTitle: (key: string) => string;
  actionTitle: (key: string) => string;
}

/** Title of a neuron: the world title of an observation or an action, `Н{n}` for a hidden one. */
export type NeuronTitle = (layer: number, index: number, key: string | null) => string;

/**
 * Key of a neuron: the observation key (input layer), the action key (output layer) or null.
 *
 * @param architecture - the model architecture
 * @param layer - index into `architecture.layers`
 * @param index - neuron index in its layer
 */
export function neuronKey(architecture: ModelArchitecture, layer: number, index: number): string | null {
  if (layer === 0) return architecture.observationKeys[index] ?? null;
  if (layer === architecture.layers.length - 1) return architecture.actionKeys[index] ?? null;
  return null;
}

/**
 * Builds the title callback of `computeLayout` from the titles of the world.
 *
 * @param titles - lookups of the world
 */
export function neuronTitle(titles: NeuronTitles): NeuronTitle {
  return (layer, index, key) => {
    if (key === null) return NETWORK_TEXTS.HIDDEN_NEURON.replace('{n}', String(index + 1));
    return layer === 0 ? titles.observationTitle(key) : titles.actionTitle(key);
  };
}

/**
 * Positions neurons in evenly spaced columns, centred per column below the heading band, with a
 * text line above every node for its title and, in the output column, one below for «Выбрано»;
 * edges in the order `layer, to, from` (`values[to * cols + from]`).
 *
 * @param architecture - layers of the model
 * @param size - drawing area
 * @param title - label of a neuron
 */
export function computeLayout(architecture: ModelArchitecture, size: GraphSize, title: NeuronTitle): NetworkLayout {
  const layers = architecture.layers;
  // Column gaps grow with the square root of the edges between two columns, so the denser fan gets more room.
  const weights = layers.slice(1).map((spec, k) => Math.sqrt((layers[k]?.units ?? 0) * spec.units));
  const total = weights.reduce((sum, w) => sum + w, 0);
  const columnX: number[] = [MARGIN];
  weights.forEach((w, k) => columnX.push((columnX[k] ?? MARGIN) + (total > 0 ? ((size.width - 2 * MARGIN) * w) / total : 0)));
  const nodes: LayoutNode[] = [];

  layers.forEach((spec, layer) => {
    const x = layers.length > 1 ? (columnX[layer] ?? MARGIN) : size.width / 2;
    const r = layer === 0 ? INPUT_RADIUS : SELECTABLE_RADIUS;
    const top = HEADING_BAND + TEXT_LINE + r;
    const bottom = size.height - r - (layer === layers.length - 1 ? TEXT_LINE + 2 : 4);
    const gap = spec.units > 1 ? Math.min(MAX_NODE_GAP, (bottom - top) / (spec.units - 1)) : 0;
    for (let index = 0; index < spec.units; index += 1) {
      const y = (top + bottom) / 2 + (index - (spec.units - 1) / 2) * gap;
      nodes.push({ layer, index, x, y, label: title(layer, index, neuronKey(architecture, layer, index)) });
    }
  });

  const at = new Map(nodes.map((node) => [idKey(node.layer, node.index), node]));
  const edges: LayoutEdge[] = [];
  for (let layer = 0; layer < layers.length - 1; layer += 1) {
    const sources = layers[layer]?.units ?? 0;
    const targets = layers[layer + 1]?.units ?? 0;
    for (let to = 0; to < targets; to += 1) {
      for (let from = 0; from < sources; from += 1) {
        const a = at.get(idKey(layer, from));
        const b = at.get(idKey(layer + 1, to));
        if (a && b) edges.push({ layer, from, to, x1: a.x, y1: a.y, x2: b.x, y2: b.y });
      }
    }
  }
  return { nodes, edges };
}

/**
 * True when the parameters have exactly the shapes the architecture needs and hold finite numbers.
 *
 * @param architecture - layers of the model
 * @param parameters - weights and biases
 */
export function validateParameters(architecture: ModelArchitecture, parameters: ModelParameters): boolean {
  const layers = architecture.layers;
  if (layers.length < 2) return false;
  if (parameters.weights.length !== layers.length - 1 || parameters.biases.length !== layers.length - 1) return false;
  return parameters.weights.every((tensor, k) => {
    const cols = layers[k]?.units;
    const rows = layers[k + 1]?.units;
    const biases = parameters.biases[k];
    return (
      tensor.cols === cols &&
      tensor.rows === rows &&
      tensor.values.length === tensor.rows * tensor.cols &&
      tensor.values.every(Number.isFinite) &&
      biases?.length === rows &&
      biases.every(Number.isFinite)
    );
  });
}
