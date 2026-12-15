import { useMemo } from 'react';

import { useWorld } from '@/hooks/useWorld';
import type { ModelArchitecture } from '@/types';
import type { GraphSize, LayoutEdge, LayoutNode, NetworkLayout as Layout } from '@/types/network';
import { computeLayout, neuronTitle } from '@/utils/networkLayout';

/** Pixel size of the drawing area of `NetworkGraph`. */
export type NetworkLayoutSize = GraphSize;

/** One neuron of the drawing; `layer` 0 is the input layer, the label is the world title or `Н{n}`. */
export type NetworkNode = LayoutNode;

/** One connection of the drawing; `layer` is the index into `parameters.weights`. */
export type NetworkEdge = LayoutEdge;

/** Result of `useNetworkLayout`. */
export type NetworkLayout = Layout;

/**
 * Positions of neurons and connections for `NetworkGraph`, titled from the world of the session.
 *
 * @param architecture - layers of the model
 * @param size - drawing area in CSS pixels
 * @returns nodes and edges with coordinates
 */
export function useNetworkLayout(architecture: ModelArchitecture, size: NetworkLayoutSize): NetworkLayout {
  const { observationTitle, actionTitle } = useWorld();
  const { width, height } = size;
  return useMemo(
    () => computeLayout(architecture, { width, height }, neuronTitle({ observationTitle, actionTitle })),
    [architecture, width, height, observationTitle, actionTitle],
  );
}
