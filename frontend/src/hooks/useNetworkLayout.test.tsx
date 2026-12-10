import { renderHook } from '@testing-library/react';
import type { ReactElement, ReactNode } from 'react';
import { describe, expect, it } from 'vitest';

import { WorldProvider } from '@/context/WorldContext';
import { anArchitecture, aWorld } from '@/test/uiKitBuilders';

import { useNetworkLayout } from './useNetworkLayout';

const world = aWorld();
const wrapper = ({ children }: { children: ReactNode }): ReactElement => <WorldProvider world={world}>{children}</WorldProvider>;
const arch = anArchitecture([4, 3, 3]);

describe('useNetworkLayout', () => {
  // Red when the memo deps are dropped, so the layout is a new object on every render.
  it('T36 useNetworkLayout labels inputs with world titles and returns the same object for equal inputs', () => {
    const { result, rerender } = renderHook(({ size }) => useNetworkLayout(arch, size), {
      wrapper,
      initialProps: { size: { width: 360, height: 280 } },
    });
    const first = result.current;

    rerender({ size: { width: 360, height: 280 } });

    expect(result.current).toBe(first);
    expect(first.nodes.filter((n) => n.layer === 0).map((n) => n.label)).toEqual(['Датчик 1', 'Датчик 2', 'Датчик 3', 'Датчик 4']);
    expect(first.nodes.filter((n) => n.layer === 2).map((n) => n.label)).toEqual(['Ход 1', 'Ход 2', 'Ход 3']);
    rerender({ size: { width: 400, height: 280 } });
    expect(result.current).not.toBe(first);
  });
});
