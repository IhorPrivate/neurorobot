import { renderHook } from '@testing-library/react';
import { describe, expect, it } from 'vitest';

import { aScene } from '@/test/uiKitBuilders';

import { useGridScene } from './useGridScene';

describe('useGridScene', () => {
  // Red when an invalid scene is returned as it is instead of null.
  it('T39b useGridScene returns null for an invalid scene and the scene for a valid one', () => {
    const { result: bad } = renderHook(() => useGridScene({ width: 3 }));
    const { result: good } = renderHook(() => useGridScene(aScene()));

    expect(bad.current).toBeNull();
    expect(good.current).toEqual(aScene());
  });
});
