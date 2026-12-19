import { renderHook } from '@testing-library/react';
import type { ReactElement, ReactNode } from 'react';
import { describe, expect, it, vi } from 'vitest';

import { WorldProvider } from '@/context/WorldContext';
import { aWorld } from '@/test/uiKitBuilders';
import type { WorldViewDto } from '@/types';

import { useWorld } from './useWorld';

const providerOf =
  (world: WorldViewDto | null) =>
  ({ children }: { children: ReactNode }): ReactElement => <WorldProvider world={world}>{children}</WorldProvider>;

describe('useWorld', () => {
  // Red when a default object is returned outside the provider instead of throwing.
  it('T34b useWorld throws outside its provider', () => {
    vi.spyOn(console, 'error').mockImplementation(() => undefined);

    expect(() => renderHook(() => useWorld())).toThrow('useWorldContext must be used inside WorldProvider');
  });

  // Red when an unknown key gets an empty title instead of the key itself.
  it('T35 useWorld: titles from WorldViewDto, the key when unknown or world=null; level(2) found, level(3) null', () => {
    const { result } = renderHook(() => useWorld(), { wrapper: providerOf(aWorld()) });

    expect(result.current.observationTitle('obs1')).toBe('Датчик 2');
    expect(result.current.actionTitle('act2')).toBe('Хід 3');
    expect(result.current.observationTitle('unknown')).toBe('unknown');
    expect(result.current.actionTitle('unknown')).toBe('unknown');
    expect(result.current.level(2)?.stageNo).toBe(2);
    expect(result.current.level(3)).toBeNull();

    const { result: empty } = renderHook(() => useWorld(), { wrapper: providerOf(null) });
    expect(empty.current.observationTitle('obs1')).toBe('obs1');
    expect(empty.current.level(1)).toBeNull();
  });
});
