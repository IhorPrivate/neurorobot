import type { ReactElement } from 'react';
import { Link } from 'react-router';

import { PrimaryButton } from '@/components/layout/PrimaryButton';
import { SHELL_TEXTS } from '@/constants/playerTexts';
import { ROUTES } from '@/constants/routes';
import type { UseRecoverPageResult } from '@/hooks/useRecoverPage';

import styles from './RecoverForm.module.scss';

const TEXTS = SHELL_TEXTS.RECOVER;

/** Session code, recovery code and the return button. */
export function RecoverForm(props: UseRecoverPageResult): ReactElement {
  return (
    <form className={styles.form} onSubmit={props.submit} noValidate>
      <div className={styles.field}>
        <label htmlFor="recover-code">{TEXTS.CODE}</label>
        <input
          id="recover-code"
          className={styles.input}
          value={props.sessionCode}
          maxLength={6}
          autoCapitalize="characters"
          autoComplete="off"
          aria-invalid={props.sessionCodeError !== null}
          aria-describedby="recover-code-error"
          onChange={(event) => {
            props.onSessionCode(event.target.value);
          }}
        />
        <span id="recover-code-error" className={styles.error}>
          {props.sessionCodeError}
        </span>
      </div>
      <div className={styles.field}>
        <label htmlFor="recover-recovery">{TEXTS.RECOVERY_CODE}</label>
        <input
          id="recover-recovery"
          className={styles.input}
          value={props.recoveryCode}
          maxLength={9}
          autoCapitalize="characters"
          autoComplete="off"
          aria-invalid={props.recoveryCodeError !== null}
          aria-describedby="recover-recovery-note"
          onChange={(event) => {
            props.onRecoveryCode(event.target.value);
          }}
        />
        <span id="recover-recovery-note" className={props.recoveryCodeError === null ? styles.note : styles.error}>
          {props.recoveryCodeError ?? TEXTS.RECOVERY_CODE_HINT}
        </span>
      </div>
      {props.generalError === null ? null : (
        <p className={styles.error} role="alert">
          {props.generalError}
        </p>
      )}
      <PrimaryButton type="submit" pending={props.recovering}>
        {TEXTS.SUBMIT}
      </PrimaryButton>
      <Link className={styles.link} to={ROUTES.PLAYER_JOIN}>
        {TEXTS.BACK_TO_JOIN}
      </Link>
    </form>
  );
}
