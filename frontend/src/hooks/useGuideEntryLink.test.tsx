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

  // Red when `lang` stays in `from`: a pupil who switched the language inside the guide would be sent back in the old one (the reload carries `?lang=`).
  it('P25 at /player/join?code=ABCD23&lang=uk state.from has no lang and keeps the other parameters; a url with only lang gives the bare path', () => {
    const at = (entry: string) => ({ children }: { children: ReactNode }) => <MemoryRouter initialEntries={[entry]}>{children}</MemoryRouter>;

    const first = renderHook(() => useGuideEntryLink(), { wrapper: at('/player/join?code=ABCD23&lang=uk') });
    expect(first.result.current.state).toEqual({ from: '/player/join?code=ABCD23' });

    const second = renderHook(() => useGuideEntryLink(), { wrapper: at('/player/play?lang=en') });
    expect(second.result.current.state).toEqual({ from: '/player/play' });
  });
});
