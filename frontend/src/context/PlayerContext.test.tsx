import { renderHook } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';

import { PlayerProvider, usePlayerContext } from './PlayerContext';

describe('PlayerContext', () => {
  it('throws from the accessor outside its provider', () => {
    // React reports the render error on the console as well; keep the test output clean.
    vi.spyOn(console, 'error').mockImplementation(() => undefined);

    expect(() => renderHook(() => usePlayerContext())).toThrow(
      'usePlayerContext must be used inside PlayerProvider',
    );
  });

  it('publishes the empty state of the skeleton inside its provider', () => {
    const { result } = renderHook(() => usePlayerContext(), { wrapper: PlayerProvider });

    expect(result.current).toMatchObject({ snapshot: null, liveAttempt: null, liveTraining: null, loading: false, error: null });
  });

  it('has a dispatch and a refresh that do nothing yet', async () => {
    const { result } = renderHook(() => usePlayerContext(), { wrapper: PlayerProvider });

    expect(() => {
      result.current.dispatch({ type: 'reset' });
    }).not.toThrow();
    await expect(result.current.refresh()).resolves.toBeUndefined();
  });
});
