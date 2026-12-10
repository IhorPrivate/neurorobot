import { renderHook } from '@testing-library/react';
import { createElement, type ReactElement, type ReactNode } from 'react';
import { describe, expect, it, vi } from 'vitest';

import { WorldProvider } from '@/context/WorldContext';
import { anArchitecture, aTrace, aWorld, someParameters } from '@/test/uiKitBuilders';
import { HEADING_BASELINE } from '@/utils/networkLayout';

import { DEFAULT_GRAPH_SIZE, useNetworkGraph } from './useNetworkGraph';

const wrapper = ({ children }: { children: ReactNode }): ReactElement => createElement(WorldProvider, { world: aWorld(), children });
const ARCHITECTURES = [4, 5, 6].flatMap((inputs) => [[inputs, 3], [inputs, 2, 3], [inputs, 3, 3]]);
const WEIGHTS = (layer: number, to: number, from: number): number => ((layer + 2 * to + from) % 5) / 5 - 0.4;

describe('useNetworkGraph', () => {
  // Red when nodes are packed closer than their texts (MAX_NODE_GAP 64) or the bias sits below the circle.
  it('T64 node texts have room for every allowed architecture: headings, titles, anchors, values inside the circle, no title under the node above', () => {
    ARCHITECTURES.forEach((units) => {
      const arch = anArchitecture(units);
      const parameters = someParameters(arch, WEIGHTS);
      const { result } = renderHook(() => useNetworkGraph({ architecture: arch, parameters, title: 't', trace: aTrace(arch, parameters), onSelect: vi.fn() }), { wrapper });
      const { nodes, columns } = result.current;
      const last = units.length - 1;
      const where = units.join(',');

      columns.forEach((column) => {
        expect(column.y, where).toBe(HEADING_BASELINE);
      });
      nodes.forEach((node) => {
        const layer = Number(node.key.split('-')[0]);
        expect(node.labelY - 12, where).toBeGreaterThan(HEADING_BASELINE);
        expect(node.labelAnchor, where).toBe(layer === 0 ? 'start' : layer === last ? 'end' : 'middle');
        if (layer === 0) expect(node.labelX, where).toBe(node.x - node.r);
        if (layer === last) {
          expect(node.labelX, where).toBe(node.x + node.r);
          expect(node.labelX, where).toBeLessThanOrEqual(DEFAULT_GRAPH_SIZE.width);
        }
        if (node.activation !== null) expect(Math.abs(node.activationY - node.y) + 6, where).toBeLessThan(node.r);
        if (node.bias !== null) expect(Math.abs(node.biasY - node.y) + 6, where).toBeLessThan(node.r);
      });
      units.forEach((_count, layer) => {
        const column = nodes.filter((n) => n.key.startsWith(`${String(layer)}-`));
        column.slice(1).forEach((node, k) => {
          const above = column[k];
          if (above === undefined) return;
          const below = above.y + above.r + (layer === last ? 16 : 0);
          expect(node.labelY - 12, `${where} layer ${String(layer)}`).toBeGreaterThan(below);
        });
      });
    });
  });
});
