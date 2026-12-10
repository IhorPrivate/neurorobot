import { renderHook } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';

import { AdminProvider, useAdminContext } from './AdminContext';

describe('AdminContext', () => {
  it('throws from the accessor outside its provider', () => {
    // React reports the render error on the console as well; keep the test output clean.
    vi.spyOn(console, 'error').mockImplementation(() => undefined);

    expect(() => renderHook(() => useAdminContext())).toThrow(
      'useAdminContext must be used inside AdminProvider',
    );
  });

  it('publishes the empty state of the skeleton inside its provider', () => {
    const { result } = renderHook(() => useAdminContext(), { wrapper: AdminProvider });

    expect(result.current).toMatchObject({ admin: null, dashboard: null, loading: false, error: null });
  });

  it('has a dispatch and a refresh that do nothing yet', async () => {
    const { result } = renderHook(() => useAdminContext(), { wrapper: AdminProvider });

    expect(() => {
      result.current.dispatch({ type: 'reset' });
    }).not.toThrow();
    await expect(result.current.refresh()).resolves.toBeUndefined();
  });
});
