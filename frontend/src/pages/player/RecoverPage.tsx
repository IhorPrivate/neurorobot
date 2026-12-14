import type { ReactElement } from 'react';

import { AppShell } from '@/components/layout/AppShell';
import { RecoverForm } from '@/components/player/join/RecoverForm';
import { SHELL_TEXTS } from '@/constants/playerTexts';
import { useRecoverPage } from '@/hooks/useRecoverPage';

import styles from './RecoverPage.module.scss';

/** `/player/recover`: session code and recovery code form. */
export function RecoverPage(): ReactElement {
  const vm = useRecoverPage();
  return (
    <AppShell>
      <div className={styles.page}>
        <h1 className={styles.title}>{SHELL_TEXTS.RECOVER.HEADING}</h1>
        <RecoverForm {...vm} />
      </div>
    </AppShell>
  );
}
