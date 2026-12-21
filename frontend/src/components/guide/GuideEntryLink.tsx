import type { ReactElement } from 'react';
import { Link } from 'react-router';

import { useGuideEntryLink } from '@/hooks/useGuideEntryLink';

import styles from './GuideEntryLink.module.scss';

/** Bright link into the guide; remembers the current page, so the deck's exit link leads back here. */
export function GuideEntryLink({ to, label }: { to: string; label: string }): ReactElement {
  const { state } = useGuideEntryLink();
  return (
    <Link className={styles.link} to={to} state={state}>
      <svg className={styles.icon} viewBox="0 0 24 24" aria-hidden="true">
        <rect x="3" y="4" width="18" height="14" rx="2" />
        <path d="M10 8l5 3-5 3z" />
        <path d="M8 21h8" />
      </svg>
      {label}
    </Link>
  );
}
