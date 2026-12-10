import type { ReactElement } from 'react';

import type { FeatureBranch } from '@/constants/features';

import styles from './PagePlaceholder.module.scss';

/** Props of `PagePlaceholder`. */
export interface PagePlaceholderProps {
  /** Heading of the page. */
  title: string;
  /** Branch that builds the page. */
  owner: FeatureBranch;
}

/**
 * Stands in for a page the skeleton only routes to; the owning feature replaces its use.
 *
 * @param props - the heading and the owning branch
 */
export function PagePlaceholder({ title, owner }: PagePlaceholderProps): ReactElement {
  return (
    <main className={styles.page}>
      <h1 className={styles.title}>{title}</h1>
      <p className={styles.note}>
        This page is a placeholder of the application skeleton. It is built by{' '}
        <span className={styles.owner}>{owner}</span>.
      </p>
    </main>
  );
}
