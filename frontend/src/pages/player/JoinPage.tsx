import type { ReactElement } from 'react';

import { GuideEntryLink } from '@/components/guide/GuideEntryLink';
import { AppShell } from '@/components/layout/AppShell';
import { PrimaryButton } from '@/components/layout/PrimaryButton';
import { JoinForm } from '@/components/player/join/JoinForm';
import { RecoveryCodeNotice } from '@/components/player/join/RecoveryCodeNotice';
import { LanguageSwitch } from '@/components/ui/LanguageSwitch';
import { SHELL_TEXTS } from '@/constants/playerTexts';
import { ROUTES } from '@/constants/routes';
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
            <LanguageSwitch />
            <h1 className={styles.title}>{SHELL_TEXTS.JOIN.HEADING}</h1>
            <GuideEntryLink to={ROUTES.GUIDE} label={SHELL_TEXTS.GUIDE_LINK} />
            {vm.continueLine === null ? null : (
              <section className={styles.continue} aria-label={SHELL_TEXTS.JOIN.CONTINUE}>
                <p className={styles.continueLine}>{vm.continueLine}</p>
                <PrimaryButton onClick={vm.start}>{SHELL_TEXTS.JOIN.CONTINUE}</PrimaryButton>
              </section>
            )}
            <JoinForm {...vm} />
          </>
        )}
      </div>
    </AppShell>
  );
}
