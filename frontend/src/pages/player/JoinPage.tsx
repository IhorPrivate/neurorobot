import type { ReactElement } from 'react';

import { AppShell } from '@/components/layout/AppShell';
import { JoinForm } from '@/components/player/join/JoinForm';
import { RecoveryCodeNotice } from '@/components/player/join/RecoveryCodeNotice';
import { SHELL_TEXTS } from '@/constants/playerTexts';
import { useJoinPage } from '@/hooks/useJoinPage';

import styles from './JoinPage.module.scss';

/** `/player/join` (`?code=`): join form, robot customizer, then the recovery code once. */
export function JoinPage(): ReactElement {
  const vm = useJoinPage();
  return (
    <AppShell>
      <div className={styles.page}>
        {vm.step === 'recovery' && vm.recoveryCode !== null ? (
          <RecoveryCodeNotice recoveryCode={vm.recoveryCode} onStart={vm.start} />
        ) : (
          <>
            <h1 className={styles.title}>{SHELL_TEXTS.JOIN.HEADING}</h1>
            <JoinForm {...vm} />
          </>
        )}
      </div>
    </AppShell>
  );
}
