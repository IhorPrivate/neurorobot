import type { ReactElement } from 'react';

import { PrimaryButton } from '@/components/layout/PrimaryButton';
import { LOGIN_LIMITS } from '@/constants/admin';
import { ADMIN_TEXTS } from '@/constants/adminTexts';
import type { LoginFormView } from '@/hooks/useAdminLoginPage';

import styles from './LoginForm.module.scss';

/** The teacher's login form: two labelled fields, the error as text, one submit button. */
export function LoginForm({
  username,
  password,
  pending,
  error,
  onUsernameChange,
  onPasswordChange,
  onSubmit,
}: LoginFormView): ReactElement {
  return (
    <form className={styles.form} onSubmit={onSubmit} noValidate>
      <h1 className={styles.title}>{ADMIN_TEXTS.LOGIN.TITLE}</h1>
      <label className={styles.field}>
        <span>{ADMIN_TEXTS.LOGIN.USERNAME}</span>
        <input
          className={styles.input}
          type="text"
          name="username"
          autoComplete="username"
          maxLength={LOGIN_LIMITS.USERNAME_MAX}
          value={username}
          onChange={onUsernameChange}
        />
      </label>
      <label className={styles.field}>
        <span>{ADMIN_TEXTS.LOGIN.PASSWORD}</span>
        <input
          className={styles.input}
          type="password"
          name="password"
          autoComplete="current-password"
          maxLength={LOGIN_LIMITS.PASSWORD_MAX}
          value={password}
          onChange={onPasswordChange}
        />
      </label>
      <p className={styles.error} role="status" aria-live="polite">
        {error}
      </p>
      <PrimaryButton type="submit" pending={pending}>
        {ADMIN_TEXTS.LOGIN.SUBMIT}
      </PrimaryButton>
    </form>
  );
}
