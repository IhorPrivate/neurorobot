import type { ReactElement } from 'react';
import { Link } from 'react-router';

import { ROUTES } from '@/constants/routes';

import styles from './NotFoundPage.module.scss';

/** `*`: shown for every address no route matches. */
export function NotFoundPage(): ReactElement {
  return (
    <main className={styles.page}>
      <h1 className={styles.title}>Page not found</h1>
      <p>There is nothing at this address.</p>
      <p>
        <Link to={ROUTES.PLAYER_JOIN}>Join a session</Link>
      </p>
    </main>
  );
}
