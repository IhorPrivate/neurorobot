import { renderHook } from '@testing-library/react';
import { describe, expect, it } from 'vitest';

import { aDashboard, aSessionOf } from '@/test/adminBuilders';
import { adminWrapper, anAdminContext } from '@/test/renderAdmin';
import { aBoard } from '@/test/uiKitBuilders';

import { useAdminLeaderboard } from './useAdminLeaderboard';

describe('useAdminLeaderboard', () => {
  // Red when the final flag is read from the session (`!preliminary`) instead of the leaderboard.
  it('T35 takes the board from the dashboard; its final flag is the board\'s, not the session\'s', () => {
    const board = aBoard({ final: false, preliminary: true });
    const context = anAdminContext({ dashboard: aDashboard({ session: aSessionOf(9, { status: 'FINISHED' }), leaderboard: board }) });
    const { result } = renderHook(() => useAdminLeaderboard(), { wrapper: adminWrapper({ context }) });

    expect(result.current).toMatchObject({ kind: 'ready', board });
    if (result.current.kind === 'ready') expect(result.current.board.final).toBe(false);
  });

  it('T35b has no board without a session, and shows loading while the dashboard loads', () => {
    const none = renderHook(() => useAdminLeaderboard(), { wrapper: adminWrapper({ context: anAdminContext({ dashboard: null }) }) });
    expect(none.result.current).toMatchObject({ kind: 'none', homePath: '/admin' });
    const loading = renderHook(() => useAdminLeaderboard(), { wrapper: adminWrapper({ context: anAdminContext({ dashboard: null, loading: true }) }) });
    expect(loading.result.current.kind).toBe('loading');
  });
});
