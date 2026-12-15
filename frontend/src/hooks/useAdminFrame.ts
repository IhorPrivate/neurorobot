import { useEffect, useRef } from 'react';
import { useLocation } from 'react-router';

import { SOCKET_FALLBACK_MS } from '@/constants/admin';
import { ADMIN_TEXTS } from '@/constants/adminTexts';
import { ROUTES } from '@/constants/routes';
import { useAdminContext } from '@/context/AdminContext';
import { useAdminScope } from '@/context/AdminScopeContext';
import { useConnectionStatus } from '@/hooks/useConnectionStatus';
import { getAdminMe } from '@/services/authService';
import { isApiProblem } from '@/services/httpClient';
import type { ConnectionBannerProps } from '@/types/network';
import { isUnauthorised, problemText } from '@/utils/adminProblems';

/** One link of the header. */
export interface AdminNavLink {
  to: string;
  label: string;
  /** True for the link of the home page, which must match exactly. */
  end: boolean;
}

/** Result of `useAdminFrame`. */
export interface UseAdminFrameResult {
  /** The teacher is not logged in any more: render a redirect to the login page. */
  unauthorised: boolean;
  /** Where the redirect goes and what it remembers (`location.state.from`). */
  loginRedirect: { to: string; from: string };
  username: string;
  links: readonly AdminNavLink[];
  banner: ConnectionBannerProps;
  onLogout: () => void;
  /** Why the last logout failed (not a 401), as text; null otherwise. */
  logoutError: string | null;
}

const LINKS: readonly AdminNavLink[] = [
  { to: ROUTES.ADMIN, label: ADMIN_TEXTS.FRAME.SESSION, end: true },
  { to: ROUTES.ADMIN_LEADERBOARD, label: ADMIN_TEXTS.FRAME.LEADERBOARD, end: false },
];

/**
 * State of the frame of the guarded tree: the redirect after a later 401, the header, the
 * connection banner, one fallback dashboard load `SOCKET_FALLBACK_MS` after mount when a
 * session is set, no dashboard has arrived and the socket is not online, and one `GET /admin/me`
 * each time the socket turns to reconnecting.
 *
 * @param logout - ends the session of the teacher (the gate's `logout`)
 * @param authError - the gate's error; with a teacher logged in it is the error of a failed logout
 */
export function useAdminFrame(logout: () => Promise<void>, authError: unknown = null): UseAdminFrameResult {
  const { admin, dashboard, refresh, dispatch } = useAdminContext();
  const { sessions, sessionId } = useAdminScope();
  const { status, syncing, resync } = useConnectionStatus();
  const location = useLocation();

  const latest = useRef({ dashboard, status, refresh });
  useEffect(() => {
    latest.current = { dashboard, status, refresh };
  });
  useEffect(() => {
    if (sessionId === null) return;
    const timer = setTimeout(() => {
      const { dashboard: held, status: current, refresh: load } = latest.current;
      if (held === null && current !== 'online') void load();
    }, SOCKET_FALLBACK_MS);
    return () => {
      clearTimeout(timer);
    };
  }, [sessionId]);
  // A socket refused for revoked tokens looks like any lost socket to the browser: GET /admin/me
  // decides, and its 401 takes the sign-out path of every other refused call. A call without an
  // answer (network) is asked again every SOCKET_FALLBACK_MS while the status stays reconnecting.
  useEffect(() => {
    if (status !== 'reconnecting') return;
    let stopped = false;
    let timer: ReturnType<typeof setTimeout> | undefined;
    const check = (): void => {
      getAdminMe().catch((failure: unknown) => {
        if (isUnauthorised(failure)) dispatch({ type: 'me/loaded', admin: null });
        else if (!stopped && !isApiProblem(failure)) timer = setTimeout(check, SOCKET_FALLBACK_MS);
      });
    };
    check();
    return () => {
      stopped = true;
      clearTimeout(timer);
    };
  }, [status, dispatch]);

  return {
    unauthorised: admin === null || isUnauthorised(sessions.error),
    loginRedirect: { to: ROUTES.ADMIN_LOGIN, from: location.pathname },
    username: admin?.username ?? '',
    links: LINKS,
    banner: { status, syncing, onRetry: () => void resync() },
    onLogout: () => void logout(),
    logoutError: authError === null ? null : problemText(authError),
  };
}
