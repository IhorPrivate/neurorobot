import { renderHook } from '@testing-library/react';
import type { ReactNode } from 'react';
import { MemoryRouter } from 'react-router';
import { describe, expect, it } from 'vitest';

import { useGuideEntryLink } from './useGuideEntryLink';

describe('useGuideEntryLink', () => {
  // Red when `search` is left out: the pupil would come back to the join page without the lesson code.
  it('D15 at /player/join?code=ABC234 state.from holds the path with the query', () => {
    const wrapper = ({ children }: { children: ReactNode }) => <MemoryRouter initialEntries={['/player/join?code=ABC234']}>{children}</MemoryRouter>;

    const { result } = renderHook(() => useGuideEntryLink(), { wrapper });

    expect(result.current.state).toEqual({ from: '/player/join?code=ABC234' });
  });
});
