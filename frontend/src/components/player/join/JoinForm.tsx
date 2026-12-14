import type { ReactElement } from 'react';
import { Link } from 'react-router';

import { PrimaryButton } from '@/components/layout/PrimaryButton';
import { RobotCustomizer } from '@/components/player/join/RobotCustomizer';
import { SHELL_TEXTS } from '@/constants/playerTexts';
import { ROUTES } from '@/constants/routes';
import type { UseJoinPageResult } from '@/hooks/useJoinPage';

import styles from './JoinForm.module.scss';

const TEXTS = SHELL_TEXTS.JOIN;

/** Props of `JoinForm`: the view model of the page. */
export type JoinFormProps = Pick<
  UseJoinPageResult,
  | 'code'
  | 'alias'
  | 'robotName'
  | 'avatar'
  | 'choices'
  | 'sessionLine'
  | 'errors'
  | 'joining'
  | 'onCode'
  | 'onAlias'
  | 'onRobotName'
  | 'onAvatar'
  | 'submit'
>;

/** Code, nickname (with the real-name warning), robot name, customizer and the join button. */
export function JoinForm(props: JoinFormProps): ReactElement {
  const { errors } = props;
  return (
    <form className={styles.form} onSubmit={props.submit} noValidate>
      <div className={styles.field}>
        <label htmlFor="join-code">{TEXTS.CODE}</label>
        <input
          id="join-code"
          className={styles.input}
          value={props.code}
          maxLength={6}
          autoCapitalize="characters"
          autoComplete="off"
          aria-invalid={errors.code !== null}
          aria-describedby="join-code-note"
          onChange={(event) => {
            props.onCode(event.target.value);
          }}
        />
        <span id="join-code-note" className={errors.code === null ? styles.note : styles.error}>
          {errors.code ?? props.sessionLine ?? TEXTS.CODE_HINT}
        </span>
      </div>
      <p className={styles.warning}>{TEXTS.REAL_NAME_WARNING}</p>
      <div className={styles.field}>
        <label htmlFor="join-alias">{TEXTS.ALIAS}</label>
        <input
          id="join-alias"
          className={styles.input}
          value={props.alias}
          maxLength={20}
          autoComplete="off"
          aria-invalid={errors.alias !== null}
          aria-describedby="join-alias-error"
          onChange={(event) => {
            props.onAlias(event.target.value);
          }}
        />
        <span id="join-alias-error" className={styles.error}>
          {errors.alias}
        </span>
      </div>
      <div className={styles.field}>
        <label htmlFor="join-robot">{TEXTS.ROBOT_NAME}</label>
        <input
          id="join-robot"
          className={styles.input}
          value={props.robotName}
          maxLength={20}
          autoComplete="off"
          aria-invalid={errors.robotName !== null}
          aria-describedby="join-robot-error"
          onChange={(event) => {
            props.onRobotName(event.target.value);
          }}
        />
        <span id="join-robot-error" className={styles.error}>
          {errors.robotName}
        </span>
      </div>
      <RobotCustomizer avatar={props.avatar} choices={props.choices} robotName={props.robotName} onChange={props.onAvatar} />
      {errors.general === null ? null : (
        <p className={styles.error} role="alert">
          {errors.general}
        </p>
      )}
      <PrimaryButton type="submit" pending={props.joining}>
        {TEXTS.SUBMIT}
      </PrimaryButton>
      <Link className={styles.link} to={ROUTES.PLAYER_RECOVER}>
        {TEXTS.HAVE_RECOVERY_CODE}
      </Link>
    </form>
  );
}
