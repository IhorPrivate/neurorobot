import { renderHook } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';

import { ScreenProvider, useScreenContext } from './ScreenContext';

describe('ScreenContext', () => {
  it('throws from the accessor outside its provider', () => {
    // React reports the render error on the console as well; keep the test output clean.
    vi.spyOn(console, 'error').mockImplementation(() => undefined);

    expect(() => renderHook(() => useScreenContext())).toThrow(
      'useScreenContext must be used inside ScreenProvider',
    );
  });

  it('publishes the empty state of the skeleton inside its provider', () => {
    const { result } = renderHook(() => useScreenContext(), { wrapper: ScreenProvider });

    expect(result.current).toMatchObject({ screen: null, leaderboard: null, authorised: false, error: null });
  });
});
