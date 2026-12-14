import type { ReactElement } from 'react';

import type { UseInspectorPageResult } from '@/hooks/useInspectorPage';

import styles from './InspectorAttempts.module.scss';

type ReadyView = Extract<UseInspectorPageResult, { kind: 'ready' }>;

/** Props of `InspectorAttempts`. */
export interface InspectorAttemptsProps {
  attempts: ReadyView['attempts'];
}

/** Table of the participant's attempts, each with the replay button. */
export function InspectorAttempts({ attempts }: InspectorAttemptsProps): ReactElement {
  const { columns } = attempts;
  return (
    <section className={styles.section} aria-label={attempts.title}>
      <div className={styles.scroll}>
        <table className={styles.table}>
          <caption className={styles.caption}>{attempts.title}</caption>
          <thead>
            <tr>
              <th scope="col">{columns.number}</th>
              <th scope="col">{columns.stage}</th>
              <th scope="col">{columns.status}</th>
              <th scope="col" className={styles.number}>
                {columns.steps}
              </th>
              <th scope="col" className={styles.number}>
                {columns.mistakes}
              </th>
              <th scope="col" className={styles.number}>
                {columns.score}
              </th>
              <th scope="col">{columns.model}</th>
              <th scope="col">{columns.replay}</th>
            </tr>
          </thead>
          <tbody>
            {attempts.items.length === 0 ? (
              <tr>
                <td colSpan={8} className={styles.empty}>
                  {attempts.emptyText}
                </td>
              </tr>
            ) : (
              attempts.items.map((item) => (
                <tr key={item.id}>
                  <th scope="row">
                    {item.number}
                    {item.best ? <span className={styles.best}>{attempts.bestLabel}</span> : null}
                  </th>
                  <td>{item.stage}</td>
                  <td>{item.status}</td>
                  <td className={styles.number}>{item.steps}</td>
                  <td className={styles.number}>{item.mistakes}</td>
                  <td className={styles.number}>{item.score}</td>
                  <td>{item.model}</td>
                  <td>
                    <button type="button" className={styles.button} onClick={item.onReplay}>
                      {attempts.replayLabel}
                    </button>
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>
    </section>
  );
}
