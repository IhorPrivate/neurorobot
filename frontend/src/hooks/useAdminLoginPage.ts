import { type ChangeEvent, type SyntheticEvent, useState } from 'react';
import { useLocation } from 'react-router';

import { LOGIN_LIMITS } from '@/constants/admin';
import { ADMIN_TEXTS } from '@/constants/adminTexts';
import { ROUTES } from '@/constants/routes';
import { useAdminAuth } from '@/hooks/useAdminAuth';
import { problemText } from '@/utils/adminProblems';

/** Props of the login form. */
export interface LoginFormView {
  username: string;
  password: string;
  pending: boolean;
  /** Validation or server error as text, or null. */
  error: string | null;
  onUsernameChange: (event: ChangeEvent<HTMLInputElement>) => void;
  onPasswordChange: (event: ChangeEvent<HTMLInputElement>) => void;
  onSubmit: (event: SyntheticEvent<HTMLFormElement>) => void;
}

/** Result of `useAdminLoginPage`. */
export interface UseAdminLoginPageResult {
  /** True until the first identity check has answered. */
  checking: boolean;
  /** Set once the teacher is logged in (also when already so on arrival): render a redirect there. */
  redirectTo: string | null;
  form: LoginFormView;
}

/** The page the teacher came from, when `location.state.from` names one inside `/admin`. */
function cameFrom(state: unknown): string {
  if (typeof state !== 'object' || state === null) return ROUTES.ADMIN;
  const { from } = state as Record<string, unknown>;
  const inside = typeof from === 'string' && (from === ROUTES.ADMIN || from.startsWith(`${ROUTES.ADMIN}/`));
  return inside && from !== ROUTES.ADMIN_LOGIN ? from : ROUTES.ADMIN;
}

/** Text of a field-length violation, or null when both fields are within the limits. */
function validate(username: string, password: string): string | null {
  const { USERNAME_MIN, USERNAME_MAX, PASSWORD_MIN, PASSWORD_MAX } = LOGIN_LIMITS;
  if (username.length < USERNAME_MIN || username.length > USERNAME_MAX) return ADMIN_TEXTS.LOGIN.USERNAME_LENGTH;
  if (password.length < PASSWORD_MIN || password.length > PASSWORD_MAX) return ADMIN_TEXTS.LOGIN.PASSWORD_LENGTH;
  return null;
}

/**
 * Login page logic: field state, the length check before sending, the request and the redirect
 * to the page the teacher came from.
 *
 * @returns the page state and the form view
 */
export function useAdminLoginPage(): UseAdminLoginPageResult {
  const auth = useAdminAuth();
  const location = useLocation();
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [pending, setPending] = useState(false);
  const [invalid, setInvalid] = useState<string | null>(null);

  const onSubmit = (event: SyntheticEvent<HTMLFormElement>): void => {
    event.preventDefault();
    const problem = validate(username, password);
    setInvalid(problem);
    if (problem !== null || pending) return;
    setPending(true);
    void auth.login(username, password).finally(() => {
      setPassword('');
      setPending(false);
    });
  };

  const error = invalid ?? (auth.error === null ? null : problemText(auth.error));
  return {
    checking: auth.checking,
    redirectTo: auth.admin === null ? null : cameFrom(location.state),
    form: {
      username,
      password,
      pending,
      error,
      onUsernameChange: (event) => {
        setUsername(event.target.value);
        setInvalid(null);
      },
      onPasswordChange: (event) => {
        setPassword(event.target.value);
        setInvalid(null);
      },
      onSubmit,
    },
  };
}
