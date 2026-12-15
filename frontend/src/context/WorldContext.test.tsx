import { renderHook } from '@testing-library/react';
import type { ReactElement, ReactNode } from 'react';
import { describe, expect, it, vi } from 'vitest';

import { type WorldContextValue, WorldProvider, useWorldContext } from './WorldContext';

describe('WorldContext', () => {
  it('throws from the accessor outside its provider', () => {
    // React reports the render error on the console as well; keep the test output clean.
    vi.spyOn(console, 'error').mockImplementation(() => undefined);

    expect(() => renderHook(() => useWorldContext())).toThrow(
      'useWorldContext must be used inside WorldProvider',
    );
  });

  it('publishes the empty state of the skeleton inside its provider', () => {
    const { result } = renderHook(() => useWorldContext(), { wrapper: WorldProvider });

    expect(result.current).toMatchObject({ world: null });
  });

  it('publishes the value it is given', () => {
    const value: WorldContextValue = { world: null, level: () => null, observationTitle: () => 'Wall ahead', actionTitle: (key) => key };
    const wrapper = ({ children }: { children: ReactNode }): ReactElement => (
      <WorldProvider value={value}>{children}</WorldProvider>
    );

    const { result } = renderHook(() => useWorldContext(), { wrapper });

    expect(result.current).toBe(value);
  });

  it('answers lookups of the empty world: no level, a key is its own title', () => {
    const { result } = renderHook(() => useWorldContext(), { wrapper: WorldProvider });

    expect(result.current.level(1)).toBeNull();
    expect(result.current.observationTitle('wall_ahead')).toBe('wall_ahead');
    expect(result.current.actionTitle('FORWARD')).toBe('FORWARD');
  });
});
