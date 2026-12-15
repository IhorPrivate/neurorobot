import type { ReactElement } from 'react';

import { useAdminAnalytics } from '@/hooks/useAdminAnalytics';

import styles from './AnalyticsPanel.module.scss';

/** Counts of the live session: joined, online, ready, waiting, stage successes, attempts, mistakes, strategies. */
export function AnalyticsPanel(): ReactElement | null {
  const view = useAdminAnalytics();
  if (!view.ready) return null;
  return (
    <section className={styles.panel} aria-label={view.title}>
      <h2 className={styles.title}>{view.title}</h2>
      {view.waiting ? <p className={styles.waiting}>{view.waitingText}</p> : null}
      <dl className={styles.list}>
        {view.items.map((item) => (
          <div key={item.key} className={styles.item}>
            <dt>{item.label}</dt>
            <dd>{item.value}</dd>
          </div>
        ))}
      </dl>
      <h3 className={styles.subtitle}>{view.strategiesTitle}</h3>
      <dl className={styles.list}>
        {view.strategies.map((item) => (
          <div key={item.key} className={styles.item}>
            <dt>{item.label}</dt>
            <dd>{item.value}</dd>
          </div>
        ))}
      </dl>
    </section>
  );
}
