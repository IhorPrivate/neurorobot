import type { ReactElement } from 'react';

import { PrimaryButton } from '@/components/layout/PrimaryButton';
import { SHELL_TEXTS } from '@/constants/playerTexts';
import type { UseStaticCheckResult } from '@/hooks/useStaticCheck';
import { useWorld } from '@/hooks/useWorld';

import styles from './StaticCheckView.module.scss';

const TEXTS = SHELL_TEXTS.STATIC_CHECK;

/** Sensor toggles, the check button and the result of the real forward pass. */
export function StaticCheckView({ inputs, toggle, choose, check, trace, loading, error }: UseStaticCheckResult): ReactElement {
  const world = useWorld();
  return (
    <section className={styles.panel} aria-labelledby="static-check-heading">
      <h3 id="static-check-heading" className={styles.heading}>
        {TEXTS.HEADING}
      </h3>
      <p className={styles.hint}>{TEXTS.HINT}</p>
      <ul className={styles.inputs}>
        {inputs.map((input) => {
          const on = input.value === input.max;
          if (input.choices !== null) {
            return (
              <li key={input.key}>
                <fieldset className={styles.signed}>
                  <legend className={styles.legend}>{input.title}</legend>
                  {input.choices.map((choice) => (
                    <button
                      key={choice.value}
                      type="button"
                      className={styles.sensor}
                      aria-pressed={choice.value === input.value}
                      onClick={() => {
                        choose(input.key, choice.value);
                      }}
                    >
                      {choice.label}
                    </button>
                  ))}
                </fieldset>
              </li>
            );
          }
          return (
            <li key={input.key}>
              <button
                type="button"
                className={styles.sensor}
                aria-pressed={on}
                onClick={() => {
                  toggle(input.key);
                }}
              >
                <span>{input.title}</span>
                <span className={styles.value}>{on ? TEXTS.SENSOR_ON : TEXTS.SENSOR_OFF}</span>
              </button>
            </li>
          );
        })}
      </ul>
      <PrimaryButton variant="secondary" pending={loading} onClick={check}>
        {TEXTS.CHECK}
      </PrimaryButton>
      {error === null ? null : (
        <p className={styles.error} role="alert">
          {error}
        </p>
      )}
      {trace === null ? null : (
        <div className={styles.result} aria-live="polite">
          <p className={styles.chosen}>
            {TEXTS.RESULT}: <strong>{world.actionTitle(trace.chosenAction)}</strong>
          </p>
          <h4 className={styles.scores}>{TEXTS.SCORES}</h4>
          <ul className={styles.list}>
            {trace.actionScores.map((score) => (
              <li key={score.actionKey}>
                {world.actionTitle(score.actionKey)}: {score.value.toFixed(2)}
              </li>
            ))}
          </ul>
        </div>
      )}
    </section>
  );
}
