import { renderHook } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';

import { useConnectionStatus } from './useConnectionStatus';

describe('useConnectionStatus', () => {
  // Red when a default object is returned outside the provider instead of throwing.
  it('T34a useConnectionStatus throws outside its provider', () => {
    vi.spyOn(console, 'error').mockImplementation(() => undefined);

    expect(() => renderHook(() => useConnectionStatus())).toThrow('useConnectionContext must be used inside ConnectionProvider');
  });
});
