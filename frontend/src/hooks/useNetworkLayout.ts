import { FEATURE } from '@/constants/features';
import type { ModelArchitecture } from '@/types';
import { notImplemented } from '@/utils/notImplemented';

/** Pixel size of the drawing area of `NetworkGraph`. */
export interface NetworkLayoutSize {
  width: number;
  height: number;
}

/** One neuron of the drawing. */
export interface NetworkNode {
  /** Index of the layer, 0 is the input layer. */
  layer: number;
  /** Index of the neuron in its layer. */
  index: number;
  x: number;
  y: number;
  /** Observation or action title for input and output neurons, a short name otherwise. */
  label: string;
}

/** One connection of the drawing. */
export interface NetworkEdge {
  /** Index of the source layer (index into `parameters.weights`). */
  layer: number;
  /** Neuron index in the source layer. */
  from: number;
  /** Neuron index in the target layer. */
  to: number;
  x1: number;
  y1: number;
  x2: number;
  y2: number;
}

/** Result of `useNetworkLayout`. */
export interface NetworkLayout {
  nodes: NetworkNode[];
  edges: NetworkEdge[];
}

/**
 * Positions of neurons and connections for `NetworkGraph`.
 *
 * @param architecture - layers of the model
 * @param size - drawing area in CSS pixels
 * @returns nodes and edges with coordinates
 * @throws Error not implemented in the skeleton: feature/05-ui-kit
 */
export function useNetworkLayout(architecture: ModelArchitecture, size: NetworkLayoutSize): NetworkLayout {
  return notImplemented(FEATURE.UI_KIT, architecture, size);
}
