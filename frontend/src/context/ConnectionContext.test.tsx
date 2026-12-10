import { renderHook } from '@testing-library/react';
import type { ReactElement, ReactNode } from 'react';
import { describe, expect, it, vi } from 'vitest';

import { type ConnectionContextValue, ConnectionProvider, useConnectionContext } from './ConnectionContext';

describe('ConnectionContext', () => {
  it('throws from the accessor outside its provider', () => {
    // React reports the render error on the console as well; keep the test output clean.
    vi.spyOn(console, 'error').mockImplementation(() => undefined);

    expect(() => renderHook(() => useConnectionContext())).toThrow(
      'useConnectionContext must be used inside ConnectionProvider',
    );
  });

  it('publishes the empty state of the skeleton inside its provider', () => {
    const { result } = renderHook(() => useConnectionContext(), { wrapper: ConnectionProvider });

    expect(result.current).toMatchObject({ status: 'idle', syncing: false, lastSyncAt: null });
  });

  it('publishes the value it is given', () => {
    const value: ConnectionContextValue = { status: 'online', syncing: true, lastSyncAt: '2026-12-10T09:00:00Z', resync: () => Promise.resolve() };
    const wrapper = ({ children }: { children: ReactNode }): ReactElement => (
      <ConnectionProvider value={value}>{children}</ConnectionProvider>
    );

    const { result } = renderHook(() => useConnectionContext(), { wrapper });

    expect(result.current).toBe(value);
  });

  it('has a resync that does nothing yet', async () => {
    const { result } = renderHook(() => useConnectionContext(), { wrapper: ConnectionProvider });

    await expect(result.current.resync()).resolves.toBeUndefined();
  });
});
