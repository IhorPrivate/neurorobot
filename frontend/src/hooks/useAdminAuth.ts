import { useCallback, useEffect, useState } from 'react';

import { adminLogin, adminLogout, getAdminMe, toApiProblem } from '@/services/authService';
import type { ApiProblem } from '@/services/httpClient';
import type { AdminMeResponse } from '@/types';
import { isUnauthorised } from '@/utils/adminProblems';

/** Result of `useAdminAuth`. */
export interface UseAdminAuthResult {
  /** The logged-in teacher, or null. */
  admin: AdminMeResponse | null;
  login: (username: string, password: string) => Promise<void>;
  logout: () => Promise<void>;
  /** True until the first identity check has answered. */
  checking: boolean;
  error: ApiProblem | null;
}

/**
 * Teacher identity, login and logout. `getAdminMe` runs on mount: 200 is the teacher, 401 is none
 * (no error), anything else is `error`.
 *
 * @returns the teacher, the commands and the request state
 */
export function useAdminAuth(): UseAdminAuthResult {
  const [admin, setAdmin] = useState<AdminMeResponse | null>(null);
  const [checking, setChecking] = useState(true);
  const [error, setError] = useState<ApiProblem | null>(null);

  useEffect(() => {
    let current = true;
    getAdminMe().then(
      (me) => {
        if (!current) return;
        setAdmin(me);
        setChecking(false);
      },
      (failure: unknown) => {
        if (!current) return;
        if (!isUnauthorised(failure)) setError(toApiProblem(failure));
        setChecking(false);
      },
    );
    return () => {
      current = false;
    };
  }, []);

  const login = useCallback(async (username: string, password: string): Promise<void> => {
    setError(null);
    try {
      setAdmin(await adminLogin({ username, password }));
    } catch (failure) {
      setError(toApiProblem(failure));
    }
  }, []);

  const logout = useCallback(async (): Promise<void> => {
    setError(null);
    try {
      await adminLogout();
    } catch (failure) {
      if (!isUnauthorised(failure)) {
        setError(toApiProblem(failure));
        return;
      }
    }
    setAdmin(null);
  }, []);

  return { admin, login, logout, checking, error };
}
