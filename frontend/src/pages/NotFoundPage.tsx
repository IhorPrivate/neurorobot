import type { ReactElement } from 'react';
import { Link } from 'react-router';

import { ROUTES } from '@/constants/routes';
import { UI_TEXTS } from '@/constants/uiTexts';

import styles from './NotFoundPage.module.scss';

/** `*`: shown for every address no route matches. */
export function NotFoundPage(): ReactElement {
  return (
    <main className={styles.page}>
      <h1 className={styles.title}>{UI_TEXTS.NOT_FOUND.TITLE}</h1>
      <p>{UI_TEXTS.NOT_FOUND.TEXT}</p>
      <p>
        <Link to={ROUTES.PLAYER_JOIN}>{UI_TEXTS.NOT_FOUND.JOIN_LINK}</Link>
      </p>
    </main>
  );
}
